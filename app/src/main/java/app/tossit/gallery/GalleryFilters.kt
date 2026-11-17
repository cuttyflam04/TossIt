package app.tossit.gallery

import app.tossit.data.MediaItem

/** Un album = un dossier du téléphone. [hidden] : masqué de la vue Photos (toujours listé dans Albums). */
data class Album(val path: String, val name: String, val count: Int, val cover: MediaItem, val hidden: Boolean)

/** Vue Photos : tout, sauf les dossiers masqués (ordre de la galerie conservé). */
fun visiblePhotos(all: List<MediaItem>, hidden: Set<String>): List<MediaItem> =
    if (hidden.isEmpty()) all else all.filter { it.relativePath !in hidden }

/**
 * Remet [item] à sa place dans une liste triée du plus récent au plus ancien (par date de prise), au lieu d'un rang
 * mémorisé qui a pu changer entre-temps (nouvelle capture…). S'il y est déjà, la liste est rendue telle quelle.
 */
fun insertByDate(list: List<MediaItem>, item: MediaItem): List<MediaItem> {
    if (list.any { it.id == item.id }) return list
    var lo = 0
    var hi = list.size
    while (lo < hi) { // premier rang dont la date est plus ancienne que celle de l'item
        val mid = (lo + hi) / 2
        if (list[mid].dateTaken >= item.dateTaken) lo = mid + 1 else hi = mid
    }
    return list.toMutableList().apply { add(lo, item) }
}

/** Récents : ce qui est arrivé en dernier sur le téléphone, tous dossiers confondus. */
fun recents(all: List<MediaItem>): List<MediaItem> = all.sortedByDescending { it.dateAdded }

/** Médias d'un dossier, dans l'ordre de la galerie. */
fun albumItems(all: List<MediaItem>, path: String): List<MediaItem> = all.filter { it.relativePath == path }

/**
 * Albums : épinglés d'abord (dans l'ordre d'épinglage), puis par nom. [all] est dans l'ordre de la galerie
 * (du plus récent au plus ancien) : le premier média d'un dossier en est la couverture.
 */
fun albums(all: List<MediaItem>, pinned: List<String>, hidden: Set<String>): List<Album> {
    val byPath = all.groupBy { it.relativePath }
    val list = byPath.map { (path, items) ->
        Album(path, path.trimEnd('/').substringAfterLast('/'), items.size, items.first(), path in hidden)
    }
    val pinnedRank = pinned.withIndex().associate { (i, p) -> p to i }
    return list.sortedWith(compareBy<Album>({ pinnedRank[it.path] ?: Int.MAX_VALUE }, { it.name.lowercase() }))
}
