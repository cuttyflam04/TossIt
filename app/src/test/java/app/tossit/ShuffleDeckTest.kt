package app.tossit

import app.tossit.deck.ShuffleDeck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ShuffleDeckTest {
    private val ids = (1L..10L).toList()
    private fun deck() = ShuffleDeck.shuffled(ids, Random(42))

    @Test
    fun shuffled_contains_all_once() {
        assertEquals(ids, deck().order.sorted())
    }

    @Test
    fun next_walks_without_repeat() {
        val d = deck()
        val seen = List(10) { d.current()!!.also { d.next() } }
        assertEquals(10, seen.toSet().size)
        assertTrue(d.isExhausted)
        assertNull(d.current())
    }

    @Test
    fun remove_current_advances() {
        val d = deck()
        d.next(); d.next()
        val position = d.position
        val following = d.order[position + 1]
        d.remove(d.current()!!)
        assertEquals(following, d.current())
        assertEquals(position, d.position)
    }

    @Test
    fun remove_before_position_shifts() {
        val d = deck()
        d.next(); d.next(); d.next()
        val current = d.current()
        assertEquals(0, d.remove(d.order[0]))
        assertEquals(2, d.position)
        assertEquals(current, d.current())
    }

    @Test
    fun remove_absent_returns_minus_one() {
        assertEquals(-1, deck().remove(99L))
    }

    @Test
    fun reinsert_restores_index() {
        val d = deck()
        d.next(); d.next()
        val x = d.current()!!
        val i = d.remove(x)
        d.next()
        val current = d.current()
        d.reinsert(x, i)
        assertEquals(i, d.order.indexOf(x))
        assertEquals(current, d.current())
    }

    @Test
    fun reinsert_at_position_shows_it_again() {
        val d = deck()
        val x = d.current()!!
        d.reinsert(x, d.remove(x))
        assertEquals(x, d.current())
    }

    @Test
    fun insertNew_only_in_unseen() {
        val d = deck()
        repeat(5) { d.next() }
        val seen = d.order.take(6)
        d.insertNew(listOf(11L, 12L), Random(42))
        assertTrue(d.order.indexOf(11L) > 5)
        assertTrue(d.order.indexOf(12L) > 5)
        assertEquals(seen, d.order.take(6))
    }

    @Test
    fun insertNew_when_exhausted_becomes_current() {
        val d = deck()
        repeat(10) { d.next() }
        d.insertNew(listOf(11L), Random(42))
        assertEquals(11L, d.current())
    }

    @Test
    fun bringToFront_moves_to_position() {
        val d = deck()
        repeat(3) { d.next() }
        val before = d.order.toList()
        val x = before[7]
        d.bringToFront(x)
        assertEquals(x, d.current())
        assertEquals(3, d.position)
        assertEquals(before.take(3), d.order.take(3))
        assertEquals(before.drop(3) - x, d.order.drop(4))
    }

    @Test
    fun bringToFront_seen_is_noop() {
        val d = deck()
        repeat(3) { d.next() }
        val before = d.order.toList()
        d.bringToFront(before[1])
        assertEquals(before, d.order)
        assertEquals(3, d.position)
    }

    @Test
    fun previous_at_zero_stays() {
        val d = deck()
        d.previous()
        assertEquals(0, d.position)
    }
}
