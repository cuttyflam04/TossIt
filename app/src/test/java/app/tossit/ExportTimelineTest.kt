package app.tossit

import app.tossit.export.ExportTimeline
import app.tossit.export.maxPhotos
import app.tossit.export.planExport
import app.tossit.slideshow.SlideTransition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Ligne de temps de l'export : quelle diapo, quelle transition, à quel instant. */
class ExportTimelineTest {
    @Test
    fun first_slide_has_no_transition() {
        val plan = planExport(4, SlideTransition.CUBE, Random(1))
        assertEquals(listOf(SlideTransition.NONE, SlideTransition.CUBE, SlideTransition.CUBE, SlideTransition.CUBE), plan.transitions)
        assertEquals(4, plan.sides.size)
    }

    @Test
    fun random_plan_never_repeats_a_transition() {
        val t = planExport(50, SlideTransition.RANDOM, Random(9)).transitions.drop(1)
        t.zipWithNext().forEach { (a, b) -> assertNotEquals(a, b) }
        assertTrue(t.all { it in SlideTransition.LIVELY })
    }

    @Test
    fun timeline_follows_the_slides_and_their_transitions() {
        val timeline = ExportTimeline(3, 5000, listOf(SlideTransition.NONE, SlideTransition.CUBE, SlideTransition.FLASH))
        assertEquals(15_000L, timeline.totalMs)

        val start = timeline.at(0)
        assertEquals(0, start.slide); assertNull(start.previous); assertEquals(1f, start.linear, 0f)

        val during = timeline.at(5000 + 375) // moitié du Cube (750 ms)
        assertEquals(1, during.slide); assertEquals(0, during.previous); assertEquals(0.5f, during.linear, 0.001f)
        assertEquals(375L, during.slideMs); assertEquals(5375L, during.previousMs)

        val after = timeline.at(5000 + 2000)
        assertEquals(1, after.slide); assertNull(after.previous); assertEquals(1f, after.linear, 0f)

        assertEquals(2, timeline.at(14_999).slide)
        assertEquals(2, timeline.at(20_000).slide) // au-delà : dernière diapo
    }

    @Test
    fun five_minutes_at_most() {
        assertEquals(100, maxPhotos(3))
        assertEquals(60, maxPhotos(5))
        assertEquals(15, maxPhotos(20))
    }
}
