package app.tossit

import app.tossit.export.pickAll
import app.tossit.export.togglePick
import org.junit.Assert.assertEquals
import org.junit.Test

/** Sélection de l'atelier : l'ordre des touchers est l'ordre de la vidéo, plafonnée. */
class AtelierPicksTest {
    @Test
    fun picks_keep_the_order_of_taps() {
        var picks = emptyList<Long>()
        for (id in listOf(5L, 2L, 9L)) picks = togglePick(picks, id, max = 10)
        assertEquals(listOf(5L, 2L, 9L), picks)
    }

    @Test
    fun tapping_again_removes_and_renumbers() {
        val picks = togglePick(listOf(5L, 2L, 9L), 2L, max = 10)
        assertEquals(listOf(5L, 9L), picks) // 9 devient la 2e
    }

    @Test
    fun the_limit_is_respected() {
        assertEquals(listOf(1L, 2L), togglePick(listOf(1L, 2L), 3L, max = 2))
        assertEquals(listOf(1L), togglePick(listOf(1L, 2L), 2L, max = 2)) // retirer reste possible
    }

    @Test
    fun all_takes_in_display_order_up_to_the_limit() {
        assertEquals(listOf(7L, 8L, 9L), pickAll(listOf(7L, 8L, 9L, 10L), max = 3))
    }
}
