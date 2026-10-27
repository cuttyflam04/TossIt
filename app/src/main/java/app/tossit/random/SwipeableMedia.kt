package app.tossit.random

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import app.tossit.ui.Motion
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

enum class SwipeAction { NEXT, PREVIOUS, MOVE, TRASH }

/**
 * Le média suit le doigt. Au relâchement, au-delà de [threshold] (fraction de la largeur ou de la hauteur),
 * il s'envole puis [onAction] est appelé ; en dessous, il revient en place.
 * [itemKey] change quand un autre média s'affiche (remise à zéro immédiate) ; [settled] change à la fin
 * de chaque action (retour élastique si le média n'a pas été remplacé, par exemple en cas d'échec).
 * En [edgeTap], toucher le tiers gauche/droit fait PREVIOUS/NEXT avec la même envolée qu'un swipe ;
 * [content] reçoit cette fonction pour la brancher sur ses propres touchers (le lecteur vidéo les capte).
 */
@Composable
fun SwipeableMedia(
    threshold: Float,
    inverted: Boolean,
    enabled: Boolean,
    itemKey: Any,
    settled: Int,
    flyAway: Boolean,
    edgeTap: Boolean, // navigation « Toucher un bord » : le glissement horizontal est ignoré
    tilt: Boolean, // true : le média penche en suivant le doigt ; false : il glisse en ligne droite
    vertical: Boolean = true, // false : seulement gauche/droite (visionneur des Favoris, sans tri)
    onAction: (SwipeAction) -> Unit,
    onDoubleTap: () -> Unit,
    onCenterTap: () -> Unit, // toucher qui n'est pas une navigation par bord (mode immersif)
    modifier: Modifier = Modifier,
    content: @Composable (tapAt: (xFraction: Float) -> Boolean) -> Unit,
) {
    val offset = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var leaving by remember { mutableStateOf(false) }
    var width by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val latestOnAction by rememberUpdatedState(onAction)
    val view = androidx.compose.ui.platform.LocalView.current
    val latestVibrate by rememberUpdatedState(app.tossit.media.LocalUiPrefs.current.vibrations)
    val fire: (SwipeAction) -> Unit = remember {
        { action ->
            if (latestVibrate) view.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
            latestOnAction(action)
        }
    }
    val latestOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val latestOnCenterTap by rememberUpdatedState(onCenterTap)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestEdgeTap by rememberUpdatedState(edgeTap)

    /** true si le toucher tombe sur un bord et lance la navigation. */
    val tapAt: (Float) -> Boolean = remember {
        { x ->
            val action = when {
                !latestEdgeTap || !latestEnabled || leaving -> null
                x < 1f / 3 -> SwipeAction.PREVIOUS
                x > 2f / 3 -> SwipeAction.NEXT
                else -> null
            }
            if (action != null) {
                leaving = true
                scope.launch {
                    val dir = if (action == SwipeAction.NEXT) -1f else 1f // suivant part à gauche, comme une page
                    offset.animateTo(Offset(dir * width * 1.5f, 0f), tween(Motion.SHORT + 50, easing = Motion.Exit))
                    fire(action)
                }
            }
            action != null
        }
    }

    val fly = remember { Animatable(0f) } // 0 = en place, 1 = envolé (haut, réduit, transparent)

    LaunchedEffect(itemKey) {
        leaving = false
        offset.snapTo(Offset.Zero)
        fly.snapTo(0f)
    }
    LaunchedEffect(flyAway) {
        fly.animateTo(if (flyAway) 1f else 0f, tween(Motion.MEDIUM, easing = if (flyAway) Motion.Exit else Motion.Enter))
    }
    LaunchedEffect(settled) {
        leaving = false
        offset.animateTo(Offset.Zero, spring())
    }

    Box(
        modifier
            .pointerInput(enabled, threshold, inverted, edgeTap, vertical) {
                if (!enabled) return@pointerInput
                detectDragGestures(
                    onDragEnd = {
                        if (leaving) return@detectDragGestures
                        val v = offset.value
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val horizontal = abs(v.x) > abs(v.y)
                        val action = when {
                            horizontal && abs(v.x) > threshold * w -> if (v.x < 0) SwipeAction.NEXT else SwipeAction.PREVIOUS
                            vertical && !horizontal && abs(v.y) > threshold * h -> if ((v.y < 0) != inverted) SwipeAction.MOVE else SwipeAction.TRASH
                            else -> null
                        }
                        scope.launch {
                            if (action == null) {
                                offset.animateTo(Offset.Zero, spring())
                                return@launch
                            }
                            leaving = true
                            val target = when (action) {
                                SwipeAction.NEXT, SwipeAction.PREVIOUS -> Offset(sign(v.x) * w * 1.5f, v.y)
                                SwipeAction.TRASH -> Offset(v.x, sign(v.y) * h * 1.5f)
                                SwipeAction.MOVE -> Offset(0f, sign(v.y) * h * 0.15f)
                            }
                            offset.animateTo(target, tween(Motion.SHORT + 50, easing = Motion.Exit))
                            fire(action)
                        }
                    },
                    onDragCancel = { if (!leaving) scope.launch { offset.animateTo(Offset.Zero, spring()) } },
                ) { change, drag ->
                    if (leaving) return@detectDragGestures
                    change.consume()
                    val move = Offset(if (edgeTap) 0f else drag.x, if (vertical) drag.y else 0f)
                    scope.launch { offset.snapTo(offset.value + move) }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { latestOnDoubleTap() },
                    onTap = { if (!tapAt(it.x / size.width)) latestOnCenterTap() },
                )
            }
            .onSizeChanged { width = it.width }
            // Lu dans graphicsLayer : le déplacement ne recompose pas, il redessine seulement.
            .graphicsLayer {
                translationX = offset.value.x
                translationY = offset.value.y - fly.value * size.height * 0.6f
                rotationZ = if (tilt) (offset.value.x / size.width * 16f).coerceIn(-8f, 8f) else 0f
                scaleX = 1f - 0.7f * fly.value
                scaleY = scaleX
                alpha = 1f - fly.value
            },
    ) { content(tapAt) }
}
