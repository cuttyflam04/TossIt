package app.tossit

import app.tossit.export.mixFrame
import app.tossit.export.musicGain
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** Musique de l'atelier : fondus et passage en stéréo. */
class MusicMathTest {
    private val video = 30_000_000L // 30 s

    @Test
    fun fades_in_then_plays_then_fades_out() {
        assertEquals(0f, musicGain(0, video), 0.001f)
        assertEquals(0.5f, musicGain(250_000, video), 0.001f)
        assertEquals(1f, musicGain(10_000_000, video), 0.001f)
        assertEquals(0.5f, musicGain(29_000_000, video), 0.001f)
        assertEquals(0f, musicGain(30_000_000, video), 0.001f)
    }

    @Test
    fun a_very_short_video_never_goes_above_the_lower_fade() {
        assertEquals(0.25f, musicGain(500_000, 1_000_000), 0.001f) // fin proche : la sortie l'emporte
    }

    @Test
    fun stereo_passes_through_with_the_gain() {
        assertArrayEquals(shortArrayOf(50, -50, 100, -100), mixFrame(shortArrayOf(100, -100, 200, -200), 2, 0.5f))
    }

    @Test
    fun surround_keeps_front_left_and_right() {
        val six = shortArrayOf(1, 2, 3, 4, 5, 6, 10, 20, 30, 40, 50, 60) // 2 trames de 6 canaux
        assertArrayEquals(shortArrayOf(1, 2, 10, 20), mixFrame(six, 6, 1f))
    }

    @Test
    fun mono_stays_mono_and_loud_samples_do_not_wrap() {
        assertArrayEquals(shortArrayOf(Short.MAX_VALUE, Short.MIN_VALUE), mixFrame(shortArrayOf(Short.MAX_VALUE, Short.MIN_VALUE), 1, 1f))
    }
}
