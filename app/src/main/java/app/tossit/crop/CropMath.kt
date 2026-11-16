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
