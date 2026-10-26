package app.tossit.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.HardwareRenderer
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import android.provider.MediaStore
import app.tossit.data.MediaItem
import app.tossit.data.MediaRepository
import app.tossit.slideshow.Layer
import app.tossit.slideshow.SlideTransition
import app.tossit.slideshow.ease
import app.tossit.slideshow.flashAlpha
import app.tossit.slideshow.kenBurns
import app.tossit.slideshow.layerFor
import app.tossit.slideshow.outgoingOnTop
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Ce que l'atelier demande : les photos dans l'ordre choisi, les effets, et le morceau choisi sur le téléphone (ou rien). */
data class ExportJob(
    val ids: List<Long>,
    val transition: SlideTransition,
    val slowMotion: Boolean,
    val photoSeconds: Int,
    val music: Uri? = null, // morceau du téléphone…
    val musicStartMs: Long = 0, // … à partir de ce passage
    val composedSeed: Long? = null, // ou musique composée par l'app
)

/** Vidéo fabriquée ; [musicFailed] si le morceau n'a pas pu être lu (la vidéo est alors sans musique). */
data class ExportResult(val uri: Uri, val musicFailed: Boolean)

/**
 * Fabrique un MP4 vertical (1080×1920, H.264, 30 i/s) des photos de [ExportJob], avec la recette des transitions
 * de l'écran et le mouvement lent. Rendu par la puce graphique : RenderNode + HardwareRenderer dessinent
 * directement dans la surface d'entrée de l'encodeur (essai 1.3 : 30 s fabriquées en 17 s sur un Galaxy A15).
 * Les photos sont chargées au fil de l'eau (deux en mémoire au plus). La vidéo, rangée dans Movies/TossIt,
 * reste invisible (IS_PENDING) jusqu'à la fin ; elle est supprimée en cas d'échec ou d'annulation.
 */
class VideoExporter(private val context: Context) {
    private val repo = MediaRepository(context)

    suspend fun export(job: ExportJob, onProgress: (Float) -> Unit): ExportResult {
        val items = job.ids.mapNotNull { repo.item(it) }.filter { !it.isVideo }
        require(items.isNotEmpty()) { "aucune photo" }
        val plan = planExport(items.size, job.transition, Random)
        val timeline = ExportTimeline(items.size, job.photoSeconds * 1000L, plan.transitions)
        val work = File(context.cacheDir, "export").apply { deleteRecursively(); mkdirs() }
        try {
            // 1. Images → vidéo seule, dans un fichier de travail.
            val video = File(work, "video.mp4")
            val withMusic = job.music != null || job.composedSeed != null
            val share = if (withMusic) 0.9f else 0.97f
            Encoder(MediaMuxer(video.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)).use { encoder ->
                render(items, job, plan, timeline, encoder) { onProgress(it * share) }
            }
            // 2. Musique (facultative), à la durée exacte de la vidéo.
            var musicFailed = false
            val music = if (!withMusic) null else {
                val out = File(work, "music.m4a")
                try {
                    val durationUs = timeline.totalMs * 1000
                    val seed = job.composedSeed
                    if (seed != null) {
                        val wav = File(work, "composee.wav")
                        MusicComposer(seed).writeWav(wav, durationUs)
                        encodeMusic(context, Uri.fromFile(wav), durationUs, out)
                    } else {
                        encodeMusic(context, job.music!!, durationUs, out, job.musicStartMs * 1000)
                    }
                    out
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    android.util.Log.w("TossIt", "musique illisible, vidéo sans musique", e)
                    musicFailed = true
                    null
                }
            }
            onProgress(0.97f)
            // 3. Assemblage dans Movies/TossIt.
            return ExportResult(publish { fd -> muxFinal(video, music, fd) }, musicFailed)
        } finally {
            work.deleteRecursively()
        }
    }

