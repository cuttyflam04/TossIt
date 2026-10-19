package app.tossit

import app.tossit.update.UpdateInfo
import app.tossit.update.parseUpdateInfo
import app.tossit.update.sha256Hex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fichier de version publié sur le site : lecture, comparaison, empreinte. */
class UpdateInfoTest {
    private val json = """
        {"versionCode": 7, "versionName": "1.3",
         "apk": "https://aracho-dommum.pages.dev/repo/app.tossit_7.apk",
         "sha256": "ABCDEF0123",
         "notes": {"fr": "Nouveautés", "en": "What's new"}}
    """.trimIndent()

    @Test
    fun reads_the_published_file() {
        val info = parseUpdateInfo(json)!!
        assertEquals(7L, info.versionCode)
        assertEquals("1.3", info.versionName)
        assertEquals("https://aracho-dommum.pages.dev/repo/app.tossit_7.apk", info.apkUrl)
        assertEquals("abcdef0123", info.sha256) // comparée en minuscules
        assertEquals("Nouveautés", info.notes("fr"))
        assertEquals("What's new", info.notes("en"))
        assertEquals("What's new", info.notes("de")) // autre langue : anglais
    }

    @Test
    fun broken_or_incomplete_file_is_ignored() {
        assertNull(parseUpdateInfo("pas du json"))
        assertNull(parseUpdateInfo("""{"versionCode": 7}"""))
    }

    @Test
    fun only_https_downloads_are_accepted() {
        assertNull(parseUpdateInfo(json.replace("https://", "http://")))
    }

    @Test
    fun newer_means_a_higher_version_code() {
        val info = UpdateInfo(7, "1.3", "https://x/a.apk", "00", "", "")
        assertTrue(info.isNewerThan(6))
        assertFalse(info.isNewerThan(7))
        assertFalse(info.isNewerThan(8))
    }

    @Test
    fun sha256_matches_the_reference_vector() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256Hex("abc".byteInputStream()))
    }
}
