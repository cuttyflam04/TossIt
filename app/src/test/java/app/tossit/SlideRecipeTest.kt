package app.tossit

import app.tossit.slideshow.Layer
import app.tossit.slideshow.SlideTransition
import app.tossit.slideshow.ease
import app.tossit.slideshow.flashAlpha
import app.tossit.slideshow.layerFor
import app.tossit.slideshow.outgoingOnTop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Recette des transitions, partagée par l'écran et l'export vidéo. */
class SlideRecipeTest {
    private val lively = SlideTransition.entries - SlideTransition.RANDOM

    @Test
    fun at_the_end_the_incoming_slide_is_plainly_shown() {
        for (t in lively) {
            val l = layerFor(t, ease(t, 1f), outgoing = false, tick = 3)
            assertEquals("$t alpha", 1f, l.alpha, 0.001f)
            assertEquals("$t x", 0f, l.translationX, 0.001f)
            assertEquals("$t y", 0f, l.translationY, 0.001f)
            assertEquals("$t échelle", 1f, l.scale, 0.001f)
            assertEquals("$t rotation Y", 0f, l.rotationY, 0.001f)
            assertEquals("$t rotation Z", 0f, l.rotationZ, 0.001f)
            assertEquals("$t flou", 0f, l.blur, 0.001f)
            assertEquals("$t ombre", 0f, l.shade, 0.001f)
            assertTrue("$t iris", l.iris == null || l.iris == 1f)
        }
    }

    @Test
    fun at_the_start_the_outgoing_slide_is_still_untouched() {
        for (t in lively - SlideTransition.NONE) {
            val l = layerFor(t, 0f, outgoing = true)
            assertEquals("$t alpha", 1f, l.alpha, 0.001f)
            assertEquals("$t échelle", 1f, l.scale, 0.001f)
            for (v in listOf(l.translationX, l.translationY, l.rotationY, l.rotationZ, l.blur, l.shade)) assertEquals("$t", 0f, v, 0.001f)
        }
    }

    @Test
    fun going_back_mirrors_the_motion() {
        for (t in listOf(SlideTransition.CUBE, SlideTransition.FLIP, SlideTransition.PAGE)) {
            val fwd = layerFor(t, 0.3f, outgoing = true, dir = 1f)
            val back = layerFor(t, 0.3f, outgoing = true, dir = -1f)
            assertEquals("$t", fwd.rotationY, -back.rotationY, 0.001f)
            assertEquals("$t", fwd.translationX, -back.translationX, 0.001f)
        }
    }

    @Test
    fun toss_flies_to_the_drawn_side() {
        assertTrue(layerFor(SlideTransition.TOSS, 0.8f, outgoing = true, side = 1f).translationX > 0f)
        assertTrue(layerFor(SlideTransition.TOSS, 0.8f, outgoing = true, side = -1f).translationX < 0f)
        assertTrue(SlideTransition.TOSS.outgoingOnTop)
        assertTrue(!SlideTransition.TABLE.outgoingOnTop)
    }

    @Test
    fun flash_peaks_then_fades() {
        assertEquals(0f, flashAlpha(SlideTransition.FLASH, 0f), 0.001f)
        assertEquals(1f, flashAlpha(SlideTransition.FLASH, 0.35f), 0.001f)
        assertEquals(0f, flashAlpha(SlideTransition.FLASH, 1f), 0.001f)
        assertEquals(0f, flashAlpha(SlideTransition.CUBE, 0.35f), 0.001f)
    }

    @Test
    fun table_bounces_past_the_landing_then_settles() {
        val peak = (1..99).maxOf { SlideTransition.TABLE.ease(it / 100f) }
        assertTrue(peak > 1f)
        assertEquals(1f, SlideTransition.TABLE.ease(1f), 0.001f)
    }

    private fun ease(t: SlideTransition, x: Float) = t.ease(x)
}
