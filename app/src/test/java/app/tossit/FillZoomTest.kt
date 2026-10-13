package app.tossit

import app.tossit.media.fillZoom
import org.junit.Assert.assertEquals
import org.junit.Test

/** Zoom de départ : remplir l'écran quand l'image laisse un peu de vide, sinon l'afficher en entier. */
class FillZoomTest {
    private val box = 500f / 700f // zone d'affichage portrait

    @Test
    fun same_shape_needs_no_zoom() = assertEquals(1f, fillZoom(box, box), 0.001f)

    @Test
    fun tall_screenshot_fills_the_width() = assertEquals(box / (9f / 20f), fillZoom(9f / 20f, box), 0.001f)

    @Test
    fun portrait_photo_fills() = assertEquals((3f / 4f) / box, fillZoom(3f / 4f, box), 0.001f)

    @Test
    fun landscape_photo_stays_whole() = assertEquals(1f, fillZoom(16f / 9f, box), 0.001f)

    @Test
    fun unknown_size_stays_whole() = assertEquals(1f, fillZoom(0f, box), 0.001f)
}
