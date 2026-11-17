package app.tossit.gallery

import app.tossit.data.MediaItem
import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** Minuscules sans accents : « Été » et « ete » se valent. */
private fun fold(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)

/**
 * Recherche de la galerie : chaque mot tapé doit se trouver dans le nom du fichier, le chemin du dossier ou la date
 * (année, nom du mois en français ou en anglais, numéro du jour). Insensible à la casse et aux accents.
 * Une requête vide ne renvoie rien. L'ordre de [items] est conservé.
 */
fun searchMedia(items: List<MediaItem>, query: String, zone: ZoneId): List<MediaItem> {
    val words = fold(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    return items.filter { item ->
        val date = Instant.ofEpochMilli(item.dateTaken).atZone(zone).toLocalDate()
        val text = fold(item.name + " " + item.relativePath)
        val months = listOf(Locale.FRENCH, Locale.ENGLISH).map { fold(date.month.getDisplayName(TextStyle.FULL, it)) }
        words.all { w ->
            w in text ||
                w == date.year.toString() ||
                w == date.dayOfMonth.toString() ||
                months.any { it.startsWith(w) && w.length >= 3 }
        }
    }
}
