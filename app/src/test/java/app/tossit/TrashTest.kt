package app.tossit

import app.tossit.gallery.daysLeft
import app.tossit.gallery.trashDisplayName
import org.junit.Assert.assertEquals
import org.junit.Test

class TrashTest {
    private val day = 86_400_000L

    @Test
    fun daysLeft_roundsUp_andNeverNegative() {
        val now = 1_000 * day
        assertEquals(30, daysLeft(expiresAt = now + 30 * day, now = now))
        assertEquals(12, daysLeft(expiresAt = now + 11 * day + 1, now = now)) // 11 j et un peu = 12 j
        assertEquals(1, daysLeft(expiresAt = now + 1, now = now))
        assertEquals(0, daysLeft(expiresAt = now - day, now = now))
    }

    @Test
    fun displayName_dropsTrashedPrefix() {
        assertEquals("IMG_1234.jpg", trashDisplayName(".trashed-1794861431-IMG_1234.jpg"))
        assertEquals("photo-2-3.png", trashDisplayName(".trashed-1794861431-photo-2-3.png"))
        assertEquals("normal.jpg", trashDisplayName("normal.jpg"))
    }
}
