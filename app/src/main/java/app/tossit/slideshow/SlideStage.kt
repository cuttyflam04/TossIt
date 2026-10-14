package app.tossit.slideshow

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import app.tossit.data.MediaItem
import app.tossit.media.MediaView
import kotlin.math.hypot
import kotlin.random.Random

/**
 * Une diapo affichée : [transition] est celle par laquelle elle est arrivée (déjà tirée si « Au hasard »).
 * [side] : côté (±1) vers lequel elle sera jetée si la suivante arrive par « Lancer », tiré au hasard.
 */
private data class Slide(val tick: Int, val item: MediaItem, val transition: SlideTransition, val side: Float = 1f)

/**
 * Une diapo et sa transition, partagée par le diaporama et l'aperçu de l'écran vitrine.
 * Pendant le passage, la diapo sortante et l'entrante sont toutes deux composées ; une même progression (0 → 1)
 * pilote leurs deux couches graphiques. [step] : sens de navigation (+1 suivant, -1 précédent).
 * [slideMs] : durée d'affichage d'une photo, pour le mouvement lent.
 */
@Composable
fun SlideStage(
    item: MediaItem,
    tick: Int,
    transition: SlideTransition,
    slowMotion: Boolean,
    slideMs: Long,
    soundOn: Boolean,
    paused: Boolean,
    modifier: Modifier = Modifier,
    step: Int = 1,
    onEnded: (slideTick: Int) -> Unit = {},
) {
    // Animations coupées dans Android (accessibilité) : coupes nettes, pas de mouvement lent.
    val context = LocalContext.current
    val still = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    var shown by remember { mutableStateOf(Slide(tick, item, SlideTransition.NONE)) }
    var leaving by remember { mutableStateOf<Slide?>(null) }
    val progress = remember { Animatable(1f) }

    LaunchedEffect(tick) {
        if (tick == shown.tick) return@LaunchedEffect
        val chosen = when {
            still -> SlideTransition.NONE
            transition == SlideTransition.RANDOM -> pickTransition(shown.transition.takeIf { it in SlideTransition.LIVELY }, Random)
            else -> transition
        }
        leaving = shown
        shown = Slide(tick, item, chosen, side = if (Random.nextBoolean()) 1f else -1f)
        progress.snapTo(0f)
        progress.animateTo(1f, tween(chosen.durationMs, easing = if (chosen == SlideTransition.TABLE) Bounce else FastOutSlowInEasing))
        leaving = null
    }

    val incoming = shown.transition
    val dir = if (step >= 0) 1f else -1f
    Box(
        modifier
            .clipToBounds()
            .drawWithContent {
                drawContent()
                if (leaving != null && incoming == SlideTransition.FLASH) {
                    val p = progress.value
                    drawRect(Color.White, alpha = if (p < 0.35f) p / 0.35f else 1f - (p - 0.35f) / 0.65f)
                }
            },
    ) {
        // Liste à clés : la diapo passe de « affichée » à « sortante » sans être recréée (une vidéo continue).
        listOfNotNull(leaving, shown).forEach { slide ->
            key(slide.tick) {
                val out = slide !== shown
                Box(
                    Modifier
                        .fillMaxSize()
                        .zIndex(if (out == incoming.outgoingOnTop) 1f else 0f)
                        .graphicsLayer {
                            if (leaving != null) {
                                if (out) outgoing(incoming, progress.value, dir, slide.side) else incoming(incoming, progress.value, dir, slide.tick)
                            }
                        }
                        .drawWithContent { // ombre de la page qui tourne, et de celle qu'elle recouvre
                            drawContent()
                            if (leaving != null && incoming == SlideTransition.PAGE) {
                                val p = progress.value
                                drawRect(Color.Black, alpha = if (out) (0.6f * p * 2f).coerceAtMost(0.6f) else 0.4f * (1f - p))
                            }
                        },
                ) {
                    SlowMotion(enabled = slowMotion && !still && !slide.item.isVideo, tick = slide.tick, durationMs = slideMs, paused = paused) {
                        MediaView(
                            item = slide.item,
                            soundOn = soundOn && !out,
                            modifier = Modifier.fillMaxSize(),
                            loop = false,
                            paused = paused,
                            onEnded = { onEnded(slide.tick) },
                        )
                    }
                }
            }
        }
    }
}

/** Ken Burns : zoom lent et léger glissement pendant l'affichage de la photo. */
@Composable
private fun SlowMotion(enabled: Boolean, tick: Int, durationMs: Long, paused: Boolean, content: @Composable () -> Unit) {
    if (!enabled) return content()
    val k = remember(tick) { kenBurns(tick) }
    val t = remember(tick) { Animatable(0f) }
    LaunchedEffect(tick, paused) {
        if (!paused) t.animateTo(1f, tween(((1f - t.value) * durationMs).toInt().coerceAtLeast(1), easing = LinearEasing))
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            val s = lerp(k.fromScale, k.toScale, t.value)
            scaleX = s
            scaleY = s
            translationX = k.panX * size.width * t.value
            translationY = k.panY * size.height * t.value
        },
    ) { content() }
}

