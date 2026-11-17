package app.tossit.gallery

/** Jours avant l'effacement automatique d'un élément de la corbeille (arrondi au-dessus, jamais négatif). */
fun daysLeft(expiresAt: Long, now: Long): Int {
    val ms = expiresAt - now
    if (ms <= 0) return 0
    return ((ms + 86_400_000L - 1) / 86_400_000L).toInt()
}

private val TRASHED_PREFIX = Regex("^\\.trashed-\\d+-")

/** Android renomme un fichier mis à la corbeille en `.trashed-<date>-<nom>` : on montre le nom d'origine. */
fun trashDisplayName(name: String): String = name.replaceFirst(TRASHED_PREFIX, "")
