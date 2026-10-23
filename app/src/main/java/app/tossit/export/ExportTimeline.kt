package app.tossit.export

import app.tossit.slideshow.SlideTransition
import app.tossit.slideshow.pickTransition
import kotlin.random.Random

/** Durée maximale d'une vidéo de l'atelier. */
const val MAX_VIDEO_MS = 5 * 60_000L

/** Délai ajouté au mouvement lent d'une diapo, comme à l'écran (il continue pendant la transition suivante). */
const val SLOW_MOTION_EXTRA_MS = 800L

/**
 * Transition d'arrivée de chaque diapo (la première n'en a pas), « Au hasard » déjà tiré sans répétition.
 * [sides] : côté de « Lancer » pour chaque diapo quand elle sera jetée.
 */
data class ExportPlan(val transitions: List<SlideTransition>, val sides: List<Float>)

fun planExport(count: Int, transition: SlideTransition, random: Random): ExportPlan {
    val transitions = ArrayList<SlideTransition>(count)
    for (i in 0 until count) {
        transitions += when {
            i == 0 -> SlideTransition.NONE
            transition == SlideTransition.RANDOM -> pickTransition(transitions.last().takeIf { it in SlideTransition.LIVELY }, random)
            else -> transition
        }
    }
    return ExportPlan(transitions, List(count) { if (random.nextBoolean()) 1f else -1f })
}

/** Ce qu'il faut dessiner à un instant : la diapo, la précédente pendant la transition, et les temps de chacune. */
data class Frame(val slide: Int, val previous: Int?, val linear: Float, val slideMs: Long, val previousMs: Long)

/** Chaque diapo occupe [photoMs] ; sa transition d'arrivée se joue au début de son créneau. */
class ExportTimeline(val count: Int, val photoMs: Long, private val transitions: List<SlideTransition>) {
    val totalMs = count * photoMs

    fun at(ms: Long): Frame {
        val i = (ms / photoMs).toInt().coerceIn(0, count - 1)
        val inSlide = ms - i * photoMs
        val duration = transitions[i].durationMs
        val linear = if (i == 0 || duration == 0) 1f else (inSlide.toFloat() / duration).coerceAtMost(1f)
        return Frame(i, if (linear < 1f) i - 1 else null, linear, inSlide, inSlide + photoMs)
    }
}

/** Nombre de photos au plus pour rester sous [MAX_VIDEO_MS]. */
fun maxPhotos(photoSeconds: Int) = (MAX_VIDEO_MS / (photoSeconds * 1000L)).toInt()
