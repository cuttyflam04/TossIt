package app.tossit.gallery

import app.tossit.data.MediaItem
import java.text.Normalizer
import java.time.Instant
import java.time.Month
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

private val MARKS = Regex("\\p{M}+")
private val SPACES = Regex("\\s+")

/** Minuscules sans accents : « Été » et « ete » se valent. */
private fun fold(s: String): String = MARKS.replace(Normalizer.normalize(s, Normalizer.Form.NFD), "").lowercase(Locale.ROOT)

/** Noms des mois en français et en anglais, déjà simplifiés (calculés une fois). */
private val MONTH_NAMES: Map<Month, List<String>> = Month.entries.associateWith { m ->
    listOf(Locale.FRENCH, Locale.ENGLISH).map { fold(m.getDisplayName(TextStyle.FULL, it)) }
}

/** Ce qu'on cherche pour un média, préparé une fois par liste (et non à chaque lettre tapée). */
class SearchEntry(val item: MediaItem, val text: String, val year: String, val day: String, val month: Month)

/** Prépare la recherche : nom du fichier et nom du dossier simplifiés, et la date découpée. */
fun searchIndex(items: List<MediaItem>, zone: ZoneId): List<SearchEntry> = items.map { item ->
    val date = Instant.ofEpochMilli(item.dateTaken).atZone(zone).toLocalDate()
    val folder = item.relativePath.trimEnd('/').substringAfterLast('/')
    SearchEntry(item, fold(item.name + " " + folder), date.year.toString(), date.dayOfMonth.toString(), date.month)
}

/**
 * Chaque mot tapé doit se trouver dans le nom du fichier, le nom du dossier ou la date (année, nom du mois en
 * français ou en anglais — au moins 3 lettres —, numéro du jour). Insensible à la casse et aux accents.
 * Une requête vide ne renvoie rien. L'ordre de l'index est conservé.
 */
fun search(index: List<SearchEntry>, query: String): List<MediaItem> {
    val words = fold(query).split(SPACES).filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    return index.filter { e ->
        words.all { w ->
            w in e.text || w == e.year || w == e.day ||
                (w.length >= 3 && MONTH_NAMES.getValue(e.month).any { it.startsWith(w) })
        }
    }.map { it.item }
}

/** Raccourci (tests) : indexe puis cherche. */
fun searchMedia(items: List<MediaItem>, query: String, zone: ZoneId): List<MediaItem> = search(searchIndex(items, zone), query)
