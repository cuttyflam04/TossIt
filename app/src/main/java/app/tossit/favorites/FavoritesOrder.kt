package app.tossit.favorites

/**
 * Ordre « au hasard » stable : les éléments déjà là gardent leur rang, les nouveaux vont à la fin,
 * les disparus sont retirés (sinon chaque changement du téléphone remélangeait la liste sous le doigt).
 */
fun <T, K> keepOrder(previous: List<T>, fresh: List<T>, key: (T) -> K): List<T> {
    val byKey = fresh.associateBy(key)
    val kept = previous.mapNotNull { byKey[key(it)] }
    val known = kept.map(key).toSet()
    return kept + fresh.filterNot { key(it) in known }
}
