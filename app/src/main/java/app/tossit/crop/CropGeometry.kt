package app.tossit.crop

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Rectangle à l'écran, en px. */
data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
}

/**
 * État de l'éditeur : le cadre à l'écran, et l'image affichée (déjà tournée) de taille imageW × imageH, dessinée
 * au point `offset + scale × p`.
 */
data class CropView(val frame: Box, val scale: Float, val offsetX: Float, val offsetY: Float)

enum class Handle { LEFT, TOP, RIGHT, BOTTOM, TOP_LEFT, TOP_RIGHT, BOTTOM_RIGHT, BOTTOM_LEFT, INSIDE }

private fun CropView.imageBox(w: Float, h: Float) = Box(offsetX, offsetY, offsetX + scale * w, offsetY + scale * h)

/** Image ajustée dans [area], centrée ; le cadre l'entoure entièrement. */
fun initialView(imageW: Float, imageH: Float, area: Box): CropView {
    val s = min(area.width / imageW, area.height / imageH)
    val x = area.left + (area.width - s * imageW) / 2
    val y = area.top + (area.height - s * imageH) / 2
    return CropView(Box(x, y, x + s * imageW, y + s * imageH), s, x, y)
}

/** Poignée sous le doigt : coins d'abord, puis bords, puis l'intérieur ; null hors de portée. */
fun hitHandle(v: CropView, x: Float, y: Float, reach: Float): Handle? {
    val f = v.frame
    val nearL = abs(x - f.left) <= reach
    val nearR = abs(x - f.right) <= reach
    val nearT = abs(y - f.top) <= reach
    val nearB = abs(y - f.bottom) <= reach
    val inX = x in f.left - reach..f.right + reach
    val inY = y in f.top - reach..f.bottom + reach
    return when {
        nearL && nearT -> Handle.TOP_LEFT
        nearR && nearT -> Handle.TOP_RIGHT
        nearR && nearB -> Handle.BOTTOM_RIGHT
        nearL && nearB -> Handle.BOTTOM_LEFT
        nearL && inY -> Handle.LEFT
        nearR && inY -> Handle.RIGHT
        nearT && inX -> Handle.TOP
        nearB && inX -> Handle.BOTTOM
        x in f.left..f.right && y in f.top..f.bottom -> Handle.INSIDE
        else -> null
    }
}

/**
 * coerceIn qui ne plante jamais : en float32, un cadre « égal » à l'image peut la dépasser d'un ULP et donner
 * des bornes inversées (revue finale I-1).
 */
private fun Float.clampSafe(a: Float, b: Float): Float = coerceIn(min(a, b), max(a, b))

/** Tire un bord ou un coin ; le cadre reste dans l'image et ne descend pas sous [minSize] (ni sous l'image). */
fun dragHandle(v: CropView, h: Handle, dx: Float, dy: Float, imageW: Float, imageH: Float, minSize: Float): CropView {
    val img = v.imageBox(imageW, imageH)
    val minW = min(minSize, v.frame.width)
    val minH = min(minSize, v.frame.height)
    var (l, t, r, b) = v.frame
    if (h == Handle.LEFT || h == Handle.TOP_LEFT || h == Handle.BOTTOM_LEFT) l = (l + dx).clampSafe(img.left, r - minW)
    if (h == Handle.RIGHT || h == Handle.TOP_RIGHT || h == Handle.BOTTOM_RIGHT) r = (r + dx).clampSafe(l + minW, img.right)
    if (h == Handle.TOP || h == Handle.TOP_LEFT || h == Handle.TOP_RIGHT) t = (t + dy).clampSafe(img.top, b - minH)
    if (h == Handle.BOTTOM || h == Handle.BOTTOM_LEFT || h == Handle.BOTTOM_RIGHT) b = (b + dy).clampSafe(t + minH, img.bottom)
    return v.copy(frame = Box(l, t, r, b))
}

/** Décalage ramené pour que l'image couvre toujours le cadre. */
private fun CropView.clamped(w: Float, h: Float): CropView = copy(
    offsetX = offsetX.clampSafe(frame.right - scale * w, frame.left),
    offsetY = offsetY.clampSafe(frame.bottom - scale * h, frame.top),
)

/** Déplace l'image sous le cadre (le cadre ne bouge pas). */
fun panImage(v: CropView, dx: Float, dy: Float, imageW: Float, imageH: Float): CropView =
    v.copy(offsetX = v.offsetX + dx, offsetY = v.offsetY + dy).clamped(imageW, imageH)

/** Zoom autour de (focusX, focusY) ; échelle entre celle qui couvre le cadre et [maxScale] (absolue). */
fun zoomImage(v: CropView, factor: Float, focusX: Float, focusY: Float, imageW: Float, imageH: Float, maxScale: Float): CropView {
    val cover = max(v.frame.width / imageW, v.frame.height / imageH)
    val s = (v.scale * factor).coerceIn(cover, max(cover, maxScale))
    val k = s / v.scale
    return v.copy(
        scale = s,
        offsetX = focusX - (focusX - v.offsetX) * k,
        offsetY = focusY - (focusY - v.offsetY) * k,
    ).clamped(imageW, imageH)
}

/** Cadre agrandi au maximum dans [area] et centré ; l'image suit (le même morceau reste dans le cadre). */
fun settle(v: CropView, area: Box): CropView {
    val f = v.frame
    val k = min(area.width / f.width, area.height / f.height)
    val nw = f.width * k
    val nh = f.height * k
    val l = area.left + (area.width - nw) / 2
    val t = area.top + (area.height - nh) / 2
    return CropView(
        frame = Box(l, t, l + nw, t + nh),
        scale = v.scale * k,
        offsetX = l - (f.left - v.offsetX) * k,
        offsetY = t - (f.top - v.offsetY) * k,
    )
}

fun lerp(a: CropView, b: CropView, t: Float): CropView {
    fun m(x: Float, y: Float) = x + (y - x) * t
    return CropView(
        Box(m(a.frame.left, b.frame.left), m(a.frame.top, b.frame.top), m(a.frame.right, b.frame.right), m(a.frame.bottom, b.frame.bottom)),
        m(a.scale, b.scale),
        m(a.offsetX, b.offsetX),
        m(a.offsetY, b.offsetY),
    )
}

/** Cadre en fractions [l, t, r, b] de l'image affichée (entrée de [mapCropRect]). */
fun frameFractions(v: CropView, imageW: Float, imageH: Float): FloatArray {
    val sw = v.scale * imageW
    val sh = v.scale * imageH
    return floatArrayOf(
        ((v.frame.left - v.offsetX) / sw).coerceIn(0f, 1f),
        ((v.frame.top - v.offsetY) / sh).coerceIn(0f, 1f),
        ((v.frame.right - v.offsetX) / sw).coerceIn(0f, 1f),
        ((v.frame.bottom - v.offsetY) / sh).coerceIn(0f, 1f),
    )
}
