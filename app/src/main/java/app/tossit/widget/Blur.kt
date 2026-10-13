package app.tossit.widget

/**
 * Flou proche d'un flou gaussien : [passes] flous en boîte, horizontal puis vertical, bords prolongés.
 * Pixels ARGB, [w] × [h], lignes à la suite.
 */
fun boxBlur(pixels: IntArray, w: Int, h: Int, radius: Int, passes: Int = 3): IntArray {
    val a = pixels.copyOf()
    val b = IntArray(pixels.size)
    repeat(passes) {
        blurRows(a, b, w, h, radius) // b est transposée : ses lignes sont les colonnes de a
        blurRows(b, a, h, w, radius) // retransposée : a retrouve son orientation, floue dans les deux sens
    }
    return a
}

/** Floute chaque ligne de [src] (w × h) et l'écrit transposée dans [dst] (h × w). */
private fun blurRows(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
    val size = 2 * r + 1
    for (y in 0 until h) {
        val row = y * w
        var sa = 0; var sr = 0; var sg = 0; var sb = 0
        for (i in -r..r) {
            val p = src[row + i.coerceIn(0, w - 1)]
            sa += p ushr 24; sr += p shr 16 and 0xFF; sg += p shr 8 and 0xFF; sb += p and 0xFF
        }
        for (x in 0 until w) {
            dst[x * h + y] = (sa / size shl 24) or (sr / size shl 16) or (sg / size shl 8) or (sb / size)
            val out = src[row + (x - r).coerceIn(0, w - 1)]
            val inn = src[row + (x + r + 1).coerceIn(0, w - 1)]
            sa += (inn ushr 24) - (out ushr 24)
            sr += (inn shr 16 and 0xFF) - (out shr 16 and 0xFF)
            sg += (inn shr 8 and 0xFF) - (out shr 8 and 0xFF)
            sb += (inn and 0xFF) - (out and 0xFF)
        }
    }
}
