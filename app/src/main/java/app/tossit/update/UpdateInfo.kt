package app.tossit.update

import org.json.JSONObject
import java.io.InputStream
import java.security.MessageDigest

/** Dernière version publiée, lue dans tossit-version.json à la racine du site. */
data class UpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    private val notesFr: String,
    private val notesEn: String,
) {
    fun isNewerThan(installed: Long) = versionCode > installed

    /** Nouveautés dans la langue du téléphone (anglais hors français). */
    fun notes(language: String) = if (language == "fr") notesFr.ifBlank { notesEn } else notesEn.ifBlank { notesFr }
}

/** null si le fichier est illisible, incomplet, ou propose un téléchargement non chiffré. */
fun parseUpdateInfo(json: String): UpdateInfo? = try {
    val o = JSONObject(json)
    val notes = o.optJSONObject("notes")
    UpdateInfo(
        versionCode = o.getLong("versionCode"),
        versionName = o.getString("versionName"),
        apkUrl = o.getString("apk").takeIf { it.startsWith("https://") } ?: return null,
        sha256 = o.getString("sha256").lowercase(),
        notesFr = notes?.optString("fr").orEmpty(),
        notesEn = notes?.optString("en").orEmpty(),
    )
} catch (e: Exception) {
    null
}

/** Empreinte SHA-256 (hexadécimal, minuscules) d'un flux, lu en entier. */
fun sha256Hex(input: InputStream): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1024)
    input.use { while (true) { val n = it.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) } }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
