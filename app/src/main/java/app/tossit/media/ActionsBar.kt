package app.tossit.media

import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import app.tossit.R
import app.tossit.data.MediaItem
import app.tossit.ui.Motion
import app.tossit.ui.TossItIcons
import java.text.DateFormat
import java.util.Date

/**
 * Partager, Rogner (photos, si [onCrop] est fourni), Son (vidéos, si [onToggleSound] est fourni), Infos, Favori.
 */
@Composable
fun ActionsBar(
    item: MediaItem,
    onShare: () -> Unit,
    onCrop: (() -> Unit)?,
    onInfo: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    soundOn: Boolean = false,
    onToggleSound: (() -> Unit)? = null,
) {
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        ActionButton(TossItIcons.Share, stringResource(R.string.share), onShare)
        if (onCrop != null && !item.isVideo) ActionButton(TossItIcons.Crop, stringResource(R.string.crop), onCrop)
        if (onToggleSound != null && item.isVideo) {
            if (soundOn) {
                ActionButton(TossItIcons.SoundOn, stringResource(R.string.sound_on), onToggleSound)
            } else {
                ActionButton(TossItIcons.SoundOff, stringResource(R.string.sound_off), onToggleSound)
            }
        }
        ActionButton(TossItIcons.Info, stringResource(R.string.info), onInfo)
        if (item.isFavorite) {
            ActionButton(TossItIcons.HeartFilled, stringResource(R.string.remove_favorite), onToggleFavorite, tint = MaterialTheme.colorScheme.primary)
        } else {
            ActionButton(TossItIcons.Heart, stringResource(R.string.add_favorite), onToggleFavorite)
        }
    }
}

@Composable
private fun ActionButton(icon: ImageVector, label: String, onClick: () -> Unit, tint: Color = LocalContentColor.current) {
    IconButton(onClick = onClick) { Icon(icon, contentDescription = label, tint = tint) }
}

/** Levé au lancement d'un partage : le retour dans l'app qui suit ne remélange pas Random. */
object ShareReturn {
    @Volatile private var pending = false
    fun mark() { pending = true }
    /** true une seule fois après un partage. */
    fun consume(): Boolean = pending.also { pending = false }
}

/** Au-delà, Android ne peut pas transmettre la liste au partage (environ 1 Mo par appel). */
const val SHARE_MAX = 300

/** Partage de plusieurs médias d'un coup (sélection de la Galerie) ; l'écran limite à [SHARE_MAX]. */
fun shareMany(context: Context, items: List<MediaItem>) {
    if (items.isEmpty() || items.size > SHARE_MAX) return
    if (items.size == 1) return shareMedia(context, items[0])
    ShareReturn.mark()
    val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = when {
            items.all { it.isVideo } -> "video/*"
            items.none { it.isVideo } -> "image/*"
            else -> "*/*"
        }
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(items.map { it.uri }))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, null))
}

fun shareMedia(context: Context, item: MediaItem) {
    ShareReturn.mark()
    val send = Intent(Intent.ACTION_SEND).apply {
        type = if (item.isVideo) "video/*" else "image/*"
        putExtra(Intent.EXTRA_STREAM, item.uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, null))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoSheet(item: MediaItem, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(bottom = 24.dp)) {
            ListItem(headlineContent = { Text(item.name) }, supportingContent = { Text(stringResource(R.string.info_name)) })
            ListItem(
                headlineContent = { Text(DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT).format(Date(item.dateTaken))) },
                supportingContent = { Text(stringResource(R.string.info_date)) },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.info_size_value, item.size / 1_000_000.0)) },
                supportingContent = { Text(stringResource(R.string.info_size)) },
            )
            ListItem(
                headlineContent = { Text("${item.width} × ${item.height}") },
                supportingContent = { Text(stringResource(R.string.info_dimensions)) },
            )
            ListItem(headlineContent = { Text(item.relativePath) }, supportingContent = { Text(stringResource(R.string.info_folder)) })
        }
    }
}

/** Cœur qui grossit puis s'efface (600 ms) à chaque changement de [trigger] (0 = rien). */
@Composable
fun HeartBurst(trigger: Int, favorite: Boolean, modifier: Modifier = Modifier) {
    val scale = remember { Animatable(0f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        if (trigger == 0) return@LaunchedEffect
        alpha.snapTo(1f)
        scale.snapTo(0f)
        scale.animateTo(1.2f, tween(Motion.SHORT, easing = Motion.Enter))
        scale.animateTo(1f, tween(150, easing = Motion.Enter))
        alpha.animateTo(0f, tween(250, easing = Motion.Exit))
    }
    Icon(
        if (favorite) TossItIcons.HeartFilled else TossItIcons.Heart,
        contentDescription = null,
        tint = if (favorite) MaterialTheme.colorScheme.primary else Color.White,
        modifier = modifier.size(112.dp).graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
            this.alpha = alpha.value
        },
    )
}
