package app.tossit.media

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.clickable
import androidx.compose.runtime.staticCompositionLocalOf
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

/** Réglages de lecture et de ressenti, fournis par MainActivity à tous les écrans. */
data class UiPrefs(
    val seekSeconds: Int = 10, // double toucher à gauche / à droite d'une vidéo
    val speed: Float = 2f, // appui long sur une vidéo
    val endNext: Boolean = false, // fin de vidéo : passer à la suivante (sinon rejouer)
    val vibrations: Boolean = true, // petite vibration quand un geste trie un média
)

val LocalUiPrefs = staticCompositionLocalOf { UiPrefs() }

/** Distance (vers le haut) qui verrouille la vitesse rapide pendant un appui long. */
private val LOCK_DISTANCE = 72.dp

/**
 * Image (Coil) ou vidéo (ExoPlayer). Un seul lecteur par MediaView, réutilisé d'un média à l'autre.
 * Vidéo : double toucher à gauche / à droite = recul / avance de [UiPrefs.seekSeconds], au centre = [onDoubleTap] ;
 * appui long = vitesse [UiPrefs.speed] tant qu'on tient ; en tenant, glisser vers le haut la verrouille.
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
    val prefs = LocalUiPrefs.current
    val latestPrefs by rememberUpdatedState(prefs)
    var fast by remember(item.id) { mutableStateOf(false) } // appui long en cours
    var locked by remember(item.id) { mutableStateOf(false) } // vitesse rapide verrouillée
    var seekDir by remember { mutableIntStateOf(0) } // -1 / +1 : retour visuel du double toucher
    var seekTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(fast, locked, prefs.speed) { player.setPlaybackSpeed(if (fast || locked) prefs.speed else 1f) }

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
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                if (!latestOnTap(it.x / size.width)) latestOnToggleSound?.invoke() ?: run { sound = !sound }
                            },
                            onDoubleTap = {
                                val x = it.x / size.width
                                val dir = if (x < 1f / 3) -1 else if (x > 2f / 3) 1 else 0
                                if (dir == 0) {
                                    latestOnDoubleTap()
                                } else {
                                    val target = player.currentPosition + dir * latestPrefs.seekSeconds * 1000L
                                    player.seekTo(target.coerceIn(0L, player.duration.coerceAtLeast(0L)))
                                    seekDir = dir
                                    seekTick++
                                }
                            },
                        )
                    }
                    // Après le précédent dans la chaîne : reçoit les événements d'abord, et les consomme pendant un
                    // appui long (ni toucher, ni swipe de tri ne partent alors).
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val press = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                            press.consume()
                            fast = true
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!locked && down.position.y - change.position.y > LOCK_DISTANCE.toPx()) locked = true
                                event.changes.forEach { it.consume() }
                                if (!change.pressed) break
                            }
                            fast = false
                        }
                    },
            )
            SeekFlash(seekDir, seekTick, latestPrefs.seekSeconds)
            if (fast || locked) {
                SpeedPill(prefs.speed, locked, onUnlock = { locked = false }, Modifier.align(Alignment.TopCenter).padding(top = 72.dp))
            }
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

/** « −10 s » / « +10 s » qui apparaît du côté touché, puis s'efface. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.SeekFlash(dir: Int, tick: Int, seconds: Int) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(tick) {
        if (tick == 0) return@LaunchedEffect
        visible = true
        delay(650)
        visible = false
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = visible && dir != 0,
        enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.8f),
        exit = androidx.compose.animation.fadeOut(),
        modifier = Modifier.align(if (dir < 0) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 28.dp),
    ) {
        Text(
            stringResource(if (dir < 0) R.string.seek_back else R.string.seek_forward, seconds),
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.background(Color.Black.copy(alpha = 0.55f), CircleShape).padding(horizontal = 18.dp, vertical = 12.dp),
        )
    }
}

/** Pastille de vitesse : « ×2 » pendant l'appui long, « ×2 🔒 » verrouillée (la toucher déverrouille). */
@Composable
private fun SpeedPill(speed: Float, locked: Boolean, onUnlock: () -> Unit, modifier: Modifier = Modifier) {
    val label = "×" + (if (speed % 1f == 0f) speed.toInt().toString() else speed.toString().replace('.', ',')) + if (locked) " 🔒" else ""
    Text(
        label,
        color = MaterialTheme.colorScheme.onPrimary,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier
            .background(MaterialTheme.colorScheme.primary, CircleShape)
            .then(if (locked) Modifier.clickable(onClick = onUnlock) else Modifier)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

private val MEDIA_AUDIO = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()

/** Appuis sur le bouton volume + (compteur), publiés par MainActivity. */
object VolumeKeys {
    var presses by mutableIntStateOf(0)
}

/**
 * Pincer pour zoomer (×1 à ×5), glisser pour se déplacer dans l'image zoomée. Tant qu'elle est zoomée, les
 * gestes sont pris ici (les swipes de tri ne les voient pas) ; à ×1, un seul doigt passe au parent.
 */
@Composable
private fun ZoomableImage(item: MediaItem, onZoomChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    var scale by remember(item.id) { mutableFloatStateOf(1f) }
    var pan by remember(item.id) { mutableStateOf(Offset.Zero) }
    val latestOnZoomChange by rememberUpdatedState(onZoomChange)
    LaunchedEffect(item.id) { latestOnZoomChange(false) }
    AsyncImage(
        model = mediaRequest(context, item),
        contentDescription = item.name,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(item.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } >= 2 || scale > 1f) {
                            val wasZoomed = scale > 1f
                            val next = (scale * event.calculateZoom()).coerceIn(1f, 5f)
                            scale = if (next < 1.02f) 1f else next
                            val maxX = (scale - 1) * size.width / 2
                            val maxY = (scale - 1) * size.height / 2
                            val moved = pan + event.calculatePan()
                            pan = Offset(moved.x.coerceIn(-maxX, maxX), moved.y.coerceIn(-maxY, maxY))
                            if (wasZoomed != scale > 1f) latestOnZoomChange(scale > 1f)
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .graphicsLayer {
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
