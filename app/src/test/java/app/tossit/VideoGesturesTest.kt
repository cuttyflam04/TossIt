package app.tossit

import app.tossit.media.GestureEffect
import app.tossit.media.GestureEffect.FastEnd
import app.tossit.media.GestureEffect.FastStart
import app.tossit.media.GestureEffect.LockProgress
import app.tossit.media.GestureEffect.Locked
import app.tossit.media.GestureEffect.Seek
import app.tossit.media.GestureEffect.Tap
import app.tossit.media.GestureEffect.TogglePlay
import app.tossit.media.VideoGestures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Écran de 900 px de large : gauche < 300, centre, droite > 600. Appui long 500 ms, double toucher 300 ms. */
class VideoGesturesTest {
    private fun g() = VideoGestures(
        width = 900f, seekSeconds = 5, longPressMs = 500, doubleTapMs = 300,
        tolerancePx = 30f, lockDistancePx = 100f, holdMs = 350, stepMs = 200, seekWindowMs = 800,
    )

    /** Avance l'horloge jusqu'à [t] en déclenchant les délais échus, comme la couche Compose. */
    private fun VideoGestures.runUntil(t: Long): List<GestureEffect> {
        val out = mutableListOf<GestureEffect>()
        while (true) {
            val d = deadline ?: break
            if (d > t) break
            out += timeout(d)
        }
        return out
    }

    @Test
    fun singleTap_isReportedAfterDoubleTapDelay() {
        val g = g()
        assertEquals(emptyList<GestureEffect>(), g.down(0, 450f, 500f))
        assertEquals(emptyList<GestureEffect>(), g.up(80))
        assertEquals(listOf(Tap(0.5f)), g.runUntil(380))
        assertNull(g.deadline)
    }

    @Test
    fun doubleTapRight_seeksForwardOnSecondDown() {
        val g = g()
        g.down(0, 800f, 500f); g.up(60)
        assertEquals(listOf(Seek(1, 5000, 5)), g.down(150, 820f, 500f))
        assertTrue(g.claimed)
        g.up(200)
        assertEquals(emptyList<GestureEffect>(), g.runUntil(2000)) // pas de Tap après un saut
    }

    @Test
    fun doubleTapLeft_seeksBackward() {
        val g = g()
        g.down(0, 100f, 500f); g.up(60)
        assertEquals(listOf(Seek(-1, 5000, 5)), g.down(150, 90f, 500f))
    }

    @Test
    fun doubleTapCenter_togglesPlay() {
        val g = g()
        g.down(0, 450f, 500f); g.up(60)
        assertEquals(listOf(TogglePlay), g.down(150, 450f, 500f))
        g.up(200)
        assertEquals(emptyList<GestureEffect>(), g.runUntil(2000))
    }

    @Test
    fun quickTapsAfterSeek_addUp_andNeverBecomeTaps() {
        val g = g()
        g.down(0, 800f, 500f); g.up(60)
        g.down(150, 800f, 500f); g.up(200)
        assertEquals(listOf(Seek(1, 5000, 10)), g.down(500, 800f, 500f))
        g.up(550)
        assertEquals(listOf(Seek(1, 5000, 15)), g.down(900, 800f, 500f))
        g.up(950)
        assertEquals(emptyList<GestureEffect>(), g.runUntil(3000))
    }

    @Test
    fun seekWindow_expires_thenTapIsNormal() {
        val g = g()
        g.down(0, 800f, 500f); g.up(60)
        g.down(150, 800f, 500f); g.up(200)
        g.runUntil(1100) // fenêtre de 800 ms finie
        assertEquals(emptyList<GestureEffect>(), g.down(1200, 800f, 500f))
        g.up(1250)
        assertEquals(listOf(Tap(800f / 900f)), g.runUntil(1600))
    }

    @Test
    fun tapOtherSideDuringSeekWindow_isNotASeek() {
        val g = g()
        g.down(0, 800f, 500f); g.up(60)
        g.down(150, 800f, 500f); g.up(200)
        assertEquals(emptyList<GestureEffect>(), g.down(400, 100f, 500f))
        g.up(450)
        assertEquals(listOf(Tap(100f / 900f)), g.runUntil(800))
    }

    @Test
    fun doubleTapHold_stepsOneSecondRegularly() {
        val g = g()
        g.down(0, 800f, 500f); g.up(60)
        g.down(150, 800f, 500f) // +5
        // tenir : premier pas à 150 + 350 = 500, puis toutes les 200 ms
        assertEquals(listOf(Seek(1, 1000, 6), Seek(1, 1000, 7), Seek(1, 1000, 8)), g.runUntil(900))
        g.up(950)
        assertEquals(emptyList<GestureEffect>(), g.runUntil(3000))
    }

    @Test
    fun doubleTapHoldLeft_stepsBackward() {
        val g = g()
        g.down(0, 100f, 500f); g.up(60)
        g.down(150, 100f, 500f)
        assertEquals(listOf(Seek(-1, 1000, 6)), g.runUntil(500))
    }

    @Test
    fun longPress_startsFast_evenWithSmallJitter() {
        val g = g()
        g.down(0, 450f, 500f)
        assertFalse(g.claimed)
        assertEquals(emptyList<GestureEffect>(), g.move(200, 465f, 512f)) // ~19 px : sous la tolérance
        assertEquals(listOf(FastStart), g.runUntil(500))
        assertTrue(g.claimed)
        assertEquals(listOf(FastEnd), g.up(900))
    }

    @Test
    fun movingBeyondToleranceBeforeDelay_isASwipe() {
        val g = g()
        g.down(0, 450f, 500f)
        g.move(150, 500f, 500f) // 50 px
        assertFalse(g.claimed)
        assertEquals(emptyList<GestureEffect>(), g.runUntil(2000))
        assertEquals(emptyList<GestureEffect>(), g.up(2100))
        assertEquals(emptyList<GestureEffect>(), g.runUntil(3000))
    }

    @Test
    fun lockRing_fillsWithDistanceInAnyDirection_andCanEmpty() {
        val g = g()
        g.down(0, 450f, 500f)
        g.runUntil(500)
        assertEquals(listOf(LockProgress(0.5f)), g.move(600, 450f, 450f)) // vers le haut
        assertEquals(listOf(LockProgress(0.3f)), g.move(650, 480f, 500f)) // retour, puis vers la droite
        assertEquals(listOf(LockProgress(1f), Locked), g.move(700, 450f, 600f)) // vers le bas
        assertEquals(emptyList<GestureEffect>(), g.move(750, 450f, 500f)) // verrouillé : ne se vide plus
        assertEquals(listOf(FastEnd), g.up(800))
    }

    @Test
    fun fastStart_beatsPendingDoubleTap_onlyOnFirstPress() {
        val g = g()
        g.down(0, 800f, 500f)
        assertEquals(listOf(FastStart), g.runUntil(500)) // un appui long sur un côté accélère aussi
    }
}
