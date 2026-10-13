package app.tossit

import app.tossit.widget.boxBlur
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Flou du voile des widgets : un vrai flou (dégradé lisse), pas une pixélisation. */
class BlurTest {
    private fun gray(v: Int) = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    private fun level(p: Int) = p and 0xFF

    @Test
    fun uniform_image_stays_uniform() {
        val px = IntArray(6 * 4) { gray(120) }
        assertTrue(boxBlur(px, 6, 4, radius = 2).all { it == gray(120) })
    }

    @Test
    fun sharp_edge_becomes_a_smooth_ramp() {
        val w = 20
        val px = IntArray(w * 3) { i -> gray(if (i % w < w / 2) 0 else 255) }
        val row = boxBlur(px, w, 3, radius = 2).take(w).map(::level)
        assertTrue(row.zipWithNext().all { (a, b) -> b >= a }) // monte sans marche d'escalier inversée
        assertTrue(row.count { it in 1..254 } >= 6) // plusieurs valeurs intermédiaires : un dégradé
    }

    @Test
    fun non_square_images_keep_their_orientation() {
        // Bandes verticales : chaque colonne doit rester identique de haut en bas après le flou.
        val w = 7; val h = 3
        val px = IntArray(w * h) { i -> gray(if (i % w == 3) 255 else 0) }
        val out = boxBlur(px, w, h, radius = 1)
        for (x in 0 until w) for (y in 1 until h) assertEquals(out[x], out[y * w + x])
        assertEquals(0xFF, out[0] ushr 24) // opacité conservée
    }
}
