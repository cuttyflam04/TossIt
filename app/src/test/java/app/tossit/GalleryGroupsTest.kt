package app.tossit

import app.tossit.data.MediaItem
import app.tossit.gallery.GroupLabel
import app.tossit.gallery.groupMedia
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class GalleryGroupsTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val today = LocalDate.of(2026, 11, 17)
    private var nextId = 1L

    private fun at(y: Int, m: Int, d: Int, h: Int = 12, min: Int = 0) = MediaItem(
        id = nextId++, isVideo = false, name = "x.jpg", relativePath = "DCIM/",
        dateTaken = LocalDateTime.of(y, m, d, h, min).atZone(zone).toInstant().toEpochMilli(),
        size = 1, width = 1, height = 1, isFavorite = false,
    )

    @Test
    fun labels_today_yesterday_day_lastYear() {
        val items = listOf(at(2026, 11, 17), at(2026, 11, 16), at(2026, 3, 2), at(2025, 12, 31))
        val labels = groupMedia(items, today, zone, byMonth = false).map { it.label }
        assertEquals(
            listOf(GroupLabel.Today, GroupLabel.Yesterday, GroupLabel.Day(LocalDate.of(2026, 3, 2), false), GroupLabel.Day(LocalDate.of(2025, 12, 31), true)),
            labels,
        )
    }

    @Test
    fun sameDay_oneGroup_keepsOrder() {
        val a = at(2026, 3, 2, 18); val b = at(2026, 3, 2, 9)
        val groups = groupMedia(listOf(a, b), today, zone, byMonth = false)
        assertEquals(1, groups.size)
        assertEquals(listOf(a, b), groups[0].items)
    }

    @Test
    fun byMonth_oneGroupPerMonth() {
        val items = listOf(at(2026, 11, 17), at(2026, 11, 1), at(2026, 10, 30), at(2025, 10, 30))
        val labels = groupMedia(items, today, zone, byMonth = true).map { it.label }
        assertEquals(
            listOf(GroupLabel.Month(YearMonth.of(2026, 11), false), GroupLabel.Month(YearMonth.of(2026, 10), false), GroupLabel.Month(YearMonth.of(2025, 10), true)),
            labels,
        )
    }

    @Test
    fun empty() {
        assertEquals(emptyList<Any>(), groupMedia(emptyList(), today, zone, byMonth = false))
    }

    @Test
    fun lateEvening_staysSameLocalDay() {
        val groups = groupMedia(listOf(at(2026, 11, 16, 23, 30)), today, zone, byMonth = false)
        assertEquals(GroupLabel.Yesterday, groups[0].label)
    }

    /** Revue I-3 : une liste un instant mal triée (ré-insertion) ne doit pas produire deux clés identiques. */
    @Test
    fun keys_uniqueEvenIfListNotSorted() {
        val items = listOf(at(2026, 3, 3), at(2026, 3, 2), at(2026, 3, 3))
        val keys = groupMedia(items, today, zone, byMonth = false).map { it.key }
        assertEquals(keys.toSet().size, keys.size)
    }

    @Test
    fun keys_areUnique() {
        val items = listOf(at(2026, 11, 17), at(2026, 11, 16), at(2026, 3, 2))
        val keys = groupMedia(items, today, zone, byMonth = false).map { it.key }
        assertEquals(keys.toSet().size, keys.size)
    }
}
