package app.tossit

import app.tossit.crop.detectContentRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.random.Random

/**
 * Images fabriquées de 400 × 800 : fond uni de « capture d'écran », « photo » = pixels de couleurs variées,
 * « texte » = pixels noirs et blancs seulement.
 */
class ContentDetectTest {
    private val w = 400
    private val h = 800
    private val background = 0xFFF5F5F5.toInt()

    private fun canvas() = IntArray(w * h) { background }

    private fun IntArray.photo(l: Int, t: Int, r: Int, b: Int, random: Random = Random(1)) {
        for (y in t until b) for (x in l until r) this[y * w + x] = (0xFF shl 24) or random.nextInt(0x1000000)
    }

    private fun IntArray.text(l: Int, t: Int, r: Int, b: Int, random: Random = Random(2)) {
        for (y in t until b) for (x in l until r) this[y * w + x] = if (random.nextInt(4) == 0) 0xFF000000.toInt() else background
    }

    /** Tolérance : un bloc de détection (1/40 de la largeur ou de la hauteur, arrondi). */
    private fun assertNear(expected: Float, actual: Float) = assertEquals(expected, actual, 0.04f)

    @Test
    fun finds_photo_on_plain_background() {
        val px = canvas().apply { photo(100, 200, 300, 450) }
        val r = detectContentRect(px, w, h)
        assertNotNull(r)
        assertNear(100f / w, r!![0]); assertNear(200f / h, r[1]); assertNear(300f / w, r[2]); assertNear(450f / h, r[3])
    }

    @Test
    fun ignores_text_next_to_photo() {
        val px = canvas().apply {
            text(20, 20, 380, 180)
            photo(40, 300, 360, 600)
            text(20, 650, 380, 780)
        }
        val r = detectContentRect(px, w, h)!!
        assertNear(40f / w, r[0]); assertNear(300f / h, r[1]); assertNear(360f / w, r[2]); assertNear(600f / h, r[3])
    }

    @Test
    fun plain_image_gives_nothing() {
        assertNull(detectContentRect(canvas(), w, h))
    }

    @Test
    fun text_only_gives_nothing() {
        assertNull(detectContentRect(canvas().apply { text(0, 0, w, h) }, w, h))
    }

    @Test
    fun full_photo_gives_nothing_to_crop() {
        assertNull(detectContentRect(canvas().apply { photo(0, 0, w, h) }, w, h))
    }
}
