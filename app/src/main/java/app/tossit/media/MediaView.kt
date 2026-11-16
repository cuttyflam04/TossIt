package app.tossit.media

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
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
    val seekSeconds: Int = 5, // double toucher à gauche / à droite d'une vidéo
    val speed: Float = 2f, // appui long sur une vidéo
    val endNext: Boolean = false, // fin de vidéo : passer à la suivante (sinon rejouer)
    val vibrations: Boolean = true, // petite vibration quand un geste trie un média
)

val LocalUiPrefs = staticCompositionLocalOf { UiPrefs() }

/** Distance glissée (n'importe quel sens) qui remplit le cercle du verrou pendant un appui long. */
private val LOCK_DISTANCE = 80.dp

/**
 * Image (Coil) ou vidéo (ExoPlayer). Un seul lecteur par MediaView, réutilisé d'un média à l'autre.
 * Vidéo (gestes dans [VideoGestures]) : double toucher à gauche / à droite = recul / avance de [UiPrefs.seekSeconds]
 * (tenu : ±1 s en continu), au centre = pause/lecture ; appui long = vitesse [UiPrefs.speed], glisser remplit le
 * cercle du verrou. Sans [loop], [onEnded] est appelé en fin de vidéo (ou si elle est illisible).
 * [onTap] reçoit d'abord le toucher (position x en fraction de la largeur) ; s'il renvoie false, le son s'inverse :
 * par [onToggleSound] si l'appelant pilote [soundOn], sinon localement.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class) // videoDecoderCounters (mesure du ×2)
@Composable
fun MediaView(
    item: MediaItem,
    soundOn: Boolean,
    modifier: Modifier = Modifier,
    onTap: (xFraction: Float) -> Boolean = { false },
    onToggleSound: (() -> Unit)? = null,
    loop: Boolean = true,
    paused: Boolean = false,
    onEnded: () -> Unit = {},
    onZoomChange: (zoomed: Boolean) -> Unit = {},
    showControls: Boolean = false, // barre de lecture des vidéos
    minimalBar: Boolean = false, // mode immersif : trait fin tout en bas (si pas de [showControls])
    onSoundOn: (() -> Unit)? = null, // bouton volume + : le son passe à « activé »
) {
    val context = LocalContext.current
    val player = remember { ExoPlayer.Builder(context).build() }
    var failed by remember { mutableStateOf(false) }
    var firstFrame by remember { mutableStateOf(false) }
    var sound by remember(item.id, soundOn) { mutableStateOf(soundOn) }
    val latestOnEnded by rememberUpdatedState(onEnded)
    val latestOnTap by rememberUpdatedState(onTap)
    val latestOnToggleSound by rememberUpdatedState(onToggleSound)
    val latestOnSoundOn by rememberUpdatedState(onSoundOn)
    val latestIsVideo by rememberUpdatedState(item.isVideo)
    val prefs = LocalUiPrefs.current
    val latestPrefs by rememberUpdatedState(prefs)
    var fast by remember(item.id) { mutableStateOf(false) } // appui long en cours
    var locked by remember(item.id) { mutableStateOf(false) } // vitesse rapide verrouillée
    var lockProgress by remember(item.id) { mutableFloatStateOf(0f) } // cercle du verrou, 0..1
    var seekDir by remember { mutableIntStateOf(0) } // -1 / +1 : retour visuel du double toucher
    var seekTotal by remember { mutableIntStateOf(0) } // cumul affiché (« +15 s »)
    var seekTick by remember { mutableIntStateOf(0) }
    var playTick by remember { mutableIntStateOf(0) } // pause/lecture au double toucher central
    val view = androidx.compose.ui.platform.LocalView.current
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
                    // Une seule boucle pour tous les gestes (ils ne se volent plus le doigt). Plus intérieure que le
                    // swipe de tri du parent : elle voit chaque événement avant lui et ne le prend que si le geste est
                    // à elle (appui long, saut tenu). Pendant l'attente de l'appui long, elle ne prend rien.
                    // Clé item.id : fast, locked, sound… sont recréés par média ; la boucle doit écrire dans les
                    // nouveaux (avec Unit, elle gardait ceux du premier média : l'appui long ne marchait plus ensuite).
                    .pointerInput(item.id) {
                        val gestures = VideoGestures(
                            width = size.width.toFloat(),
                            seekSeconds = latestPrefs.seekSeconds,
                            longPressMs = viewConfiguration.longPressTimeoutMillis,
                            doubleTapMs = viewConfiguration.doubleTapTimeoutMillis,
                            tolerancePx = viewConfiguration.touchSlop * 3,
                            lockDistancePx = LOCK_DISTANCE.toPx(),
                        )
                        var seekTarget = 0L // les sauts rapprochés partent de la dernière cible, pas de la position
                        var seekAt = 0L //    pas encore atteinte par le lecteur
                        var droppedAtStart = 0
                        fun vibrate(kind: Int) {
                            if (latestPrefs.vibrations) view.performHapticFeedback(kind)
                        }
                        fun handle(effects: List<GestureEffect>) = effects.forEach { e ->
                            when (e) {
                                is GestureEffect.Tap ->
                                    if (!latestOnTap(e.x)) latestOnToggleSound?.invoke() ?: run { sound = !sound }
                                is GestureEffect.Seek -> {
                                    val now = SystemClock.uptimeMillis()
                                    val base = if (now - seekAt < 1000) seekTarget else player.currentPosition
                                    seekTarget = (base + e.dir * e.ms).coerceIn(0L, player.duration.coerceAtLeast(0L))
                                    seekAt = now
                                    player.seekTo(seekTarget)
                                    seekDir = e.dir
                                    seekTotal = e.totalSeconds
                                    seekTick++
                                }
                                GestureEffect.TogglePlay -> {
                                    player.playWhenReady = !player.playWhenReady
                                    playTick++
                                }
                                GestureEffect.FastStart -> {
                                    player.videoDecoderCounters?.let {
                                        it.ensureUpdated()
                                        droppedAtStart = it.droppedBufferCount
                                    }
                                    fast = true
                                    lockProgress = 0f
                                    vibrate(HapticFeedbackConstants.LONG_PRESS)
                                }
                                is GestureEffect.LockProgress -> lockProgress = e.fraction
                                GestureEffect.Locked -> {
                                    locked = true
                                    vibrate(HapticFeedbackConstants.CONFIRM)
                                }
                                GestureEffect.FastEnd -> {
                                    fast = false
                                    // Régularité du ×2 : images sautées pendant l'appui (lu dans logcat, tag TossItSpeed).
                                    player.videoDecoderCounters?.let {
                                        it.ensureUpdated()
                                        android.util.Log.d("TossItSpeed", "images sautées pendant l'appui : ${it.droppedBufferCount - droppedAtStart}")
                                    }
                                }
                            }
                        }
                        awaitPointerEventScope {
                            var pointer: PointerId? = null
                            while (true) {
                                gestures.width = size.width.toFloat()
                                gestures.seekSeconds = latestPrefs.seekSeconds
                                val deadline = gestures.deadline
                                val event = if (deadline == null) {
                                    awaitPointerEvent()
                                } else {
                                    withTimeoutOrNull((deadline - SystemClock.uptimeMillis()).coerceAtLeast(0L)) { awaitPointerEvent() }
                                }
                                if (event == null) {
                                    handle(gestures.timeout(deadline!!))
                                    continue
                                }
                                // Délais échus avant cet événement (il peut arriver un peu après) : d'abord eux.
                                val time = event.changes.firstOrNull()?.uptimeMillis ?: SystemClock.uptimeMillis()
                                while (gestures.deadline?.let { it <= time } == true) handle(gestures.timeout(gestures.deadline!!))
                                for (change in event.changes) {
                                    val t = change.uptimeMillis
                                    when {
                                        pointer == null && change.changedToDownIgnoreConsumed() -> {
                                            pointer = change.id
                                            handle(gestures.down(t, change.position.x, change.position.y))
                                            change.consume() // le parent ne le prend pas pour un toucher (son swipe, si)
                                        }
                                        change.id == pointer && change.changedToUpIgnoreConsumed() -> {
                                            pointer = null
                                            if (!gestures.swiping) change.consume()
                                            handle(gestures.up(t))
                                        }
                                        change.id == pointer && change.pressed -> {
                                            handle(gestures.move(t, change.position.x, change.position.y))
                                            if (gestures.claimed) change.consume()
                                        }
                                        gestures.claimed -> change.consume()
                                    }
                                }
                            }
                        }
                    },
            )
            SeekFlash(seekDir, seekTick, seekTotal)
            PlayFlash(playTick, player)
            if (fast || locked) {
                SpeedPill(prefs.speed, lockProgress, locked, onUnlock = { locked = false }, Modifier.align(Alignment.TopCenter).padding(top = 72.dp))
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
        else if (minimalBar && !failed) MinimalSeekBar(player, Modifier.align(Alignment.BottomCenter))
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

/** « −5 s » / « +15 s » (cumul) qui apparaît du côté touché, puis s'efface. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.SeekFlash(dir: Int, tick: Int, seconds: Int) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(tick) {
        if (tick == 0) return@LaunchedEffect
        visible = true
        delay(800)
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

/** Icône pause / lecture au centre après un double toucher central, puis s'efface. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.PlayFlash(tick: Int, player: ExoPlayer) {
    var visible by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(true) }
    LaunchedEffect(tick) {
        if (tick == 0) return@LaunchedEffect
        playing = player.playWhenReady
        visible = true
        delay(650)
        visible = false
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.8f),
        exit = androidx.compose.animation.fadeOut(),
        modifier = Modifier.align(Alignment.Center),
    ) {
        Icon(
            if (playing) TossItIcons.Play else TossItIcons.Pause,
            contentDescription = stringResource(if (playing) R.string.play else R.string.pause),
            tint = Color.White,
            modifier = Modifier.background(Color.Black.copy(alpha = 0.55f), CircleShape).padding(18.dp).size(28.dp),
        )
    }
}

/**
 * Pastille de vitesse : « ×2 » et le cercle du verrou, qui se remplit quand on glisse en tenant (il respire tant
 * qu'il est vide, pour inviter à glisser). Plein : cadenas ; toucher la pastille déverrouille.
 */
