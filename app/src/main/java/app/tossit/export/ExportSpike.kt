package app.tossit.export

// ESSAI JETABLE (1.3, spike) : fabrique un MP4 de 10 images de test générées, avec transitions et mouvement lent,
// rendu par la puce graphique (RenderNode + HardwareRenderer) directement dans l'encodeur vidéo. À supprimer après l'essai.

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.HardwareRenderer
import android.graphics.LinearGradient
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
import android.os.SystemClock
import android.provider.MediaStore
import app.tossit.slideshow.kenBurns
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private const val W = 1080
private const val H = 1920
private const val FPS = 30
private const val SLIDE_MS = 3000

private enum class T(val ms: Int) { TOSS(600), CUBE(750), PAGE(850), DIVE(750), IRIS(700), FLIP(650), TABLE(700), FLASH(450) }

/** Résultat de l'essai : durée de fabrication, durée de la vidéo, chemin. */
data class SpikeResult(val buildMs: Long, val videoMs: Long, val path: String)

fun runExportSpike(context: Context): SpikeResult {
    val start = SystemClock.elapsedRealtime()
    val photos = testBitmaps()
    val slides = photos.map { slideNode(it) }
    val transitions = T.entries

    // Encodeur H.264 dont l'entrée est une surface : la puce graphique dessine directement dedans.
    val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, W, H).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
        setInteger(MediaFormat.KEY_BIT_RATE, 10_000_000)
        setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
    }
    val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
    val surface = codec.createInputSurface()
    codec.start()

    val name = "TossIt-essai-${System.currentTimeMillis() / 1000}.mp4"
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, name)
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/TossIt/")
        put(MediaStore.Video.Media.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)!!
    val pfd = resolver.openFileDescriptor(uri, "rw")!!
    val muxer = MediaMuxer(pfd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    var track = -1
    var written = 0
    val info = MediaCodec.BufferInfo()
    fun drain(end: Boolean) {
        while (true) {
            val i = codec.dequeueOutputBuffer(info, if (end) 10_000 else 0)
            when {
                i == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!end) return
                i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> { track = muxer.addTrack(codec.outputFormat); muxer.start() }
                i >= 0 -> {
                    val buf = codec.getOutputBuffer(i)!!
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0 && track >= 0) {
                        info.presentationTimeUs = written * 1_000_000L / FPS // horloge régulière, image par image
                        muxer.writeSampleData(track, buf, info)
                        written++
                    }
                    codec.releaseOutputBuffer(i, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
    }

    val root = RenderNode("root").apply { setPosition(0, 0, W, H) }
    val renderer = HardwareRenderer().apply {
        setSurface(surface)
        setContentRoot(root)
        setLightSourceGeometry(W / 2f, 0f, 600f * 3, 60f * 3)
        setLightSourceAlpha(0.05f, 0.25f)
    }
    val totalMs = slides.size * SLIDE_MS
    val frames = totalMs * FPS / 1000
    for (f in 0 until frames) {
        val t = f * 1000L / FPS
        val i = (t / SLIDE_MS).toInt()
        val inSlide = (t % SLIDE_MS).toInt()
        val tr = transitions[(i + transitions.size - 1) % transitions.size]
        val p = if (i == 0) 1f else min(1f, inSlide.toFloat() / tr.ms)
        val c = root.beginRecording()
        c.drawColor(Color.BLACK)
        val incoming = place(slides[i], t - i * SLIDE_MS.toLong(), i)
        if (p < 1f) {
            val out = place(slides[i - 1], t - (i - 1) * SLIDE_MS.toLong(), i - 1)
            apply(out, tr, p, outgoing = true, side = if (i % 2 == 0) 1f else -1f, tick = i)
            apply(incoming, tr, p, outgoing = false, side = 1f, tick = i)
            val outOnTop = tr == T.TOSS || tr == T.DIVE || tr == T.PAGE
            if (outOnTop) { c.drawRenderNode(incoming); c.drawRenderNode(out) } else { c.drawRenderNode(out); c.drawRenderNode(incoming) }
            if (tr == T.FLASH) c.drawColor(Color.argb(((if (p < 0.35f) p / 0.35f else 1f - (p - 0.35f) / 0.65f) * 255).toInt(), 255, 255, 255))
        } else {
            reset(incoming)
            c.drawRenderNode(incoming)
        }
        root.endRecording()
        renderer.createRenderRequest().setVsyncTime(System.nanoTime()).syncAndDraw()
        drain(end = false)
    }
    codec.signalEndOfInputStream()
    drain(end = true)
    renderer.destroy()
    codec.stop(); codec.release(); surface.release()
    muxer.stop(); muxer.release(); pfd.close()
    resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
    photos.forEach { it.recycle() }
    return SpikeResult(SystemClock.elapsedRealtime() - start, totalMs.toLong(), "Movies/TossIt/$name")
}

/** Une diapo : fond flouté (photo en remplissage, floutée et assombrie) + photo entière par-dessus. Deux niveaux : mouvement lent (intérieur), transition (extérieur). */
private class Slide(val outer: RenderNode, val inner: RenderNode)

private fun slideNode(bmp: Bitmap): Slide {
    val bg = RenderNode("bg").apply {
        setPosition(0, 0, W, H)
        setRenderEffect(RenderEffect.createBlurEffect(60f, 60f, Shader.TileMode.CLAMP))
        val c = beginRecording()
        val s = max(W / bmp.width.toFloat(), H / bmp.height.toFloat())
        c.drawBitmap(bmp, null, centered(bmp, s), Paint(Paint.FILTER_BITMAP_FLAG))
        c.drawColor(Color.argb(90, 0, 0, 0))
        endRecording()
    }
    val inner = RenderNode("photo").apply {
        setPosition(0, 0, W, H)
        val c = beginRecording()
        c.drawRenderNode(bg)
        val s = min(W / bmp.width.toFloat(), H / bmp.height.toFloat())
        c.drawBitmap(bmp, null, centered(bmp, s), Paint(Paint.FILTER_BITMAP_FLAG))
        endRecording()
    }
    return Slide(RenderNode("slide").apply { setPosition(0, 0, W, H) }, inner)
}

private fun centered(bmp: Bitmap, s: Float): RectF {
    val w = bmp.width * s; val h = bmp.height * s
    return RectF((W - w) / 2, (H - h) / 2, (W + w) / 2, (H + h) / 2)
}

/** Mouvement lent de la diapo [tick] à l'instant [ms] de son affichage ; renvoie le nœud extérieur, prêt pour la transition. */
private fun place(slide: Slide, ms: Long, tick: Int): RenderNode {
    val k = kenBurns(tick)
    val f = (ms / (SLIDE_MS + 800f)).coerceIn(0f, 1f)
    slide.inner.apply {
        val s = k.fromScale + (k.toScale - k.fromScale) * f
        setPivotX(W / 2f); setPivotY(H / 2f)
        setScaleX(s); setScaleY(s)
        setTranslationX(k.panX * W * f); setTranslationY(k.panY * H * f)
    }
    val c = slide.outer.beginRecording()
    c.drawRenderNode(slide.inner)
    slide.outer.endRecording()
    return slide.outer
}

private fun reset(n: RenderNode) = n.apply {
    setTranslationX(0f); setTranslationY(0f); setRotationX(0f); setRotationY(0f); setRotationZ(0f)
    setScaleX(1f); setScaleY(1f); setAlpha(1f); setRenderEffect(null); setClipToOutline(false); setElevation(0f)
    setPivotX(W / 2f); setPivotY(H / 2f)
}

private fun apply(n: RenderNode, t: T, p: Float, outgoing: Boolean, side: Float, tick: Int) {
    reset(n)
    n.setCameraDistance(12f) // à calibrer à l'œil sur la vidéo
    if (outgoing) when (t) {
        T.TOSS -> { n.setTranslationX(side * W * 1.3f * p * p); n.setTranslationY(-H * 0.12f * p); n.setRotationZ(side * 28f * p) }
        T.CUBE -> { n.setPivotX(W.toFloat()); n.setTranslationX(-W * p); n.setRotationY(90f * p) }
        T.PAGE -> { n.setPivotX(0f); n.setRotationY(-180f * p); n.setAlpha(if (p < 0.5f) 1f else 0f) }
        T.DIVE -> { n.setScaleX(1f + 1.2f * p); n.setScaleY(1f + 1.2f * p); n.setAlpha(1f - p); if (p > 0.01f) n.setRenderEffect(RenderEffect.createBlurEffect(40f * p, 40f * p, Shader.TileMode.CLAMP)) }
        T.FLIP -> { n.setRotationY(180f * p); n.setAlpha(if (p < 0.5f) 1f else 0f) }
        T.TABLE -> { n.setScaleX(1f - 0.05f * p); n.setScaleY(1f - 0.05f * p) }
        T.FLASH -> n.setAlpha(if (p < 0.35f) 1f else 0f)
        T.IRIS -> Unit
    } else when (t) {
        T.TOSS -> { n.setScaleX(0.94f + 0.06f * p); n.setScaleY(0.94f + 0.06f * p) }
        T.CUBE -> { n.setPivotX(0f); n.setTranslationX(W * (1f - p)); n.setRotationY(-90f * (1f - p)) }
        T.PAGE -> Unit
        T.DIVE -> { n.setScaleX(1.3f - 0.3f * p); n.setScaleY(1.3f - 0.3f * p); n.setAlpha(p); if (p < 0.99f) n.setRenderEffect(RenderEffect.createBlurEffect(40f * (1 - p), 40f * (1 - p), Shader.TileMode.CLAMP)) }
        T.FLIP -> { n.setRotationY(-180f * (1f - p)); n.setAlpha(if (p < 0.5f) 0f else 1f) }
        T.TABLE -> {
            val e = 1f + 2.04f * (p - 1) * (p - 1) * (p - 1) + 1.04f * (p - 1) * (p - 1) // atterrissage avec rebond
            n.setTranslationY(-H * (1f - e)); n.setRotationZ(((tick * 7919) % 15 - 7) * (1f - p)); n.setElevation(60f * (1f - p))
        }
        T.FLASH -> n.setAlpha(if (p < 0.35f) 0f else 1f)
        T.IRIS -> {
            val r = hypot(W.toFloat(), H.toFloat()) / 2f * p
            n.setClipToOutline(true)
            n.setOutline(Outline().apply { setOval((W / 2f - r).toInt(), (H / 2f - r).toInt(), (W / 2f + r).toInt(), (H / 2f + r).toInt()) })
        }
    }
}

/** 10 images de test numérotées, en portrait, paysage et carré : aucune photo réelle. */
private fun testBitmaps(): List<Bitmap> {
    val sizes = listOf(1080 to 1920, 1920 to 1080, 1200 to 1200, 1500 to 2000, 1080 to 1920, 1920 to 1080, 1400 to 1400, 1920 to 1280, 1080 to 2340, 2000 to 1500)
    val hues = listOf(20f, 200f, 120f, 300f, 45f, 260f, 160f, 0f, 90f, 330f)
    return sizes.mapIndexed { i, (w, h) ->
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b)
            val a = Color.HSVToColor(floatArrayOf(hues[i], 0.75f, 0.95f))
            val z = Color.HSVToColor(floatArrayOf((hues[i] + 60) % 360, 0.85f, 0.45f))
            c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), a, z, Shader.TileMode.CLAMP) })
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = min(w, h) * 0.45f; textAlign = Paint.Align.CENTER; isFakeBoldText = true }
            c.drawCircle(w * 0.75f, h * 0.25f, min(w, h) * 0.12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(200, 255, 230, 120) })
            c.drawText("${i + 1}", w / 2f, h / 2f + p.textSize / 3, p)
        }
    }
}
