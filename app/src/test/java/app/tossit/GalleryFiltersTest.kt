package app.tossit

import app.tossit.data.MediaItem
import app.tossit.gallery.GroupLabel
import app.tossit.gallery.albumItems
import app.tossit.gallery.albums
import app.tossit.gallery.groupMedia
import app.tossit.gallery.insertByDate
import app.tossit.gallery.recents
import app.tossit.gallery.visiblePhotos
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class GalleryFiltersTest {
    private fun m(id: Long, path: String, taken: Long, added: Long = taken) = MediaItem(
        id = id, isVideo = false, name = "$id.jpg", relativePath = path, dateTaken = taken,
        size = 1, width = 1, height = 1, isFavorite = false, dateAdded = added,
    )

    // déjà triés par date de prise décroissante, comme la liste de la galerie
    private val all = listOf(
        m(1, "DCIM/Camera/", 500, added = 100),
        m(2, "Download/", 400, added = 900),
        m(3, "Pictures/Screenshots/", 300, added = 300),
        m(4, "DCIM/Camera/", 200, added = 200),
        m(5, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Stickers/", 100, added = 800),
    )

    @Test
    fun hiddenFolders_areLeftOutOfPhotos() {
        val hidden = setOf("Download/", "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Stickers/")
        assertEquals(listOf(1L, 3L, 4L), visiblePhotos(all, hidden).map { it.id })
    }

    @Test
    fun recents_sortedByDateAdded() {
        assertEquals(listOf(2L, 5L, 3L, 4L, 1L), recents(all).map { it.id })
    }

    @Test
    fun albumItems_keepGalleryOrder() {
        assertEquals(listOf(1L, 4L), albumItems(all, "DCIM/Camera/").map { it.id })
    }

    @Test
    fun albums_pinnedFirst_thenByName_withCoverAndCount() {
        val list = albums(all, pinned = listOf("Pictures/Screenshots/"), hidden = setOf("Download/"))
        assertEquals(
            listOf("Pictures/Screenshots/", "DCIM/Camera/", "Download/", "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Stickers/"),
            list.map { it.path },
        )
        val camera = list.first { it.path == "DCIM/Camera/" }
        assertEquals("Camera", camera.name)
        assertEquals(2, camera.count)
        assertEquals(1L, camera.cover.id) // le plus récent
        assertEquals(true, list.first { it.path == "Download/" }.hidden)
    }

    /** Revue I-3 : remettre un média à sa place par sa date, pas par un rang qui a pu changer. */
    @Test
    fun insertByDate_keepsDescendingOrder() {
        val list = listOf(m(1, "A/", 500), m(2, "A/", 300), m(3, "A/", 100))
        assertEquals(listOf(1L, 4L, 2L, 3L), insertByDate(list, m(4, "A/", 400)).map { it.id })
        assertEquals(listOf(4L, 1L, 2L, 3L), insertByDate(list, m(4, "A/", 900)).map { it.id })
        assertEquals(listOf(1L, 2L, 3L, 4L), insertByDate(list, m(4, "A/", 50)).map { it.id })
        assertEquals(listOf(1L, 2L, 3L), insertByDate(list, m(2, "A/", 300)).map { it.id }) // déjà là : pas de doublon
    }

    @Test
    fun groupMedia_canUseDateAdded() {
        val zone = ZoneId.of("UTC")
        val day = 86_400_000L
        val today = LocalDate.of(1970, 1, 11)
        val items = listOf(m(1, "A/", taken = 0, added = 10 * day), m(2, "A/", taken = 0, added = 9 * day))
        val labels = groupMedia(items, today, zone, byMonth = false) { it.dateAdded }.map { it.label }
        assertEquals(listOf(GroupLabel.Today, GroupLabel.Yesterday), labels)
    }
}