@Composable
private fun SpeedPill(speed: Float, progress: Float, locked: Boolean, onUnlock: () -> Unit, modifier: Modifier = Modifier) {
    val label = "×" + (if (speed % 1f == 0f) speed.toInt().toString() else speed.toString().replace('.', ','))
    val breathing = androidx.compose.animation.core.rememberInfiniteTransition(label = "lock_hint")
    val hint by breathing.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.6f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(700),
            androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "lock_hint_alpha",
    )
    val shown by androidx.compose.animation.core.animateFloatAsState(if (locked) 1f else progress, label = "lock_ring")
    Row(
        modifier
            .background(Color.Black.copy(alpha = 0.55f), CircleShape)
            .then(if (locked) Modifier.clickable(onClick = onUnlock) else Modifier)
            .padding(start = 8.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize().padding(2.dp)) {
                val stroke = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawCircle(Color.White.copy(alpha = if (locked || progress > 0f) 0.25f else hint), style = stroke)
                if (shown > 0f) drawArc(Color.White, -90f, 360f * shown, useCenter = false, style = stroke)
            }
            Icon(
                TossItIcons.Lock,
                contentDescription = if (locked) stringResource(R.string.speed_unlock) else null,
                tint = Color.White.copy(alpha = if (locked) 1f else 0.35f + 0.65f * shown),
                modifier = Modifier.size(14.dp),
            )
        }
        Spacer(Modifier.size(8.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.titleMedium)
    }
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

