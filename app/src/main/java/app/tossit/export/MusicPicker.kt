package app.tossit.export

import android.content.Intent
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tossit.R
import app.tossit.ui.Choices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.random.Random

enum class MusicMode { NONE, COMPOSED, PHONE }

/** Durée d'écoute avant de lancer : assez pour juger, sans attendre. */
private const val LISTEN_MS = 15_000L

/**
 * Musique de la vidéo : aucune, composée par l'app (🎲 pour une autre), ou un morceau du téléphone dont on choisit
 * le passage. « Écouter » joue ce qui sera dans la vidéo (15 s). [videoMs] : durée de la vidéo, pour borner le passage.
 */
@Composable
fun MusicPicker(vm: AtelierViewModel, videoMs: Long) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var preparing by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) } // une seule écoute à la fois : la précédente est annulée
    fun stop() {
        job?.cancel()
        job = null
        player?.release()
        player = null
        preparing = false
    }
    DisposableEffect(Unit) { onDispose { stop() } }

    // Préparation (composition du morceau, ouverture du fichier) hors du fil principal, puis 15 s d'écoute.
    fun listen(prepare: suspend () -> Pair<String, Int>) { // (chemin ou adresse, départ en ms)
        stop()
        preparing = true
        job = scope.launch {
            val mp = runCatching {
                val (source, startMs) = prepare()
                withContext(Dispatchers.IO) {
                    MediaPlayer().apply {
                        setDataSource(context, Uri.parse(source))
                        prepare()
                        seekTo(startMs)
                    }
                }
            }.getOrNull()
            preparing = false
            if (mp == null || !isActive) {
                mp?.release()
                return@launch
            }
            player = mp
            mp.setOnCompletionListener { stop() }
            mp.start()
            delay(LISTEN_MS)
            stop()
        }
    }
    val busy = preparing || player != null

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        stop()
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        vm.music = uri
        vm.musicStartMs = 0
        vm.musicName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }?.substringBeforeLast('.') ?: ""
        vm.musicDurationMs = runCatching {
            MediaMetadataRetriever().run {
                setDataSource(context, uri)
                extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong().also { release() }
            }
        }.getOrNull() ?: 0
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Choices(
            stringResource(R.string.atelier_music),
            listOf(
                stringResource(R.string.atelier_music_none) to MusicMode.NONE,
                stringResource(R.string.atelier_music_composed) to MusicMode.COMPOSED,
                stringResource(R.string.atelier_music_phone) to MusicMode.PHONE,
            ),
            vm.musicMode,
        ) { stop(); vm.musicMode = it }

        when (vm.musicMode) {
            MusicMode.NONE -> Unit
            MusicMode.COMPOSED -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.atelier_music_melody, (vm.composedSeed % 10_000).let { if (it < 0) -it else it }), Modifier.weight(1f))
                TextButton(onClick = { stop(); vm.composedSeed = Random.nextLong() }) { Text(stringResource(R.string.atelier_music_another)) }
                ListenButton(preparing, playing = player != null, onStop = ::stop) {
                    listen {
                        val wav = File(context.cacheDir, "ecoute.wav")
                        withContext(Dispatchers.IO) { MusicComposer(vm.composedSeed).writeWav(wav, LISTEN_MS * 1000) }
                        Uri.fromFile(wav).toString() to 0
                    }
                }
            }
            MusicMode.PHONE -> {
                val uri = vm.music
                if (uri == null) {
                    OutlinedButton(onClick = { pick.launch(arrayOf("audio/*")) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.atelier_music_pick))
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(vm.musicName, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        TextButton(onClick = { pick.launch(arrayOf("audio/*")) }) { Text(stringResource(R.string.atelier_music_change)) }
                        ListenButton(preparing, playing = player != null, onStop = ::stop) { listen { uri.toString() to vm.musicStartMs.toInt() } }
                    }
                    // Passage : tout le morceau est permis ; s'il reste moins que la vidéo, la musique reprend au début du passage.
                    val lastStart = (vm.musicDurationMs - minOf(videoMs, vm.musicDurationMs)).coerceAtLeast(0)
                    if (lastStart > 0) {
                        Text(stringResource(R.string.atelier_music_start, clock(vm.musicStartMs)), style = MaterialTheme.typography.bodyMedium)
                        Slider(
                            value = vm.musicStartMs.toFloat(),
                            onValueChange = { vm.musicStartMs = it.toLong() },
                            onValueChangeFinished = { if (busy) listen { uri.toString() to vm.musicStartMs.toInt() } },
                            valueRange = 0f..lastStart.toFloat(),
                        )
                    }
                }
            }
        }
        if (vm.musicMode != MusicMode.NONE) {
            Text(stringResource(R.string.atelier_music_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ListenButton(preparing: Boolean, playing: Boolean, onStop: () -> Unit, onListen: () -> Unit) {
    OutlinedButton(onClick = { if (playing || preparing) onStop() else onListen() }) {
        Text(
            stringResource(
                when {
                    preparing -> R.string.atelier_music_preparing
                    playing -> R.string.atelier_music_stop
                    else -> R.string.atelier_music_listen
                },
            ),
        )
    }
}

/** « 1:23 » */
private fun clock(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}