/** Les transitions où la diapo sortante passe au-dessus (elle s'en va et dévoile la suivante). */
private val SlideTransition.outgoingOnTop get() = this == SlideTransition.TOSS || this == SlideTransition.DIVE || this == SlideTransition.PAGE

/** Sortie : [p] va de 0 à 1 ; [dir] = sens de navigation ; [side] = côté tiré au hasard pour « Lancer ». */
private fun GraphicsLayerScope.outgoing(t: SlideTransition, p: Float, dir: Float, side: Float) {
    cameraDistance = 12f * density
    when (t) {
        SlideTransition.NONE -> alpha = 0f
        SlideTransition.FADE -> alpha = (1f - 2f * p).coerceAtLeast(0f)
        SlideTransition.CROSSFADE, SlideTransition.IRIS -> Unit // l'entrante la recouvre
        SlideTransition.FLASH -> alpha = if (p < 0.35f) 1f else 0f
        SlideTransition.TOSS -> { // jetée d'une pichenette, inclinée, d'un côté ou de l'autre
            translationX = side * size.width * 1.3f * p * p
            translationY = -size.height * 0.12f * p
            rotationZ = side * 28f * p
        }
        SlideTransition.PAGE -> { // tourne autour de la reliure (à gauche en avançant), et disparaît une fois sur la tranche
            transformOrigin = TransformOrigin(if (dir > 0) 0f else 1f, 0.5f)
            rotationY = -dir * 180f * p
            alpha = if (p < 0.5f) 1f else 0f
        }
        SlideTransition.TABLE -> { // s'efface sous le nouveau tirage
            scaleX = 1f - 0.05f * p
            scaleY = 1f - 0.05f * p
        }
        SlideTransition.CUBE -> {
            transformOrigin = TransformOrigin(if (dir > 0) 1f else 0f, 0.5f)
            translationX = -dir * size.width * p
            rotationY = dir * 90f * p
        }
        SlideTransition.FLIP -> {
            rotationY = dir * 180f * p
            alpha = if (p < 0.5f) 1f else 0f
        }
        SlideTransition.DIVE -> {
            scaleX = 1f + 1.2f * p
            scaleY = 1f + 1.2f * p
            alpha = 1f - p
            if (p > 0.01f) renderEffect = BlurEffect(40f * p, 40f * p)
        }
        SlideTransition.RANDOM -> Unit
    }
}

/** Entrée : [p] va de 0 à 1 ; [tick] fixe l'inclinaison d'un tirage « Sur la table ». */
private fun GraphicsLayerScope.incoming(t: SlideTransition, p: Float, dir: Float, tick: Int) {
    cameraDistance = 12f * density
    when (t) {
        SlideTransition.NONE, SlideTransition.RANDOM -> Unit
        SlideTransition.FADE -> alpha = (2f * p - 1f).coerceAtLeast(0f)
        SlideTransition.CROSSFADE -> alpha = p
        SlideTransition.FLASH -> alpha = if (p < 0.35f) 0f else 1f
        SlideTransition.PAGE -> Unit // la page suivante attend dessous, dans l'ombre
        SlideTransition.TOSS -> { // attendait dessous
            scaleX = 0.94f + 0.06f * p
            scaleY = 0.94f + 0.06f * p
        }
        SlideTransition.TABLE -> { // tombe d'en haut, légèrement de biais, et se pose
            val tilt = ((tick * 7919) % 15 - 7).toFloat()
            translationY = -size.height * (1f - p)
            rotationZ = tilt * (1f - p.coerceIn(0f, 1f))
            shadowElevation = 24f * density * (1f - p).coerceAtLeast(0f)
        }
        SlideTransition.CUBE -> {
            transformOrigin = TransformOrigin(if (dir > 0) 0f else 1f, 0.5f)
            translationX = dir * size.width * (1f - p)
            rotationY = -dir * 90f * (1f - p)
        }
        SlideTransition.FLIP -> {
            rotationY = -dir * 180f * (1f - p)
            alpha = if (p < 0.5f) 0f else 1f
        }
        SlideTransition.DIVE -> {
            scaleX = 1.3f - 0.3f * p
            scaleY = 1.3f - 0.3f * p
            alpha = p
            if (p < 0.99f) renderEffect = BlurEffect(40f * (1f - p), 40f * (1f - p))
        }
        SlideTransition.IRIS -> { // cercle qui s'ouvre depuis le centre
            val r = hypot(size.width, size.height) / 2f * p
            clip = true
            shape = GenericShape { s, _ -> addOval(Rect(Offset(s.width / 2f, s.height / 2f), r)) }
        }
    }
}

/** Atterrissage avec un petit rebond (dépasse un peu puis revient). */
private val Bounce = androidx.compose.animation.core.Easing { x ->
    val c = 1.70158f * 1.2f
    1f + (c + 1f) * (x - 1f) * (x - 1f) * (x - 1f) + c * (x - 1f) * (x - 1f)
}
