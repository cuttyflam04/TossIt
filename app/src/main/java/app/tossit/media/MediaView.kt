package app.tossit.media

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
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
    onZoomChange: (zoomed: Boolean) -> Unit = {},
    showControls: Boolean = false, // barre de lecture des vidéos
    onSoundOn: (() -> Unit)? = null, // bouton volume + : le son passe à « activé »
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
    val latestOnSoundOn by rememberUpdatedState(onSoundOn)
    val latestIsVideo by rememberUpdatedState(item.isVideo)

    // Bouton volume + du téléphone (voir MainActivity.dispatchKeyEvent) : active le son de la vidéo.
    LaunchedEffect(Unit) {
        snapshotFlow { VolumeKeys.presses }.drop(1).collect {
            if (latestIsVideo) latestOnSoundOn?.invoke() ?: run { sound = true }
        }
    }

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
            player.playWhenReady = !paused
        } else {
            player.stop()
        }
    }
    LaunchedEffect(sound) {
        player.volume = if (sound) 1f else 0f
        // Avec le son, la musique des autres apps se met en pause ; muette, la vidéo ne la dérange pas.
        player.setAudioAttributes(MEDIA_AUDIO, sound)
    }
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
            ZoomableImage(item, onZoomChange)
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
        if (showControls && !failed) VideoSeekBar(player, Modifier.align(Alignment.BottomCenter))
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

private val MEDIA_AUDIO = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()

/** Appuis sur le bouton volume + (compteur), publiés par MainActivity. */
object VolumeKeys {
    var presses by mutableIntStateOf(0)
}

/**
 * Zoom de départ [fillZoom] : l'image remplit l'écran quand elle laisse un peu de vide (le reste est coupé).
 * Pincer pour zoomer (jusqu'à ×5) ou dézoomer jusqu'à l'image entière ; glisser pour se déplacer dans l'image zoomée.
 * Tant qu'elle est agrandie au-delà du départ, les gestes sont pris ici (les swipes de tri ne les voient pas) ;
 * sinon, un seul doigt passe au parent.
 */
@Composable
private fun ZoomableImage(item: MediaItem, onZoomChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    var aspect by remember(item.id) { mutableFloatStateOf(0f) } // largeur / hauteur, connue une fois l'image chargée
    var box by remember { mutableStateOf(IntSize.Zero) }
    val base = if (box.height > 0) fillZoom(aspect, box.width.toFloat() / box.height) else 1f
    val latestBase by rememberUpdatedState(base)
    var zoom by remember(item.id) { mutableStateOf<Float?>(null) } // null : zoom de départ, qui suit [base]
    var pan by remember(item.id) { mutableStateOf(Offset.Zero) }
    val latestOnZoomChange by rememberUpdatedState(onZoomChange)
    LaunchedEffect(item.id) { latestOnZoomChange(false) }
    AsyncImage(
        model = mediaRequest(context, item),
        contentDescription = item.name,
        contentScale = ContentScale.Fit,
        onSuccess = { state ->
            val size = state.painter.intrinsicSize
            if (size.height > 0f) aspect = size.width / size.height
        },
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { box = it }
            .pointerInput(item.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val start = latestBase
                        val wasZoomed = (zoom ?: start) > start * 1.02f
                        if (event.changes.count { it.pressed } >= 2 || wasZoomed) {
                            val next = ((zoom ?: start) * event.calculateZoom()).coerceIn(1f, maxOf(5f, start * 3))
                            zoom = if (abs(next - start) < start * 0.02f) null else next
                            val scale = zoom ?: start
                            // Taille de l'image affichée en entier (Fit), puis agrandie : bornes du déplacement.
                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            val fitW = if (aspect <= 0f || aspect >= w / h) w else h * aspect
                            val fitH = if (aspect <= 0f) h else fitW / aspect
                            val maxX = maxOf(0f, (fitW * scale - w) / 2)
                            val maxY = maxOf(0f, (fitH * scale - h) / 2)
                            val moved = pan + event.calculatePan()
                            pan = Offset(moved.x.coerceIn(-maxX, maxX), moved.y.coerceIn(-maxY, maxY))
                            val zoomed = scale > start * 1.02f
                            if (wasZoomed != zoomed) latestOnZoomChange(zoomed)
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .clipToBounds()
            .graphicsLayer {
                val scale = zoom ?: base
                scaleX = scale
                scaleY = scale
                translationX = pan.x
                translationY = pan.y
            },
    )
}

/**
 * Barre de lecture discrète : pause/lecture, temps, trait fin (toucher ou glisser pour chercher), durée.
 * La zone tactile du trait est plus haute que le trait lui-même, pour rester facile à attraper.
 */
@Composable
private fun VideoSeekBar(player: ExoPlayer, modifier: Modifier = Modifier) {
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(true) }
    var dragging by remember { mutableStateOf<Float?>(null) } // fraction 0..1 pendant un glissement
    LaunchedEffect(player) {
        while (true) {
            if (dragging == null) {
                position = player.currentPosition
                duration = player.duration.coerceAtLeast(0L)
            }
            playing = player.playWhenReady
            delay(200)
        }
    }
    val fraction = dragging ?: if (duration > 0) position.toFloat() / duration else 0f
    Row(
        modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = {
            player.playWhenReady = !player.playWhenReady
            playing = player.playWhenReady
        }) {
            Icon(
                if (playing) TossItIcons.Pause else TossItIcons.Play,
                contentDescription = stringResource(if (playing) R.string.pause else R.string.play),
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(formatTime((fraction * duration).toLong()), color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
        Box(
            Modifier
                .weight(1f)
                .height(24.dp)
                .padding(horizontal = 10.dp)
                .pointerInput(duration) {
                    detectTapGestures { player.seekTo((it.x / size.width).coerceIn(0f, 1f).times(duration).toLong()) }
                }
                .pointerInput(duration) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragging = (it.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = {
                            dragging?.let { player.seekTo((it * duration).toLong()) }
                            dragging = null
                        },
                        onDragCancel = { dragging = null },
                    ) { change, _ ->
                        change.consume()
                        dragging = (change.position.x / size.width).coerceIn(0f, 1f)
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.3f), RoundedCornerShape(50)))
            Box(Modifier.fillMaxWidth(fraction).height(3.dp).background(Color.White.copy(alpha = 0.9f), RoundedCornerShape(50)))
        }
        Text(formatTime(duration), color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
    }
}

private fun formatTime(ms: Long) = "%d:%02d".format(ms / 60_000, ms / 1000 % 60)

/** Repère du dossier d'origine, en haut du média. */
@Composable
fun FolderRibbon(relativePath: String, modifier: Modifier = Modifier) {
    Row(
        modifier.background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(TossItIcons.Folder, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
        Spacer(Modifier.size(6.dp))
        Text(relativePath.trimEnd('/').substringAfterLast('/'), color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}
