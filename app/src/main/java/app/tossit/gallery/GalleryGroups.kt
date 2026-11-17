package app.tossit.gallery

import app.tossit.data.MediaItem
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Intitulé d'un groupe de la galerie ; le texte est fait par l'écran (langue du téléphone). */
sealed interface GroupLabel {
    data object Today : GroupLabel
    data object Yesterday : GroupLabel
    data class Day(val date: LocalDate, val withYear: Boolean) : GroupLabel
    data class Month(val month: YearMonth, val withYear: Boolean) : GroupLabel
}

data class GalleryGroup(val key: String, val label: GroupLabel, val items: List<MediaItem>)

/**
 * Range [items] (déjà triés du plus récent au plus ancien) par jour, ou par mois si [byMonth].
 * L'année n'est affichée que si elle diffère de celle de [today].
 */
fun groupMedia(
    items: List<MediaItem>,
    today: LocalDate,
    zone: ZoneId,
    byMonth: Boolean,
    dateOf: (MediaItem) -> Long = { it.dateTaken }, // Récents : date d'ajout
): List<GalleryGroup> {
    val groups = mutableListOf<GalleryGroup>()
    val seen = HashSet<String>()
    var currentKey: String? = null
    var current = mutableListOf<MediaItem>()
    var currentLabel: GroupLabel? = null
    for (item in items) {
        val date = Instant.ofEpochMilli(dateOf(item)).atZone(zone).toLocalDate()
        val withYear = date.year != today.year
        val (key, label) = if (byMonth) {
            val m = YearMonth.from(date)
            "m$m" to GroupLabel.Month(m, withYear)
        } else {
            "d$date" to when (date) {
                today -> GroupLabel.Today
                today.minusDays(1) -> GroupLabel.Yesterday
                else -> GroupLabel.Day(date, withYear)
            }
        }
        if (key != currentKey) {
            if (currentKey != null) groups += GalleryGroup(uniqueKey(currentKey, seen), currentLabel!!, current)
            currentKey = key
            currentLabel = label
            current = mutableListOf()
        }
        current += item
    }
    if (currentKey != null) groups += GalleryGroup(uniqueKey(currentKey, seen), currentLabel!!, current)
    return groups
}

/**
 * Clé de grille jamais répétée : si la liste est un instant mal triée (même jour en deux morceaux), la grille
 * planterait sur deux clés identiques (« Key was already used »).
 */
private fun uniqueKey(key: String, seen: MutableSet<String>): String {
    var k = key
    var n = 2
    while (!seen.add(k)) k = "$key#${n++}"
    return k
}
