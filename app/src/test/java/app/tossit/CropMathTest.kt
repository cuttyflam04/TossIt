package app.tossit

import app.tossit.crop.cropTargetPath
import app.tossit.crop.lockAspect
import app.tossit.crop.mapCropRect
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** Image brute de 4000 × 3000 ; le rect est en fractions de l'image affichée (après rotation EXIF). */
class CropMathTest {
    private fun map(rotation: Int) = mapCropRect(0f, 0f, 0.5f, 0.5f, rotation, 4000, 3000)

    @Test
    fun rotation0_identity() {
        assertArrayEquals(intArrayOf(0, 0, 2000, 1500), map(0))
    }

    @Test
    fun rotation90() {
        // Affichée en 3000 × 4000 : le quart haut-gauche affiché est le quart bas-gauche du brut.
        assertArrayEquals(intArrayOf(0, 1500, 2000, 3000), map(90))
    }

    @Test
    fun rotation180() {
        assertArrayEquals(intArrayOf(2000, 1500, 4000, 3000), map(180))
    }

    @Test
    fun rotation270() {
        assertArrayEquals(intArrayOf(2000, 0, 4000, 1500), map(270))
    }

    @Test
    fun lockAspect_square() {
        val r = lockAspect(floatArrayOf(0f, 0f, 1f, 1f), ratio = 1f, imageAspect = 4f / 3f)
        assertEquals((r[2] - r[0]) * 4000, (r[3] - r[1]) * 3000, 0.5f)
    }

    @Test
    fun lockAspect_free_keeps_rect() {
        val rect = floatArrayOf(0.1f, 0.2f, 0.7f, 0.9f)
        assertArrayEquals(rect, lockAspect(rect, ratio = null, imageAspect = 4f / 3f), 0f)
    }

    // Android n'accepte une nouvelle image que dans DCIM/ ou Pictures/ (vu sur l'appareil : IllegalArgumentException).
    @Test
    fun cropTarget_keeps_allowed_folders() {
        assertEquals("DCIM/Toss it Test/", cropTargetPath("DCIM/Toss it Test/"))
        assertEquals("Pictures/Vacances/", cropTargetPath("Pictures/Vacances/"))
    }

    @Test
    fun cropTarget_falls_back_for_other_folders() {
        assertEquals("Pictures/TossIt/", cropTargetPath("Download/"))
        assertEquals("Pictures/TossIt/", cropTargetPath("LocalSend/"))
        assertEquals("Pictures/TossIt/", cropTargetPath("Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/"))
    }
}
