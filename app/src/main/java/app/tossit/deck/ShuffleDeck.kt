package app.tossit.deck

import kotlin.random.Random

/** Paquet mélangé une seule fois : on avance dedans sans jamais revoir un média. */
class ShuffleDeck(order: List<Long>, position: Int = 0) {
    private val ids = order.toMutableList()
    val order: List<Long> get() = ids
    var position = position.coerceIn(0, ids.size)
        private set

    val isExhausted get() = position >= ids.size

    fun current(): Long? = ids.getOrNull(position)

    fun next() {
        if (position < ids.size) position++
    }

    fun previous() {
        if (position > 0) position--
    }

    /** Retourne l'index qu'avait l'id, -1 si absent. Le média suivant prend la place du retiré. */
    fun remove(id: Long): Int {
        val index = ids.indexOf(id)
        if (index < 0) return -1
        ids.removeAt(index)
        if (index < position) position--
        return index
    }

    /** Remet l'id à son ancien index ; s'il était le média courant, il le redevient. */
    fun reinsert(id: Long, index: Int) {
        val i = index.coerceIn(0, ids.size)
        ids.add(i, id)
        if (i < position) position++
    }

    /** Place un média pas encore vu à la position courante ; sans effet s'il est déjà vu ou absent. */
    fun bringToFront(id: Long) {
        val index = ids.indexOf(id)
        if (index < position) return
        ids.add(position, ids.removeAt(index))
    }

    /** Insère au hasard dans la partie pas encore vue. */
    fun insertNew(ids: Collection<Long>, random: Random) {
        for (id in ids) {
            val from = minOf(position + 1, this.ids.size)
            this.ids.add(random.nextInt(from, this.ids.size + 1), id)
        }
    }

    companion object {
        fun shuffled(ids: Collection<Long>, random: Random) = ShuffleDeck(ids.shuffled(random))
    }
}
