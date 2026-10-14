package app.tossit

import app.tossit.slideshow.SlideTransition
import app.tossit.slideshow.SlideshowConfig
import app.tossit.slideshow.kenBurns
import app.tossit.slideshow.pickTransition
import app.tossit.slideshow.slideshowConfigFromJson
import app.tossit.slideshow.toJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

/** Transitions du diaporama : réglages, tirage au hasard, mouvement lent. */
class SlideTransitionTest {
    @Test
    fun new_defaults_are_random_with_slow_motion() {
        val cfg = SlideshowConfig()
        assertEquals(SlideTransition.RANDOM, cfg.transition)
        assertTrue(cfg.slowMotion)
    }

    @Test
    fun settings_round_trip() {
        val cfg = SlideshowConfig(transition = SlideTransition.CUBE, slowMotion = false)
        assertEquals(cfg, slideshowConfigFromJson(cfg.toJson()))
    }

    @Test
    fun old_settings_keep_an_explicit_no_transition() {
        val old = """{"source":"FOLDERS","type":"BOTH","shuffle":true,"photoSeconds":5,"videoMaxSeconds":0,"length":"loop","fade":false}"""
        assertEquals(SlideTransition.NONE, slideshowConfigFromJson(old).transition)
    }

    @Test
    fun old_default_fade_moves_to_the_new_default() {
        val old = """{"source":"FOLDERS","type":"BOTH","shuffle":true,"photoSeconds":5,"videoMaxSeconds":0,"length":"loop","fade":true}"""
        assertEquals(SlideTransition.RANDOM, slideshowConfigFromJson(old).transition)
    }

    @Test
    fun random_never_repeats_and_stays_lively() {
        val random = Random(7)
        var previous: SlideTransition? = null
        repeat(200) {
            val next = pickTransition(previous, random)
            assertNotEquals(previous, next)
            assertTrue(next in SlideTransition.LIVELY)
            previous = next
        }
    }

    @Test
    fun random_uses_every_lively_transition() {
        val random = Random(3)
        val seen = (1..300).map { pickTransition(null, random) }.toSet()
        assertEquals(SlideTransition.LIVELY.toSet(), seen)
    }

    @Test
    fun slow_motion_zooms_in_gently_and_pans_a_little() {
        repeat(50) { tick ->
            val k = kenBurns(tick)
            assertEquals(1f, k.fromScale, 0.001f)
            assertTrue(k.toScale in 1.08f..1.14f)
            assertTrue(abs(k.panX) <= 0.04f && abs(k.panY) <= 0.04f)
        }
        assertEquals(kenBurns(5), kenBurns(5)) // même diapo, même mouvement (recomposition sans saut)
        assertFalse((0 until 20).map { kenBurns(it) }.toSet().size < 5) // et de la variété d'une diapo à l'autre
    }
}
