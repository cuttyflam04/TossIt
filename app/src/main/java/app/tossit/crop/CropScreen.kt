package app.tossit.crop

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.tossit.R
import app.tossit.data.ImageGeometry
import app.tossit.data.MediaItem
import app.tossit.data.MediaRepository
import app.tossit.media.mediaRequest
import app.tossit.ui.HideChrome
import app.tossit.ui.TossItIcons
import coil3.compose.AsyncImage
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Barre du bas : gris foncé, comme l'éditeur de captures Samsung. */
private val BAR = Color(0xFF2A2A2A)

/**
 * Éditeur de rognage façon Samsung, en plein écran noir. [onSave] reçoit le cadre en fractions de l'image affichée
 * et renvoie true si la photo a été remplacée (l'écran se ferme alors) ; sinon l'appelant a affiché pourquoi.
 */
@Composable
fun CropScreen(item: MediaItem, onClose: () -> Unit, onSave: suspend (fractions: FloatArray) -> Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val latestOnClose by rememberUpdatedState(onClose)
    val geometry by produceState<ImageGeometry?>(null, item.id) {
        value = MediaRepository(context).geometry(item)
        if (value == null) {
            Toast.makeText(context, R.string.crop_failed, Toast.LENGTH_SHORT).show()
            latestOnClose()
        }
    }
    HideChrome(true)
    BackHandler(onBack = onClose)
    Box(modifier.fillMaxSize().background(Color.Black)) {
        val g = geometry
        if (g == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
        } else {
            CropEditor(item, g, onClose, onSave)
        }
    }
}

