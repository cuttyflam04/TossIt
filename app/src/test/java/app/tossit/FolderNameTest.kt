package app.tossit

import app.tossit.random.validateFolderName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** validateFolderName renvoie l'identifiant du message d'erreur traduisible, ou null si le nom convient. */
class FolderNameTest {
    private val existing = setOf("Vacances")

    @Test
    fun empty_is_rejected() {
        assertEquals(R.string.error_name_empty, validateFolderName("", existing))
        assertEquals(R.string.error_name_empty, validateFolderName("   ", existing))
    }

    @Test
    fun slash_is_rejected() {
        assertEquals(R.string.error_name_slash, validateFolderName("a/b", existing))
    }

    @Test
    fun existing_is_rejected_ignoring_case() {
        assertEquals(R.string.error_name_exists, validateFolderName("vacances", existing))
        assertEquals(R.string.error_name_exists, validateFolderName("  Vacances ", existing))
    }

    @Test
    fun valid_name_is_accepted() {
        assertNull(validateFolderName("Plage 2026", existing))
    }
}
