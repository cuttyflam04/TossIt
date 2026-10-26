package app.tossit

import app.tossit.export.MusicComposer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt

/** Musique composée par l'app : reproductible, variée, audible, jamais écrêtée. */
class MusicComposerTest {
    private fun seconds(seed: Long, s: Int) = MusicComposer(seed).render(44_100 * s)

    @Test
    fun same_seed_same_music() = assertArrayEquals(seconds(42, 3), seconds(42, 3))

    @Test
    fun another_seed_another_music() = assertFalse(seconds(1, 3).contentEquals(seconds(2, 3)))

    @Test
    fun audible_but_never_clipped() {
        val s = seconds(7, 8)
        val peak = s.maxOf { abs(it.toInt()) }
        val rms = sqrt(s.sumOf { it.toDouble() * it } / s.size)
        assertTrue("crête $peak", peak < Short.MAX_VALUE * 0.95)
        assertTrue("trop faible : $rms", rms > 600)
    }

    @Test
    fun rendering_in_blocks_matches_rendering_at_once() {
        val whole = MusicComposer(9).render(10_000)
        val composer = MusicComposer(9)
        val parts = composer.render(3_000) + composer.render(7_000)
        assertArrayEquals(whole, parts)
    }

    @Test
    fun wav_has_the_right_length() {
        val file = File.createTempFile("tossit", ".wav")
        try {
            MusicComposer(3).writeWav(file, 2_000_000)
            assertEquals(44L + 2 * 44_100 * 4, file.length())
        } finally {
            file.delete()
        }
    }
}
