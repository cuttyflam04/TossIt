package app.tossit.export

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileDescriptor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext

/**
 * Musique de la vidéo : décode le morceau choisi (tout format lu par le téléphone), le coupe à [durationUs]
 * (et le reprend du début s'il est plus court), applique les fondus [musicGain], passe en stéréo au plus,
 * et le réencode en AAC dans [out] (.m4a). Sans bibliothèque : MediaExtractor + MediaCodec.
 */
internal suspend fun encodeMusic(context: Context, source: Uri, durationUs: Long, out: File, startUs: Long = 0) {
    val extractor = MediaExtractor().apply { setDataSource(context, source, null) }
    val track = (0 until extractor.trackCount).firstOrNull {
        extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
    } ?: run { extractor.release(); error("aucune piste audio") }
    extractor.selectTrack(track)
    if (startUs > 0) extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC) // passage choisi
    val inFormat = extractor.getTrackFormat(track)
    val decoder = MediaCodec.createDecoderByType(inFormat.getString(MediaFormat.KEY_MIME)!!).apply { configure(inFormat, null, null, 0); start() }
    var sampleRate = inFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
    var channels = inFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
    var encoder: MediaCodec? = null
    val muxer = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    var muxTrack = -1
    val info = MediaCodec.BufferInfo()
    val pending = ArrayDeque<ShortArray>() // PCM prêt pour l'encodeur
    var queuedFrames = 0L // trames déjà préparées (en attente ou envoyées)
    var sentFrames = 0L // trames envoyées à l'encodeur
    var inputDone = false
    var decodeDone = false
    var eosSent = false
    var encodeDone = false
    var producedAny = false

    fun neededFrames() = durationUs * sampleRate / 1_000_000L

    try {
        while (!encodeDone) {
            coroutineContext.ensureActive()
            // 1. Morceau → décodeur (repris du début tant que la vidéo n'est pas couverte).
            if (!inputDone) {
                val i = decoder.dequeueInputBuffer(10_000)
                if (i >= 0) {
                    var size = extractor.readSampleData(decoder.getInputBuffer(i)!!, 0)
                    if (size < 0 && producedAny && queuedFrames < neededFrames()) {
                        extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC) // reprend au début du passage
                        size = extractor.readSampleData(decoder.getInputBuffer(i)!!, 0)
                    }
                    if (size < 0) {
                        decoder.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        decoder.queueInputBuffer(i, 0, size, extractor.sampleTime.coerceAtLeast(0), 0)
                        extractor.advance()
                    }
                }
            }
            // 2. Décodeur → PCM 16 bits, fondus, stéréo au plus, coupé à la durée de la vidéo.
            if (!decodeDone) {
                val o = decoder.dequeueOutputBuffer(info, 10_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = decoder.outputFormat
                    sampleRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (f.containsKey(MediaFormat.KEY_PCM_ENCODING) && f.getInteger(MediaFormat.KEY_PCM_ENCODING) != AudioFormat.ENCODING_PCM_16BIT) {
                        error("format audio non pris en charge")
                    }
                } else if (o >= 0) {
                    if (encoder == null) encoder = aacEncoder(sampleRate, minOf(channels, 2))
                    if (info.size > 0) {
                        val buffer = decoder.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder())
                        buffer.position(info.offset); buffer.limit(info.offset + info.size)
                        val pcm = ShortArray(info.size / 2).also { buffer.asShortBuffer().get(it) }
                        val frames = pcm.size / channels
                        val keep = minOf(frames.toLong(), neededFrames() - queuedFrames).toInt()
                        var f = 0
                        while (f < keep) { // par blocs de 256 trames : fondu sans paliers audibles
                            val n = minOf(256, keep - f)
                            val us = (queuedFrames + f) * 1_000_000L / sampleRate
                            pending.addLast(mixFrame(pcm.copyOfRange(f * channels, (f + n) * channels), channels, musicGain(us, durationUs)))
                            f += n
                        }
                        queuedFrames += keep
                        producedAny = true
                    }
                    decoder.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0 || queuedFrames >= neededFrames()) {
                        decodeDone = true
                        inputDone = true
                    }
                }
            }
            val enc = encoder ?: continue
            val outChannels = minOf(channels, 2)
            // 3. PCM → encodeur AAC, horodaté d'après les trames envoyées.
            while (pending.isNotEmpty()) {
                val i = enc.dequeueInputBuffer(0)
                if (i < 0) break
                val input = enc.getInputBuffer(i)!!.order(ByteOrder.nativeOrder())
                input.clear()
                val block = pending.first()
                val fit = minOf(block.size, input.remaining() / 2 / outChannels * outChannels)
                input.asShortBuffer().put(block, 0, fit)
                enc.queueInputBuffer(i, 0, fit * 2, sentFrames * 1_000_000L / sampleRate, 0)
                sentFrames += fit / outChannels
                pending.removeFirst()
                if (fit < block.size) pending.addFirst(block.copyOfRange(fit, block.size))
            }
            if (decodeDone && pending.isEmpty() && !eosSent) {
                val i = enc.dequeueInputBuffer(10_000)
                if (i >= 0) {
                    enc.queueInputBuffer(i, 0, 0, sentFrames * 1_000_000L / sampleRate, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    eosSent = true
                }
            }
            // 4. Encodeur → .m4a.
            while (true) {
                val o = enc.dequeueOutputBuffer(info, if (eosSent) 10_000 else 0)
                if (o == MediaCodec.INFO_TRY_AGAIN_LATER) break
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { muxTrack = muxer.addTrack(enc.outputFormat); muxer.start(); continue }
                if (o < 0) continue
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                if (info.size > 0 && muxTrack >= 0) muxer.writeSampleData(muxTrack, enc.getOutputBuffer(o)!!, info)
                enc.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) { encodeDone = true; break }
            }
        }
    } finally {
        runCatching { decoder.stop() }; decoder.release()
        encoder?.let { runCatching { it.stop() }; it.release() }
        if (muxTrack >= 0) runCatching { muxer.stop() }
        muxer.release()
        extractor.release()
    }
}

private fun aacEncoder(sampleRate: Int, channels: Int): MediaCodec =
    MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
        configure(
            MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
            },
            null, null, MediaCodec.CONFIGURE_FLAG_ENCODE,
        )
        start()
    }

/** Assemble la vidéo et, s'il y en a une, la musique (pistes recopiées telles quelles, entrelacées par horodatage). */
internal fun muxFinal(video: File, music: File?, target: FileDescriptor) {
    val muxer = MediaMuxer(target, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    val sources = listOfNotNull(video, music).map { MediaExtractor().apply { setDataSource(it.path); selectTrack(0) } }
    try {
        val tracks = sources.map { muxer.addTrack(it.getTrackFormat(0)) }
        muxer.start()
        val buffer = ByteBuffer.allocateDirect(4 * 1024 * 1024)
        val info = MediaCodec.BufferInfo()
        val done = BooleanArray(sources.size)
        while (!done.all { it }) {
            val i = sources.indices.filter { !done[it] }.minBy { sources[it].sampleTime }
            val source = sources[i]
            val size = source.readSampleData(buffer, 0)
            if (size < 0) { done[i] = true; continue }
            val keyFrame = source.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
            info.set(0, size, source.sampleTime, if (keyFrame) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
            muxer.writeSampleData(tracks[i], buffer, info)
            source.advance()
        }
        muxer.stop()
    } finally {
        muxer.release()
        sources.forEach { it.release() }
    }
}
