package app.tossit.media

import kotlin.math.hypot

/** Ce que la couche Compose doit faire après un événement. */
sealed interface GestureEffect {
    /** Toucher simple confirmé (pas suivi d'un second), x en fraction de la largeur. */
    data class Tap(val x: Float) : GestureEffect

    /** Saut de [ms] dans le sens [dir] (−1 / +1) ; [totalSeconds] = cumul affiché (« +15 s »). */
    data class Seek(val dir: Int, val ms: Long, val totalSeconds: Int) : GestureEffect
    data object TogglePlay : GestureEffect
    data object FastStart : GestureEffect

    /** Remplissage du cercle du verrou, de 0 à 1. */
    data class LockProgress(val fraction: Float) : GestureEffect
    data object Locked : GestureEffect
    data object FastEnd : GestureEffect
}

/**
 * Gestes d'une vidéo, sans Compose (testés sur la JVM). Temps en ms, positions en px.
 * - Appui long (doigt resté dans [tolerancePx] pendant [longPressMs]) : vitesse rapide ; glisser dans n'importe quel
 *   sens remplit le cercle du verrou sur [lockDistancePx]. Avant le délai, on ne prend rien : si le doigt part plus
 *   loin, c'est un glissement de tri et on s'efface.
 * - Double toucher : côtés = ±[seekSeconds] au second appui, centre = pause/lecture. Tenu sur un côté : ±1 s
 *   toutes les [stepMs] après [holdMs]. Pendant [seekWindowMs] après un saut, un toucher du même côté saute encore.
 * La couche Compose appelle [timeout] quand l'heure atteint [deadline], et prend les événements tant que [claimed].
 */
class VideoGestures(
    var width: Float,
    var seekSeconds: Int,
    private val longPressMs: Long,
    private val doubleTapMs: Long,
    private val tolerancePx: Float,
    private val lockDistancePx: Float,
    private val holdMs: Long = 350,
    private val stepMs: Long = 200,
    private val seekWindowMs: Long = 800,
) {
    private sealed interface State
    private data object Idle : State
    private data class FirstDown(val t: Long, val x: Float, val y: Float) : State
    private data class WaitSecond(val tUp: Long, val x: Float) : State
    private data class SeekDown(val dir: Int, val nextStep: Long) : State
    private data class SeekWindow(val dir: Int, val tUp: Long) : State
    private data class Fast(val x: Float, val y: Float, val locked: Boolean, val progress: Float) : State
    private data object Ignore : State // geste laissé aux autres (tri) ou déjà traité : jusqu'au lever

    private var state: State = Idle
    private var lastX = 0f
    private var lastY = 0f
    private var total = 0 // cumul des sauts en cours, en secondes

    /** Le geste est à nous : la couche Compose consomme ses événements (le parent ne trie pas). */
    val claimed: Boolean get() = state is SeekDown || state is Fast || (state === Ignore && ignoreClaims)

    /** Le doigt est parti avant l'appui long : glissement de tri, laissé au parent. */
    val swiping: Boolean get() = state === Ignore && !ignoreClaims
    private var ignoreClaims = false

    val deadline: Long?
        get() = when (val s = state) {
            is FirstDown -> s.t + longPressMs
            is WaitSecond -> s.tUp + doubleTapMs
            is SeekDown -> s.nextStep
            is SeekWindow -> s.tUp + seekWindowMs
            else -> null
        }

    private fun side(x: Float): Int = when {
        x < width / 3 -> -1
        x > width * 2 / 3 -> 1
        else -> 0
    }

    private fun seek(dir: Int, t: Long, reset: Boolean): List<GestureEffect> {
        total = if (reset) seekSeconds else total + seekSeconds
        state = SeekDown(dir, t + holdMs)
        return listOf(GestureEffect.Seek(dir, seekSeconds * 1000L, total))
    }

    fun down(t: Long, x: Float, y: Float): List<GestureEffect> {
        lastX = x
        lastY = y
        val s = state
        return when {
            s is WaitSecond && t - s.tUp <= doubleTapMs -> {
                val dir = side(x)
                if (dir != 0) {
                    seek(dir, t, reset = true)
                } else {
                    state = Ignore
                    ignoreClaims = true
                    listOf(GestureEffect.TogglePlay)
                }
            }
            s is SeekWindow && t - s.tUp <= seekWindowMs && side(x) == s.dir -> seek(s.dir, t, reset = false)
            else -> {
                state = FirstDown(t, x, y)
                emptyList()
            }
        }
    }

    fun move(t: Long, x: Float, y: Float): List<GestureEffect> {
        lastX = x
        lastY = y
        return when (val s = state) {
            is FirstDown -> {
                if (hypot(x - s.x, y - s.y) > tolerancePx) {
                    state = Ignore
                    ignoreClaims = false
                }
                emptyList()
            }
            is Fast -> {
                if (s.locked) return emptyList()
                val p = (hypot(x - s.x, y - s.y) / lockDistancePx).coerceIn(0f, 1f)
                if (p == s.progress) return emptyList()
                state = s.copy(locked = p >= 1f, progress = p)
                if (p >= 1f) listOf(GestureEffect.LockProgress(1f), GestureEffect.Locked) else listOf(GestureEffect.LockProgress(p))
            }
            else -> emptyList()
        }
    }

    fun up(t: Long): List<GestureEffect> {
        val s = state
        return when (s) {
            is FirstDown -> {
                state = WaitSecond(t, s.x)
                emptyList()
            }
            is SeekDown -> {
                state = SeekWindow(s.dir, t)
                emptyList()
            }
            is Fast -> {
                state = Idle
                listOf(GestureEffect.FastEnd)
            }
            else -> {
                state = Idle
                emptyList()
            }
        }
    }

    fun timeout(t: Long): List<GestureEffect> = when (val s = state) {
        is FirstDown -> {
            state = Fast(lastX, lastY, locked = false, progress = 0f)
            listOf(GestureEffect.FastStart)
        }
        is WaitSecond -> {
            state = Idle
            listOf(GestureEffect.Tap(s.x / width))
        }
        is SeekDown -> {
            total += 1
            state = s.copy(nextStep = s.nextStep + stepMs)
            listOf(GestureEffect.Seek(s.dir, 1000L, total))
        }
        is SeekWindow -> {
            state = Idle
            emptyList()
        }
        else -> emptyList()
    }
}
