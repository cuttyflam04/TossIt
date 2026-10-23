package app.tossit.slideshow

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.GenericShape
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
 * Une diapo et sa transition, partagée par le diaporama et les aperçus (écran vitrine, atelier).
 * Pendant le passage, la diapo sortante et l'entrante sont toutes deux composées ; une même progression (0 → 1)
 * pilote leurs deux couches, réglées par la recette commune [layerFor] (celle de l'export vidéo).
 * [step] : sens de navigation (+1 suivant, -1 précédent). [slideMs] : durée d'affichage d'une photo (mouvement lent).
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
    val linear = remember { Animatable(1f) }

    LaunchedEffect(tick) {
        if (tick == shown.tick) return@LaunchedEffect
        val chosen = when {
            still -> SlideTransition.NONE
            transition == SlideTransition.RANDOM -> pickTransition(shown.transition.takeIf { it in SlideTransition.LIVELY }, Random)
            else -> transition
        }
        leaving = shown
        shown = Slide(tick, item, chosen, side = if (Random.nextBoolean()) 1f else -1f)
        linear.snapTo(0f)
        linear.animateTo(1f, tween(chosen.durationMs, easing = LinearEasing))
        leaving = null
    }

    val incoming = shown.transition
    val dir = if (step >= 0) 1f else -1f
    fun progress() = incoming.ease(linear.value)
    Box(
        modifier
            .clipToBounds()
            .drawWithContent {
                drawContent()
                if (leaving != null) {
                    val flash = flashAlpha(incoming, progress())
                    if (flash > 0f) drawRect(Color.White, alpha = flash)
                }
            },
    ) {
        // Liste à clés : la diapo passe de « affichée » à « sortante » sans être recréée (une vidéo continue).
        listOfNotNull(leaving, shown).forEach { slide ->
            key(slide.tick) {
                val out = slide !== shown
                fun layer() = layerFor(incoming, progress(), outgoing = out, dir = dir, side = slide.side, tick = slide.tick)
                Box(
                    Modifier
                        .fillMaxSize()
                        .zIndex(if (out == incoming.outgoingOnTop) 1f else 0f)
                        .graphicsLayer { if (leaving != null) apply(layer()) }
                        .drawWithContent { // ombre de la page qui tourne, et de celle qu'elle recouvre
                            drawContent()
                            if (leaving != null) {
                                val shade = layer().shade
                                if (shade > 0f) drawRect(Color.Black, alpha = shade)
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

/** Applique une couche de la recette à la couche graphique Compose. */
private fun GraphicsLayerScope.apply(l: Layer) {
    cameraDistance = 12f * density
    alpha = l.alpha
    translationX = l.translationX * size.width
    translationY = l.translationY * size.height
    scaleX = l.scale
    scaleY = l.scale
    rotationX = l.rotationX
    rotationY = l.rotationY
    rotationZ = l.rotationZ
    transformOrigin = TransformOrigin(l.originX, l.originY)
    shadowElevation = l.elevation * density
    if (l.blur > 0.0005f) renderEffect = BlurEffect(l.blur * size.width, l.blur * size.width)
    val iris = l.iris
    if (iris != null) { // cercle qui s'ouvre depuis le centre
        val r = hypot(size.width, size.height) / 2f * iris
        clip = true
        shape = GenericShape { s, _ -> addOval(Rect(Offset(s.width / 2f, s.height / 2f), r)) }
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
