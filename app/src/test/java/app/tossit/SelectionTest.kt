package app.tossit

import app.tossit.data.MediaItem
import app.tossit.gallery.dragSelect
import app.tossit.gallery.favoriteTarget
import app.tossit.gallery.toggleGroup
import org.junit.Assert.assertEquals
import org.junit.Test

class SelectionTest {
    private val ids = listOf(10L, 11L, 12L, 13L, 14L, 15L)

    @Test
    fun drag_forward_selectsRange() {
        assertEquals(setOf(11L, 12L, 13L), dragSelect(emptySet(), ids, anchor = 1, current = 3, adding = true))
    }

    @Test
    fun drag_backward_selectsRange() {
        assertEquals(setOf(12L, 13L, 14L), dragSelect(emptySet(), ids, anchor = 4, current = 2, adding = true))
    }

    @Test
    fun drag_back_restoresLeftItems() {
        val base = setOf(15L) // déjà coché avant le geste
        // le doigt est allé jusqu'à 5 puis est revenu à 3 : 4 et 5 retrouvent leur état d'avant
        assertEquals(setOf(11L, 12L, 13L, 15L), dragSelect(base, ids, anchor = 1, current = 3, adding = true))
    }

    @Test
    fun drag_unselecting() {
        val base = ids.toSet()
        assertEquals(setOf(10L, 14L, 15L), dragSelect(base, ids, anchor = 1, current = 3, adding = false))
    }

    @Test
    fun drag_outOfBounds_isClamped() {
        assertEquals(setOf(14L, 15L), dragSelect(emptySet(), ids, anchor = 4, current = 99, adding = true))
    }

    @Test
    fun group_toggle() {
        assertEquals(setOf(1L, 2L, 3L), toggleGroup(setOf(1L), listOf(2L, 3L)))
        assertEquals(setOf(1L), toggleGroup(setOf(1L, 2L, 3L), listOf(2L, 3L)))
    }

    private fun fav(id: Long, f: Boolean) = MediaItem(id, false, "x", "A/", 0, 1, 1, 1, f)

    @Test
    fun favorite_addsUnlessAllAlready() {
        assertEquals(true, favoriteTarget(listOf(fav(1, true), fav(2, false))))
        assertEquals(false, favoriteTarget(listOf(fav(1, true), fav(2, true))))
    }
}
