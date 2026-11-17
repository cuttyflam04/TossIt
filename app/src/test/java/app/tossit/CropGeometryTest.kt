package app.tossit

import app.tossit.crop.Box
import app.tossit.crop.CropView
import app.tossit.crop.Handle
import app.tossit.crop.dragHandle
import app.tossit.crop.frameFractions
import app.tossit.crop.hitHandle
import app.tossit.crop.initialView
import app.tossit.crop.lerp
import app.tossit.crop.panImage
import app.tossit.crop.settle
import app.tossit.crop.zoomImage
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Zone de 1000 × 2000 px, image affichée de 2000 × 1000 (paysage). */
class CropGeometryTest {
    private val area = Box(0f, 0f, 1000f, 2000f)
    private val w = 2000f
    private val h = 1000f
    private val min = 96f
    private fun start() = initialView(w, h, area)

    private fun CropView.covers(): Boolean =
        offsetX <= frame.left + 0.01f && offsetY <= frame.top + 0.01f &&
            offsetX + scale * w >= frame.right - 0.01f && offsetY + scale * h >= frame.bottom - 0.01f

    @Test
    fun initialView_fitsWidth() {
        val v = start()
        assertEquals(0.5f, v.scale, 1e-4f)
        assertEquals(Box(0f, 750f, 1000f, 1250f), v.frame)
        assertEquals(0f, v.offsetX, 1e-4f)
        assertEquals(750f, v.offsetY, 1e-4f)
    }

    @Test
    fun hitHandle_cornerBeatsEdge() {
        val v = start()
        assertEquals(Handle.TOP_LEFT, hitHandle(v, 5f, 755f, 48f))
        assertEquals(Handle.TOP, hitHandle(v, 500f, 752f, 48f))
        assertEquals(Handle.BOTTOM_RIGHT, hitHandle(v, 990f, 1240f, 48f))
        assertEquals(Handle.INSIDE, hitHandle(v, 500f, 1000f, 48f))
        assertNull(hitHandle(v, 500f, 100f, 48f))
    }

    @Test
    fun dragLeft_clampedToImage() {
        val v = dragHandle(start(), Handle.LEFT, -100f, 0f, w, h, min)
        assertEquals(0f, v.frame.left, 1e-4f)
    }

    @Test
    fun dragCorner_respectsMinSize() {
        val v = dragHandle(start(), Handle.TOP_LEFT, 990f, 0f, w, h, min)
        assertEquals(min, v.frame.width, 1e-4f)
        assertEquals(1000f, v.frame.right, 1e-4f)
    }

    @Test
    fun dragCorner_movesBothEdges() {
        val v = dragHandle(start(), Handle.BOTTOM_RIGHT, -200f, -100f, w, h, min)
        assertEquals(Box(0f, 750f, 800f, 1150f), v.frame)
    }

    @Test
    fun pan_keepsImageCoveringFrame() {
        val narrowed = dragHandle(start(), Handle.RIGHT, -500f, 0f, w, h, min)
        val v = panImage(narrowed, 10_000f, 0f, w, h)
        assertEquals(narrowed.frame.left, v.offsetX, 1e-4f)
        val back = panImage(narrowed, -10_000f, 0f, w, h)
        assertEquals(narrowed.frame.right, back.offsetX + back.scale * w, 1e-3f)
        assertTrue(back.covers())
    }

    @Test
    fun zoom_neverBelowCover() {
        val v = zoomImage(start(), 0.1f, 500f, 1000f, w, h, 8f)
        assertTrue(v.covers())
        assertEquals(0.5f, v.scale, 1e-4f)
    }

    @Test
    fun zoom_inAroundFocus_keepsFocusPoint() {
        val v = zoomImage(start(), 2f, 500f, 1000f, w, h, 8f)
        assertEquals(1f, v.scale, 1e-4f)
        // le point d'image sous le doigt (1000, 500) reste sous le doigt
        assertEquals(500f, v.offsetX + v.scale * 1000f, 1e-3f)
        assertEquals(1000f, v.offsetY + v.scale * 500f, 1e-3f)
        assertTrue(v.covers())
    }

    @Test
    fun zoom_cappedAtMax() {
        // maxScale est absolu : l'écran passe 8 × l'échelle initiale
        val v = zoomImage(start(), 100f, 500f, 1000f, w, h, 4f)
        assertEquals(4f, v.scale, 1e-4f)
        assertTrue(v.covers())
    }

    @Test
    fun settle_keepsSameContent() {
        val narrowed = dragHandle(start(), Handle.RIGHT, -500f, 0f, w, h, min)
        val before = frameFractions(narrowed, w, h)
        val v = settle(narrowed, area)
        assertArrayEquals(before, frameFractions(v, w, h), 1e-4f)
        assertEquals(Box(0f, 500f, 1000f, 1500f), v.frame)
        assertTrue(v.covers())
    }

    @Test
    fun fractions_full() {
        assertArrayEquals(floatArrayOf(0f, 0f, 1f, 1f), frameFractions(start(), w, h), 1e-4f)
    }

    /** Revue finale I-1 : en float32, le cadre « égal » à l'image peut la dépasser d'un ULP ; coerceIn plantait. */
    @Test
    fun pan_and_zoom_doNotCrash_onFloatRounding() {
        val a = Box(63f, 105f, 1017f, 2067f) // écran 1080 × 2340, densité 2,625
        val v = initialView(3000f, 4000f, a)
        panImage(v, 5f, -5f, 3000f, 4000f)
        zoomImage(v, 1f, 500f, 1000f, 3000f, 4000f, v.scale * 8)
    }

    /** Revue finale I-1 : image plus étroite que la taille minimale (capture défilante). */
    @Test
    fun drag_onImageNarrowerThanMinSize_doesNotCrash() {
        val v = initialView(1080f, 20000f, area)
        // image affichée ~108 px de large, taille minimale 200 px
        val d = dragHandle(v, Handle.LEFT, 10f, 0f, 1080f, 20000f, 200f)
        assertTrue(d.frame.width > 0f)
        assertTrue(d.frame.left >= v.frame.left - 0.01f && d.frame.right <= v.frame.right + 0.01f)
    }

    @Test
    fun lerp_halfway() {
        val a = start()
        val b = a.copy(frame = Box(100f, 800f, 900f, 1200f), scale = 1f, offsetX = -10f, offsetY = 700f)
        val m = lerp(a, b, 0.5f)
        assertEquals(Box(50f, 775f, 950f, 1225f), m.frame)
        assertEquals(0.75f, m.scale, 1e-4f)
        assertEquals(-5f, m.offsetX, 1e-4f)
    }
}
