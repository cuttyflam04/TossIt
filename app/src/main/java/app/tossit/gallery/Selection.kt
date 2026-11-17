package app.tossit.gallery

import app.tossit.data.MediaItem

/**
 * Sélection en glissant : la plage entre [anchor] et [current] (indices dans [ordered], dans un sens ou l'autre) est
 * cochée (ou décochée si [adding] est faux) par-dessus la sélection de départ [base]. Les médias que le doigt
 * quitte en revenant en arrière retrouvent leur état de départ.
 */
fun dragSelect(base: Set<Long>, ordered: List<Long>, anchor: Int, current: Int, adding: Boolean): Set<Long> {
    if (ordered.isEmpty()) return base
    val a = anchor.coerceIn(0, ordered.lastIndex)
    val c = current.coerceIn(0, ordered.lastIndex)
    val range = ordered.subList(minOf(a, c), maxOf(a, c) + 1)
    return if (adding) base + range else base - range.toSet()
}

/** Toucher l'intitulé d'un groupe : tout cocher, ou tout décocher si tout l'était déjà. */
fun toggleGroup(selected: Set<Long>, group: List<Long>): Set<Long> =
    if (selected.containsAll(group)) selected - group.toSet() else selected + group

/** Favori sur une sélection : ajouter, sauf si tous l'étaient déjà (on retire alors). */
fun favoriteTarget(items: List<MediaItem>): Boolean = !items.all { it.isFavorite }
