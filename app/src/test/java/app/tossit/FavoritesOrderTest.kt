package app.tossit

import app.tossit.favorites.keepOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class FavoritesOrderTest {
    private fun order(previous: List<Int>, fresh: List<Int>) = keepOrder(previous, fresh) { it }

    @Test
    fun known_keepTheirRank_newGoLast() {
        assertEquals(listOf(3, 1, 2, 4), order(listOf(3, 1, 2), listOf(1, 2, 3, 4)))
    }

    @Test
    fun vanished_areRemoved() {
        assertEquals(listOf(3, 2), order(listOf(3, 1, 2), listOf(2, 3)))
    }

    @Test
    fun croppedVersion_alreadyInPlace_staysThere() {
        // le ViewModel a déjà mis la version rognée (9) au rang de l'original (1)
        assertEquals(listOf(3, 9, 2), order(listOf(3, 9, 2), listOf(2, 3, 9)))
    }
}
