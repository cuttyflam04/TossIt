package app.tossit

import app.tossit.data.MediaItem
import app.tossit.gallery.searchMedia
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class GallerySearchTest {
    private val zone = ZoneId.of("Europe/Paris")

    private fun m(id: Long, name: String, path: String, y: Int, mo: Int, d: Int) = MediaItem(
        id = id, isVideo = false, name = name, relativePath = path,
        dateTaken = LocalDateTime.of(y, mo, d, 12, 0).atZone(zone).toInstant().toEpochMilli(),
        size = 1, width = 1, height = 1, isFavorite = false,
    )

    private val items = listOf(
        m(1, "IMG_2001.jpg", "DCIM/Camera/", 2025, 11, 12),
        m(2, "Screenshot_20261105_Mihon.jpg", "Pictures/Screenshots/", 2026, 11, 5),
        m(3, "vacances été.jpg", "Pictures/Vacances/", 2024, 8, 3),
        m(4, "chat.png", "Download/", 2026, 2, 12),
    )

    private fun ids(q: String) = searchMedia(items, q, zone).map { it.id }

    @Test
    fun byName_caseAndAccentInsensitive() {
        assertEquals(listOf(3L), ids("ÉTÉ"))
        assertEquals(listOf(2L), ids("mihon"))
    }

    @Test
    fun byFolder() {
        assertEquals(listOf(2L), ids("screenshots"))
        assertEquals(listOf(1L), ids("camera"))
    }

    @Test
    fun byYear_month_day() {
        assertEquals(listOf(2L, 4L), ids("2026"))
        assertEquals(listOf(1L, 2L), ids("novembre"))
        assertEquals(listOf(1L, 2L), ids("November"))
        assertEquals(listOf(3L), ids("aout"))
        assertEquals(listOf(1L, 4L), ids("12"))
    }

    @Test
    fun severalWords_allMustMatch() {
        assertEquals(listOf(1L), ids("novembre 2025"))
        assertEquals(listOf(4L), ids("12 février"))
    }

    /** Revue : le dossier, c'est son nom (« Camera »), pas tout le chemin (« DCIM » collerait à presque tout). */
    @Test
    fun folder_matchesNameNotWholePath() {
        assertEquals(emptyList<Long>(), ids("dcim"))
    }

    @Test
    fun blankQuery_matchesNothing() {
        assertEquals(emptyList<Long>(), ids("   "))
    }
}
