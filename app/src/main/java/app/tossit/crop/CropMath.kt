package app.tossit.crop

import kotlin.math.roundToInt

/**
 * Rect en fractions [0..1] de l'image AFFICHÉE (après rotation EXIF, sens horaire) ; renvoie [l, t, r, b]
 * en pixels du fichier BRUT. IntArray plutôt que Rect : les tests JVM n'ont pas de vraie classe Rect.
 */
fun mapCropRect(
    left: Float, top: Float, right: Float, bottom: Float,
    rotationDegrees: Int, rawWidth: Int, rawHeight: Int,
): IntArray {
    // Point affiché (x, y) -> point brut, en fractions.
    fun toRaw(x: Float, y: Float): Pair<Float, Float> = when (((rotationDegrees % 360) + 360) % 360) {
        90 -> y to 1 - x
        180 -> 1 - x to 1 - y
        270 -> 1 - y to x
        else -> x to y
    }
    val (x1, y1) = toRaw(left, top)
    val (x2, y2) = toRaw(right, bottom)
    return intArrayOf(
        (minOf(x1, x2) * rawWidth).roundToInt(),
        (minOf(y1, y2) * rawHeight).roundToInt(),
        (maxOf(x1, x2) * rawWidth).roundToInt(),
        (maxOf(y1, y2) * rawHeight).roundToInt(),
    )
}

/**
 * Plus grand rect de proportions [ratio] (largeur/hauteur affichées) tenant dans [rect], même centre.
 * [imageAspect] = largeur/hauteur de l'image affichée ; ratio null = libre, rect inchangé.
 */
fun lockAspect(rect: FloatArray, ratio: Float?, imageAspect: Float): FloatArray {
    if (ratio == null) return rect
    var w = rect[2] - rect[0]
    var h = rect[3] - rect[1]
    if (w * imageAspect / h > ratio) w = h * ratio / imageAspect else h = w * imageAspect / ratio
    val cx = (rect[0] + rect[2]) / 2
    val cy = (rect[1] + rect[3]) / 2
    return floatArrayOf(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
}

/** Repli quand le dossier de l'original n'accepte pas de nouvelle image. */
const val CROP_FALLBACK_PATH = "Pictures/TossIt/"

/**
 * Dossier où enregistrer la copie rognée : celui de l'original si Android y accepte une nouvelle image
 * (seuls DCIM/ et Pictures/ le sont : « allowed directories are [DCIM, Pictures] »), sinon [CROP_FALLBACK_PATH].
 */
fun cropTargetPath(originalPath: String): String {
    val root = originalPath.substringBefore('/')
    return if (root.equals("DCIM", ignoreCase = true) || root.equals("Pictures", ignoreCase = true)) originalPath else CROP_FALLBACK_PATH
}