@Composable
private fun CropEditor(item: MediaItem, g: ImageGeometry, onClose: () -> Unit, onSave: suspend (FloatArray) -> Boolean) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val turned = g.rotation % 180 == 90
    val imageW = (if (turned) g.rawHeight else g.rawWidth).toFloat()
    val imageH = (if (turned) g.rawWidth else g.rawHeight).toFloat()
    val scope = rememberCoroutineScope()
    val gestureInset = WindowInsets.systemGestures.only(WindowInsetsSides.Bottom)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val bottomInset = with(density) { gestureInset.getBottom(this) }
        val area = with(density) {
            app.tossit.crop.Box(24.dp.toPx(), 40.dp.toPx(), constraints.maxWidth - 24.dp.toPx(), constraints.maxHeight - bottomInset - 104.dp.toPx())
        }
        val initial = remember(area, imageW, imageH) { initialView(imageW, imageH, area) }
        var view by remember(initial) { mutableStateOf(initial) }
        var touching by remember { mutableStateOf(false) }
        var saving by remember { mutableStateOf(false) }
        val motion = remember { Animatable(0f) }
        var animation by remember { mutableStateOf<Job?>(null) }

        // Pendant l'enregistrement, Retour ne fait rien (déclaré après celui de CropScreen : il passe devant).
        BackHandler(enabled = saving) {}

        fun animateTo(target: CropView) {
            animation?.cancel()
            val from = view
            animation = scope.launch {
                motion.snapTo(0f)
                motion.animateTo(1f, tween(300)) { view = lerp(from, target, value) }
            }
        }

        // Image : posée à l'échelle initiale, puis déplacée et zoomée par la couche graphique (pas de remise en page).
        val base = with(density) { androidx.compose.ui.unit.DpSize((imageW * initial.scale).toDp(), (imageH * initial.scale).toDp()) }
        val sharpPx = 2 * maxOf(context.resources.displayMetrics.widthPixels, context.resources.displayMetrics.heightPixels)
        AsyncImage(
            model = mediaRequest(context, item, sharpPx),
            contentDescription = item.name,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .size(base)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = view.scale / initial.scale
                    scaleY = scaleX
                    translationX = view.offsetX
                    translationY = view.offsetY
                },
        )

        // Voile, cadre, coins, grille ; et tous les gestes.
        androidx.compose.foundation.Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(initial) {
                    val reach = 24.dp.toPx()
                    val minSize = 48.dp.toPx()
                    val maxScale = initial.scale * 8
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        if (saving) return@awaitEachGesture
                        animation?.cancel()
                        var handle = hitHandle(view, down.position.x, down.position.y, reach)
                        var resized = false
                        touching = handle != null
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                val c = event.calculateCentroid()
                                val pan = event.calculatePan()
                                view = panImage(zoomImage(view, event.calculateZoom(), c.x, c.y, imageW, imageH, maxScale), pan.x, pan.y, imageW, imageH)
                                handle = null // après un pincement, le doigt restant ne tire plus un bord
                            } else {
                                val d = pressed.first().positionChange()
                                when (val h = handle) {
                                    null -> Unit
                                    Handle.INSIDE -> view = panImage(view, d.x, d.y, imageW, imageH)
                                    else -> {
                                        view = dragHandle(view, h, d.x, d.y, imageW, imageH, minSize)
                                        resized = true
                                    }
                                }
                            }
                            event.changes.forEach { it.consume() }
                        }
                        touching = false
                        if (resized) animateTo(settle(view, area))
                    }
                },
        ) {
            drawCropOverlay(view.frame, touching)
        }

        // Barre flottante : Fermer, Réinitialiser (si changé), Enregistrer.
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(gestureInset)
                .padding(bottom = 24.dp)
                .background(BAR, RoundedCornerShape(50))
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose, enabled = !saving) {
                Icon(TossItIcons.Close, stringResource(R.string.close), tint = Color.White, modifier = Modifier.size(22.dp))
            }
            if (view != initial) {
                IconButton(onClick = { animateTo(initial) }, enabled = !saving) {
                    Icon(TossItIcons.Reset, stringResource(R.string.crop_reset), tint = Color.White, modifier = Modifier.size(22.dp))
                }
            }
            IconButton(
                enabled = !saving,
                onClick = {
                    saving = true
                    scope.launch {
                        animation?.join()
                        val ok = onSave(frameFractions(view, imageW, imageH))
                        saving = false
                        if (ok) onClose()
                    }
                },
            ) {
                if (saving) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Icon(TossItIcons.Check, stringResource(R.string.crop_save), tint = Color.White, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

/** Voile léger hors du cadre, trait blanc fin, coins en « L », grille des tiers pendant un toucher. */
private fun DrawScope.drawCropOverlay(f: app.tossit.crop.Box, touching: Boolean) {
    val veil = Color.Black.copy(alpha = 0.25f)
    drawRect(veil, Offset.Zero, Size(size.width, f.top))
    drawRect(veil, Offset(0f, f.bottom), Size(size.width, size.height - f.bottom))
    drawRect(veil, Offset(0f, f.top), Size(f.left, f.height))
    drawRect(veil, Offset(f.right, f.top), Size(size.width - f.right, f.height))
    if (touching) {
        val grid = Color.White.copy(alpha = 0.45f)
        for (i in 1..2) {
            val x = f.left + f.width * i / 3
            val y = f.top + f.height * i / 3
            drawLine(grid, Offset(x, f.top), Offset(x, f.bottom), strokeWidth = 1f)
            drawLine(grid, Offset(f.left, y), Offset(f.right, y), strokeWidth = 1f)
        }
    }
    drawRect(Color.White, Offset(f.left, f.top), Size(f.width, f.height), style = Stroke(1.dp.toPx()))
    val len = minOf(20.dp.toPx(), f.width / 2, f.height / 2)
    val w = 3.dp.toPx()
    fun corner(x: Float, y: Float, sx: Float, sy: Float) {
        drawLine(Color.White, Offset(x, y), Offset(x + sx * len, y), strokeWidth = w, cap = StrokeCap.Round)
        drawLine(Color.White, Offset(x, y), Offset(x, y + sy * len), strokeWidth = w, cap = StrokeCap.Round)
    }
    corner(f.left, f.top, 1f, 1f)
    corner(f.right, f.top, -1f, 1f)
    corner(f.right, f.bottom, -1f, -1f)
    corner(f.left, f.bottom, 1f, -1f)
}
