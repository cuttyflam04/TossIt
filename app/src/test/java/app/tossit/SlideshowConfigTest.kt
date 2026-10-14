package app.tossit

import app.tossit.data.MediaItem
import app.tossit.slideshow.SlideLength
import app.tossit.slideshow.SlideType
import app.tossit.slideshow.SlideshowConfig
import app.tossit.slideshow.buildSequence
import app.tossit.slideshow.previewItems
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class SlideshowConfigTest {
    // 3 photos (1..3) puis 3 vidéos (4..6), dateTaken = id ; données dans le désordre.
    private val items = listOf(5L, 2L, 6L, 1L, 4L, 3L).map { id ->
        MediaItem(id, isVideo = id > 3, name = "$id", relativePath = "", dateTaken = id, size = 0, width = 0, height = 0, isFavorite = false)
    }

    private fun ids(cfg: SlideshowConfig) = buildSequence(items, cfg, Random(42)).map { it.id }

    @Test
    fun type_photos_filters() {
        assertEquals(setOf(1L, 2L, 3L), ids(SlideshowConfig(type = SlideType.PHOTOS)).toSet())
        assertEquals(3, ids(SlideshowConfig(type = SlideType.PHOTOS)).size)
    }

    @Test
    fun chronological_sorted() {
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L), ids(SlideshowConfig(shuffle = false)))
    }

    @Test
    fun count_truncates() {
        assertEquals(2, ids(SlideshowConfig(length = SlideLength.Count(2))).size)
    }

    @Test
    fun count_larger_than_items() {
        val result = ids(SlideshowConfig(length = SlideLength.Count(10)))
        assertEquals(6, result.size)
        assertEquals(6, result.toSet().size)
    }

    // Aperçu de l'écran vitrine : des photos seulement, 8 au plus, dans l'ordre choisi.
    @Test
    fun preview_shows_only_photos() {
        val ids = previewItems(items, SlideshowConfig(shuffle = false), Random(1)).map { it.id }
        assertEquals(listOf(1L, 2L, 3L), ids)
    }

    @Test
    fun preview_is_empty_for_videos_only() {
        assertTrue(previewItems(items, SlideshowConfig(type = SlideType.VIDEOS), Random(1)).isEmpty())
    }

    @Test
    fun preview_keeps_at_most_eight_and_ignores_length() {
        val many = (1L..20L).map { MediaItem(it, isVideo = false, name = "$it", relativePath = "", dateTaken = it, size = 0, width = 0, height = 0, isFavorite = false) }
        val cfg = SlideshowConfig(shuffle = false, length = SlideLength.Count(3))
        assertEquals((1L..8L).toList(), previewItems(many, cfg, Random(1)).map { it.id })
    }
}