    /** Crée la vidéo dans Movies/TossIt, invisible (IS_PENDING) tant que [write] n'a pas fini ; supprimée en cas d'échec. */
    private fun publish(write: (java.io.FileDescriptor) -> Unit): Uri {
        val resolver = context.contentResolver
        val uri = resolver.insert(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "TossIt-${System.currentTimeMillis() / 1000}.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/TossIt/")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            },
        ) ?: error("insertion refusée")
        var done = false
        try {
            resolver.openFileDescriptor(uri, "rw")!!.use { write(it.fileDescriptor) }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            done = true
            return uri
        } finally {
            if (!done) resolver.delete(uri, null, null)
        }
    }

    private suspend fun render(items: List<MediaItem>, job: ExportJob, plan: ExportPlan, timeline: ExportTimeline, encoder: Encoder, onProgress: (Float) -> Unit) {
        val root = RenderNode("root").apply { setPosition(0, 0, W, H) }
        val renderer = HardwareRenderer().apply {
            setSurface(encoder.surface)
            setContentRoot(root)
            setLightSourceGeometry(W / 2f, 0f, 1800f, 180f)
            setLightSourceAlpha(0.05f, 0.25f)
        }
        val slides = HashMap<Int, Slide>()
        try {
            val frames = (timeline.totalMs * FPS / 1000).toInt()
            for (f in 0 until frames) {
                coroutineContext.ensureActive() // Annuler dans la notification
                val frame = timeline.at(f * 1000L / FPS)
                // Deux diapos en mémoire au plus : la courante et la précédente.
                slides.keys.filter { it < frame.slide - 1 }.forEach { slides.remove(it)?.release() }
                val current = slides.getOrPut(frame.slide) { Slide(load(items[frame.slide])) }
                val previous = frame.previous?.let { i -> slides.getOrPut(i) { Slide(load(items[i])) } }
                val t = plan.transitions[frame.slide]
                val p = t.ease(frame.linear)

                val canvas = root.beginRecording()
                canvas.drawColor(Color.BLACK)
                val incoming = current.place(frame.slideMs, frame.slide, job, layerFor(t, p, outgoing = false, tick = frame.slide).takeIf { previous != null })
                if (previous != null) {
                    val outgoing = previous.place(frame.previousMs, frame.slide - 1, job, layerFor(t, p, outgoing = true, side = plan.sides[frame.slide - 1]))
                    if (t.outgoingOnTop) { canvas.drawRenderNode(incoming); canvas.drawRenderNode(outgoing) }
                    else { canvas.drawRenderNode(outgoing); canvas.drawRenderNode(incoming) }
                    val flash = flashAlpha(t, p)
                    if (flash > 0f) canvas.drawColor(Color.argb((flash * 255).toInt(), 255, 255, 255))
                } else {
                    canvas.drawRenderNode(incoming)
                }
                root.endRecording()
                renderer.createRenderRequest().setVsyncTime(System.nanoTime()).syncAndDraw()
                encoder.drain(end = false)
                if (f % FPS == 0) onProgress(f.toFloat() / frames)
            }
            encoder.finish()
            onProgress(1f)
        } finally {
            renderer.destroy()
            slides.values.forEach { it.release() }
        }
    }

    /** Photo tournée selon MediaStore, ramenée à [MAX_SIDE] px au plus (le décodage peut rendre jusqu'au double). */
    private suspend fun load(item: MediaItem): Bitmap? {
        val raw = repo.widgetBitmap(item, MAX_SIDE) ?: return null
        val scale = MAX_SIDE / max(raw.width, raw.height).toFloat()
        if (scale >= 1f) return raw
        return Bitmap.createScaledBitmap(raw, (raw.width * scale).toInt(), (raw.height * scale).toInt(), true).also { raw.recycle() }
    }

    /** Une diapo : fond flouté (photo en remplissage, floutée, assombrie) et photo entière par-dessus. */
    private class Slide(private val bitmap: Bitmap?) {
        private val inner = RenderNode("photo").apply {
            setPosition(0, 0, W, H)
            val c = beginRecording()
            if (bitmap != null) {
                val bg = RenderNode("fond").apply {
                    setPosition(0, 0, W, H)
                    setRenderEffect(RenderEffect.createBlurEffect(60f, 60f, Shader.TileMode.CLAMP))
                    val b = beginRecording()
                    b.drawBitmap(bitmap, null, centered(bitmap, max(W / bitmap.width.toFloat(), H / bitmap.height.toFloat())), PAINT)
                    b.drawColor(Color.argb(90, 0, 0, 0))
                    endRecording()
                }
                c.drawRenderNode(bg)
                c.drawBitmap(bitmap, null, centered(bitmap, min(W / bitmap.width.toFloat(), H / bitmap.height.toFloat())), PAINT)
            } else {
                c.drawColor(Color.BLACK) // photo illisible : écran noir plutôt qu'un échec
            }
            endRecording()
        }
        private val outer = RenderNode("diapo").apply { setPosition(0, 0, W, H) }

        /** Mouvement lent à [ms] de l'affichage, puis la couche de transition [layer] (null = aucune). */
        fun place(ms: Long, tick: Int, job: ExportJob, layer: Layer?): RenderNode {
            val k = kenBurns(tick)
            val f = if (job.slowMotion) (ms / (job.photoSeconds * 1000f + SLOW_MOTION_EXTRA_MS)).coerceIn(0f, 1f) else 0f
            val s = k.fromScale + (k.toScale - k.fromScale) * f
            inner.setPivotX(W / 2f); inner.setPivotY(H / 2f)
            inner.setScaleX(s); inner.setScaleY(s)
            inner.setTranslationX(k.panX * W * f); inner.setTranslationY(k.panY * H * f)

            val l = layer ?: Layer()
            val c = outer.beginRecording()
            c.drawRenderNode(inner)
            if (l.shade > 0f) c.drawColor(Color.argb((l.shade * 255).toInt(), 0, 0, 0))
            outer.endRecording()
            outer.apply {
                setCameraDistance(12f)
                setAlpha(l.alpha)
                setTranslationX(l.translationX * W); setTranslationY(l.translationY * H)
                setScaleX(l.scale); setScaleY(l.scale)
                setRotationX(l.rotationX); setRotationY(l.rotationY); setRotationZ(l.rotationZ)
                setPivotX(l.originX * W); setPivotY(l.originY * H)
                setElevation(l.elevation * DENSITY)
                setRenderEffect(if (l.blur > 0.0005f) RenderEffect.createBlurEffect(l.blur * W, l.blur * W, Shader.TileMode.CLAMP) else null)
                val iris = l.iris
                if (iris != null) {
                    val r = hypot(W.toFloat(), H.toFloat()) / 2f * iris
                    setOutline(Outline().apply { setOval((W / 2f - r).toInt(), (H / 2f - r).toInt(), (W / 2f + r).toInt(), (H / 2f + r).toInt()) })
                    setClipToOutline(true)
                } else {
                    setClipToOutline(false)
                }
            }
            return outer
        }

        fun release() {
            inner.discardDisplayList(); outer.discardDisplayList()
            bitmap?.recycle()
        }
    }

    /** Encodeur H.264 dont l'entrée est une surface ; horloge régulière image par image ; écrit dans le MP4. */
    private class Encoder(private val muxer: MediaMuxer) : AutoCloseable {
        private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
            configure(
                MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, W, H).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                    setInteger(MediaFormat.KEY_BIT_RATE, 10_000_000)
                    setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                },
                null, null, MediaCodec.CONFIGURE_FLAG_ENCODE,
            )
        }
        val surface = codec.createInputSurface()
        private val info = MediaCodec.BufferInfo()
        private var track = -1
        private var written = 0
        private var started = false

        init { codec.start() }

        fun drain(end: Boolean) {
            while (true) {
                val i = codec.dequeueOutputBuffer(info, if (end) 10_000 else 0)
                when {
                    i == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!end) return
                    i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> { track = muxer.addTrack(codec.outputFormat); muxer.start(); started = true }
                    i >= 0 -> {
                        val buffer = codec.getOutputBuffer(i)!!
                        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                        if (info.size > 0 && track >= 0) {
                            info.presentationTimeUs = written * 1_000_000L / FPS
                            muxer.writeSampleData(track, buffer, info)
                            written++
                        }
                        codec.releaseOutputBuffer(i, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }
        }

        fun finish() {
            codec.signalEndOfInputStream()
            drain(end = true)
        }

        override fun close() {
            runCatching { codec.stop() }
            codec.release()
            surface.release()
            if (started) runCatching { muxer.stop() }
            muxer.release()
        }
    }

    private companion object {
        const val W = 1080
        const val H = 1920
        const val FPS = 30
        const val MAX_SIDE = 1920
        const val DENSITY = 3f // élévation en dp → px, à l'échelle d'un écran 1080p
        val PAINT = Paint(Paint.FILTER_BITMAP_FLAG)

        fun centered(bmp: Bitmap, s: Float): RectF {
            val w = bmp.width * s
            val h = bmp.height * s
            return RectF((W - w) / 2, (H - h) / 2, (W + w) / 2, (H + h) / 2)
        }
    }
}
