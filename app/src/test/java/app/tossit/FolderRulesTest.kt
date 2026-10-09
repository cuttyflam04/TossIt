package app.tossit

import app.tossit.random.folderAccepts
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Android n'accepte les photos que sous DCIM/ et Pictures/, les vidéos aussi sous Movies/. */
class FolderRulesTest {
    @Test
    fun photos_only_in_dcim_and_pictures() {
        assertTrue(folderAccepts("DCIM/Camera/", isVideo = false))
        assertTrue(folderAccepts("Pictures/Vacances/", isVideo = false))
        assertFalse(folderAccepts("Movies/Clips/", isVideo = false))
        assertFalse(folderAccepts("Download/", isVideo = false))
        assertFalse(folderAccepts("Music/", isVideo = false))
    }

    @Test
    fun videos_also_in_movies() {
        assertTrue(folderAccepts("Movies/Clips/", isVideo = true))
        assertTrue(folderAccepts("DCIM/Camera/", isVideo = true))
        assertFalse(folderAccepts("Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video/", isVideo = true))
    }
}