/**
 * Mode immersif : trait de 2 dp tout en bas, toujours visible. Le toucher ou le glisser l'épaissit, affiche le temps
 * et cherche (au lâcher). Sa zone tactile s'arrête au-dessus de la zone des gestes système (sinon « accueil » la prend)
 * et garde ses glissements pour elle (pas de tri).
 */
@Composable
private fun MinimalSeekBar(player: ExoPlayer, modifier: Modifier = Modifier) {
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(player) {
        while (true) {
            if (dragging == null) {
                position = player.currentPosition
                duration = player.duration.coerceAtLeast(0L)
            }
            delay(100)
        }
    }
    val fraction = dragging ?: if (duration > 0) position.toFloat() / duration else 0f
    val active = dragging != null
    val thickness by androidx.compose.animation.core.animateDpAsState(if (active) 6.dp else 2.dp, label = "bar_thickness")
    val gestureInset = WindowInsets.systemGestures.only(WindowInsetsSides.Bottom)
    androidx.compose.foundation.layout.Column(modifier.fillMaxWidth()) {
        if (active) {
            Text(
                formatTime((fraction * duration).toLong()) + " / " + formatTime(duration),
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .padding(start = 12.dp, bottom = 8.dp)
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(28.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        dragging = (down.position.x / size.width).coerceIn(0f, 1f)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            event.changes.forEach { it.consume() }
                            if (!change.pressed) break
                            dragging = (change.position.x / size.width).coerceIn(0f, 1f)
                        }
                        dragging?.let { player.seekTo((it * player.duration.coerceAtLeast(0L)).toLong()) }
                        dragging = null
                    }
                },
            contentAlignment = Alignment.BottomStart,
        ) {
            Box(Modifier.fillMaxWidth().height(thickness).background(Color.White.copy(alpha = 0.25f)))
            Box(Modifier.fillMaxWidth(fraction).height(thickness).background(Color.White.copy(alpha = 0.9f)))
        }
        androidx.compose.foundation.layout.Spacer(Modifier.windowInsetsBottomHeight(gestureInset))
    }
}

private fun formatTime(ms: Long) ="%d:%02d".format(ms / 60_000, ms / 1000 % 60)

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
