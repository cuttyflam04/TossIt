package app.tossit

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
}
