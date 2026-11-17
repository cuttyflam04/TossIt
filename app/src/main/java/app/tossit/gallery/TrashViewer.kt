package app.tossit.gallery

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.tossit.R
import app.tossit.data.MediaItem
import app.tossit.media.MediaView
import app.tossit.random.SwipeAction
import app.tossit.random.SwipeableMedia
import app.tossit.ui.TossItIcons

/**
 * Visionneur de la corbeille : gauche/droite seulement ; en bas, Restaurer et Supprimer définitivement
 * ([onDelete] demande la confirmation). [onClose] reçoit le dernier élément vu.
 */
@Composable
fun TrashViewer(
    items: List<MediaItem>,
    startId: Long,
    threshold: Float,
    tilt: Boolean,
    onRestore: (MediaItem) -> Unit,
    onDelete: (MediaItem) -> Unit,
    onClose: (lastId: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var index by rememberSaveable { mutableIntStateOf(items.indexOfFirst { it.id == startId }.coerceAtLeast(0)) }
    val item = items[index.coerceIn(0, items.lastIndex)]
    var settled by remember { mutableIntStateOf(0) }
    var zoomed by remember(item.id) { mutableStateOf(false) }
    BackHandler { onClose(item.id) }

    Column(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            SwipeableMedia(
                threshold = threshold,
                inverted = false,
                enabled = !zoomed,
                itemKey = item.id,
                settled = settled,
                flyAway = false,
                edgeTap = false,
                tilt = tilt,
                vertical = false,
                onAction = { action ->
                    when {
                        action == SwipeAction.NEXT && index < items.lastIndex -> index++
                        action == SwipeAction.PREVIOUS && index > 0 -> index--
                        else -> settled++
                    }
                },
                onDoubleTap = {},
                onCenterTap = {},
                modifier = Modifier.fillMaxSize(),
            ) { tapAt ->
                MediaView(item = item, soundOn = false, modifier = Modifier.fillMaxSize(), onTap = { tapAt(it) }, onZoomChange = { zoomed = it })
            }
            DaysLeftPill(item, Modifier.align(Alignment.TopStart).padding(12.dp))
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            IconButton(onClick = { onRestore(item) }) { Icon(TossItIcons.Reset, stringResource(R.string.restore)) }
            IconButton(onClick = { onDelete(item) }) {
                Icon(TossItIcons.Trash, stringResource(R.string.delete_forever), tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}
