package app.tossit.export

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.tossit.R
import app.tossit.ui.TossItIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Dernière vidéo de l'atelier pas encore montrée : gardée pour proposer de la regarder dès qu'elle est prête
 * (app ouverte) ou à la prochaine ouverture de TossIt.
 */
object VideoReady {
    /** Incrémenté quand une vidéo vient d'être prête : la fenêtre se réveille si l'app est ouverte. */
    var signal by mutableIntStateOf(0)

    data class Video(val uri: Uri, val photos: Int, val seconds: Int, val musicFailed: Boolean)

    private fun prefs(context: Context) = context.getSharedPreferences("export", Context.MODE_PRIVATE)

    fun store(context: Context, video: Video) {
        prefs(context).edit {
            putString("uri", video.uri.toString()); putInt("photos", video.photos)
            putInt("seconds", video.seconds); putBoolean("musicFailed", video.musicFailed)
        }
        signal++
    }

    fun pending(context: Context): Video? {
        val p = prefs(context)
        val uri = p.getString("uri", null) ?: return null
        return Video(Uri.parse(uri), p.getInt("photos", 0), p.getInt("seconds", 0), p.getBoolean("musicFailed", false))
    }

    fun clear(context: Context) = prefs(context).edit { clear() }

    fun open(context: Context, uri: Uri) = context.startActivity(
        Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    fun share(context: Context, uri: Uri) = context.startActivity(
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            null,
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    /** Première image de la vidéo, pour la fenêtre et la notification. */
    fun thumbnail(context: Context, uri: Uri): Bitmap? =
        runCatching { context.contentResolver.loadThumbnail(uri, Size(720, 1280), null) }.getOrNull()
}

/** « 12 photos · 1 min » */
fun videoSummary(context: Context, photos: Int, seconds: Int): String {
    val duration = when {
        seconds < 60 -> context.getString(R.string.seconds, seconds)
        seconds % 60 == 0 -> context.getString(R.string.slide_minutes, seconds / 60)
        else -> context.getString(R.string.atelier_min_sec, seconds / 60, seconds % 60)
    }
    return context.resources.getQuantityString(R.plurals.video_photos, photos, photos) + " · " + duration
}

/** Fenêtre « Ta vidéo est prête ! » : l'image de la vidéo, Regarder, Partager, Plus tard. */
@Composable
fun VideoReadyDialog() {
    val context = LocalContext.current
    var video by remember { mutableStateOf<VideoReady.Video?>(null) }
    LifecycleResumeEffect(Unit) {
        video = VideoReady.pending(context)
        onPauseOrDispose { }
    }
    LaunchedEffect(VideoReady.signal) { video = VideoReady.pending(context) }
    val v = video ?: return
    val thumb by produceState<Bitmap?>(null, v.uri) { value = withContext(Dispatchers.IO) { VideoReady.thumbnail(context, v.uri) } }
    fun done() { VideoReady.clear(context); video = null }

    Dialog(onDismissRequest = ::done) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 6.dp) {
            Column(Modifier.padding(bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    thumb?.let { Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize()) }
                    Box( // pastille lecture : la vidéo se regarde d'un toucher
                        Modifier.size(72.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Icon(TossItIcons.Play, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(36.dp)) }
                }
                Spacer(Modifier.height(18.dp))
                Text(stringResource(R.string.video_ready_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                Text(
                    videoSummary(context, v.photos, v.seconds) + "\n" +
                        stringResource(if (v.musicFailed) R.string.video_ready_no_music else R.string.video_ready_where),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
                )
                Spacer(Modifier.height(10.dp))
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { VideoReady.open(context, v.uri); done() }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Icon(TossItIcons.Play, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.video_ready_watch), style = MaterialTheme.typography.titleMedium)
                    }
                    OutlinedButton(onClick = { VideoReady.share(context, v.uri); done() }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Icon(TossItIcons.Share, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.share))
                    }
                    TextButton(onClick = ::done, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.later)) }
                }
            }
        }
    }
}
