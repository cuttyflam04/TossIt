package app.tossit.media

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import app.tossit.R
import app.tossit.ui.TossItIcons
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import app.tossit.data.MediaItem
import coil3.compose.AsyncImage

/** Miniature carrée recadrée ; une vidéo montre une de ses images et un ▶️ dans le coin. */
@Composable
fun MediaThumbnail(item: MediaItem, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Box(modifier.aspectRatio(1f)) {
        AsyncImage(
            model = mediaRequest(context, item, THUMB_SIZE_PX),
            contentDescription = item.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (item.isVideo) {
            Icon(
                TossItIcons.Play,
                contentDescription = stringResource(R.string.video),
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                    .padding(4.dp)
                    .size(12.dp),
            )
        }
    }
}

/**
 * Image (Coil) ou vidéo (ExoPlayer). Un seul lecteur par MediaView, réutilisé d'un média à l'autre.
 * Sur une vidéo, un toucher inverse le son et [onDoubleTap] reçoit le double-tap (le lecteur capte les touchers).
 * Sans [loop], [onEnded] est appelé en fin de vidéo (ou si elle est illisible).
 * [onTap] reçoit d'abord le toucher (position x en fraction de la largeur) ; s'il renvoie false, le son s'inverse :
 * par [onToggleSound] si l'appelant pilote [soundOn], sinon localement.
 */
@Composable
fun MediaView(
    item: MediaItem,
    soundOn: Boolean,
    modifier: Modifier = Modifier,
    onDoubleTap: () -> Unit = {},
    onTap: (xFraction: Float) -> Boolean = { false },
    onToggleSound: (() -> Unit)? = null,
    loop: Boolean = true,
    paused: Boolean = false,
    onEnded: () -> Unit = {},
) {
    val context = LocalContext.current
    val player = remember { ExoPlayer.Builder(context).build() }
    var failed by remember { mutableStateOf(false) }
    var firstFrame by remember { mutableStateOf(false) }
    var sound by remember(item.id, soundOn) { mutableStateOf(soundOn) }
    val latestOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val latestOnEnded by rememberUpdatedState(onEnded)
    val latestOnTap by rememberUpdatedState(onTap)
    val latestOnToggleSound by rememberUpdatedState(onToggleSound)

    DisposableEffect(player) {
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                failed = true
                latestOnEnded()
            }

            override fun onRenderedFirstFrame() {
                firstFrame = true
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) latestOnEnded()
            }
        })
        onDispose { player.release() }
    }
    LaunchedEffect(item.id) {
        failed = false
        firstFrame = false
        if (item.isVideo) {
            player.setMediaItem(androidx.media3.common.MediaItem.fromUri(item.uri))
            player.prepare()
        } else {
            player.stop()
        }
    }
    LaunchedEffect(sound) { player.volume = if (sound) 1f else 0f }
    LaunchedEffect(loop) { player.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF }
    LifecycleStartEffect(player, paused) {
        player.playWhenReady = !paused
        onStopOrDispose { player.playWhenReady = false }
    }

    Box(modifier, contentAlignment = Alignment.Center) {
        // Formats différents : l'espace libre autour du média montre le même média, flouté et assombri.
        AsyncImage(
            model = mediaRequest(context, item, BLUR_SIZE_PX),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().blur(32.dp, BlurredEdgeTreatment.Rectangle),
        )
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
        if (!item.isVideo) {
            AsyncImage(
                model = mediaRequest(context, item),
                contentDescription = item.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            return@Box
        }
        if (!failed) {
            AndroidView(
                factory = {
                    PlayerView(it).apply {
                        useController = false
                        this.player = player
                        // Transparent hors de la vidéo : le fond flouté reste visible sur les côtés.
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                    }
                },
                modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            if (!latestOnTap(it.x / size.width)) latestOnToggleSound?.invoke() ?: run { sound = !sound }
                        },
                        onDoubleTap = { latestOnDoubleTap() },
                    )
                },
            )
        }
        // Image de la vidéo tant que la lecture n'a pas affiché sa première image, ou si elle a échoué.
        if (failed || !firstFrame) {
            AsyncImage(
                model = mediaRequest(context, item),
                contentDescription = item.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (failed) {
            Icon(
                TossItIcons.Warning,
                contentDescription = stringResource(R.string.video_unreadable),
                tint = Color.White,
                modifier = Modifier.background(Color.Black.copy(alpha = 0.55f), CircleShape).padding(16.dp).size(40.dp),
            )
        }
    }
}
