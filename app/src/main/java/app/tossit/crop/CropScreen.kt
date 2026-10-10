package app.tossit.crop

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.tossit.data.ImageGeometry
import app.tossit.data.MediaItem
import app.tossit.data.MediaRepository
import app.tossit.data.SettingsStore
import kotlinx.coroutines.flow.first
import app.tossit.media.mediaRequest
import androidx.compose.ui.res.stringResource
import app.tossit.R
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch

private val RATIOS = listOf("1:1" to 1f, "4:3" to 4f / 3f, "16:9" to 16f / 9f) // précédés de « Libre »

@Composable
fun CropScreen(item: MediaItem, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repo = remember { MediaRepository(context) }
    val settings = remember { SettingsStore(context) }
    val latestOnDone by rememberUpdatedState(onDone)
    val geometry by produceState<ImageGeometry?>(null, item.id) {
        value = repo.geometry(item)
        if (value == null) {
            Toast.makeText(context, R.string.crop_failed, Toast.LENGTH_SHORT).show()
            latestOnDone()
        }
    }
    var rect by remember { mutableStateOf(floatArrayOf(0.1f, 0.1f, 0.9f, 0.9f)) }
    var ratio by remember { mutableStateOf<Float?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    BackHandler(onBack = onDone)

    val g = geometry
    Column(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(1f).padding(24.dp), contentAlignment = Alignment.Center) {
            if (g == null) {
                CircularProgressIndicator()
            } else {
                CropArea(item, g.displayAspect, rect, ratio, onRectChange = { rect = it })
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            // Rognage intelligent (essai) : place le cadre sur l'image contenue dans une capture d'écran.
            AssistChip(
                onClick = {
                    scope.launch {
                        val found = repo.displayPixels(item)?.let { (px, w, h) -> detectContentRect(px, w, h) }
                        if (found == null) {
                            Toast.makeText(context, R.string.detect_none, Toast.LENGTH_SHORT).show()
                        } else {
                            ratio = null
                            rect = found
                        }
                    }
                },
                label = { Text(stringResource(R.string.detect)) },
            )
            (listOf(stringResource(R.string.crop_free) to null) + RATIOS).forEach { (label, value) ->
                FilterChip(
                    selected = ratio == value,
                    onClick = {
                        ratio = value
                        if (g != null) rect = lockAspect(rect, value, g.displayAspect)
                    },
                    label = { Text(label) },
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            OutlinedButton(onClick = onDone, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.cancel)) }
            Button(
                enabled = g != null && !saving,
                onClick = {
                    saving = true
                    scope.launch {
                        val savedIn = repo.saveCrop(item, rect)
                        val message = when (savedIn) {
                            null -> context.getString(R.string.crop_failed)
                            item.relativePath -> context.getString(R.string.crop_saved)
                            // Hors DCIM/Pictures : explication la première fois seulement.
                            else -> if (settings.cropFallbackExplained.first()) {
                                context.getString(R.string.crop_saved)
                            } else {
                                settings.setCropFallbackExplained()
                                context.getString(R.string.crop_saved_in, savedIn.trimEnd('/'))
                            }
                        }
                        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        saving = false
                        if (savedIn != null) onDone()
                    }
                },
                modifier = Modifier.weight(1f),
            ) { Text(stringResource(R.string.save_copy)) }
        }
    }
}

/** Image et cadre : les 4 coins se glissent, l'intérieur déplace le cadre. */
@Composable
private fun CropArea(item: MediaItem, aspect: Float, rect: FloatArray, ratio: Float?, onRectChange: (FloatArray) -> Unit) {
    val latestRect by rememberUpdatedState(rect)
    val latestRatio by rememberUpdatedState(ratio)
    val latestOnChange by rememberUpdatedState(onRectChange)
    val accent = MaterialTheme.colorScheme.primary

    Box(
        Modifier
            .aspectRatio(aspect)
            .pointerInput(aspect) {
                val reach = 32.dp.toPx()
                var mode = NONE
                detectDragGestures(
                    onDragStart = { p ->
                        val r = latestRect
                        val w = size.width
                        val h = size.height
                        val corners = listOf(
                            Offset(r[0] * w, r[1] * h), Offset(r[2] * w, r[1] * h),
                            Offset(r[2] * w, r[3] * h), Offset(r[0] * w, r[3] * h),
                        )
                        mode = corners.indexOfFirst { (it - p).getDistance() < reach }
                        if (mode < 0 && p.x in r[0] * w..r[2] * w && p.y in r[1] * h..r[3] * h) mode = MOVE
                    },
                ) { change, drag ->
                    if (mode == NONE) return@detectDragGestures
                    change.consume()
                    latestOnChange(dragRect(latestRect, mode, drag.x / size.width, drag.y / size.height, latestRatio, aspect))
                }
            }
            .drawWithContent {
                drawContent()
                val l = rect[0] * size.width
                val t = rect[1] * size.height
                val r = rect[2] * size.width
                val b = rect[3] * size.height
                val dim = Color.Black.copy(alpha = 0.5f)
                drawRect(dim, Offset.Zero, Size(size.width, t))
                drawRect(dim, Offset(0f, b), Size(size.width, size.height - b))
                drawRect(dim, Offset(0f, t), Size(l, b - t))
                drawRect(dim, Offset(r, t), Size(size.width - r, b - t))
                drawRect(accent, Offset(l, t), Size(r - l, b - t), style = Stroke(2.dp.toPx()))
                listOf(Offset(l, t), Offset(r, t), Offset(r, b), Offset(l, b)).forEach {
                    drawCircle(accent, radius = 8.dp.toPx(), center = it)
                }
            },
    ) {
        AsyncImage(
            model = mediaRequest(LocalContext.current, item),
            contentDescription = item.name,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private const val NONE = -1
private const val MOVE = 4

/** Coins 0..3 (haut-gauche, haut-droit, bas-droit, bas-gauche) ou MOVE ; avec un ratio, le coin opposé reste fixe. */
private fun dragRect(r: FloatArray, mode: Int, dx: Float, dy: Float, ratio: Float?, aspect: Float): FloatArray {
    if (mode == MOVE) {
        val mx = dx.coerceIn(-r[0], 1 - r[2])
        val my = dy.coerceIn(-r[1], 1 - r[3])
        return floatArrayOf(r[0] + mx, r[1] + my, r[2] + mx, r[3] + my)
    }
    val min = 0.05f
    var (l, t, right, b) = r
    when (mode) {
        0 -> { l += dx; t += dy }
        1 -> { right += dx; t += dy }
        2 -> { right += dx; b += dy }
        3 -> { l += dx; b += dy }
    }
    l = l.coerceIn(0f, right - min)
    right = right.coerceIn(l + min, 1f)
    t = t.coerceIn(0f, b - min)
    b = b.coerceIn(t + min, 1f)
    if (ratio != null) {
        val h = (right - l) * aspect / ratio
        if (mode == 0 || mode == 1) t = b - h else b = t + h
        if (t < 0f || b > 1f) return r
    }
    return floatArrayOf(l, t, right, b)
}
