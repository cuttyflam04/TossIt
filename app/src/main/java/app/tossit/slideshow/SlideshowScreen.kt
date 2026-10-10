package app.tossit.slideshow

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tossit.data.MediaItem
import app.tossit.data.MediaRepository
import app.tossit.data.NavMode
import app.tossit.data.SettingsStore
import app.tossit.media.MediaView
import app.tossit.media.prefetch
import androidx.compose.ui.platform.LocalContext
import app.tossit.R
import androidx.compose.ui.res.stringResource
import app.tossit.ui.Choices
import app.tossit.ui.Motion
import app.tossit.ui.TossItIcons
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.random.Random

/** Ce que le lecteur doit montrer, une fois « Lancer » touché. */
data class Slideshow(val items: List<MediaItem>, val config: SlideshowConfig, val soundOn: Boolean, val navMode: NavMode)

class SlideshowViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = MediaRepository(app)
    private val settings = SettingsStore(app)
    val config: StateFlow<SlideshowConfig?> = settings.slideshowConfig.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun update(config: SlideshowConfig) {
        viewModelScope.launch { settings.setSlideshowConfig(config) }
    }

    /** Liste vide si rien ne correspond aux réglages. */
    suspend fun prepare(config: SlideshowConfig): Slideshow {
        val items = when (config.source) {
            SlideSource.FAVORITES -> repo.favorites()
            SlideSource.FOLDERS -> repo.media(settings.selectedFolders.first())
        }
        return Slideshow(buildSequence(items, config, Random), config, settings.videoSoundOn.first(), settings.navMode.first())
    }
}

@Composable
/** [launchRequest] change quand l'onglet est touché de nouveau : lance le diaporama avec les réglages enregistrés. */
fun SlideshowScreen(
    onLaunch: (Slideshow) -> Unit,
    modifier: Modifier = Modifier,
    launchRequest: Int = 0,
    vm: SlideshowViewModel = viewModel(),
) {
    val config by vm.config.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var empty by remember { mutableStateOf(false) }
    val cfg = config ?: return
    val latestOnLaunch by rememberUpdatedState(onLaunch)
    LaunchedEffect(launchRequest) {
        if (launchRequest == 0) return@LaunchedEffect
        val show = vm.prepare(cfg)
        if (show.items.isEmpty()) empty = true else latestOnLaunch(show)
    }

    SlideshowForm(
        config = cfg,
        empty = empty,
        onChange = {
            empty = false
            vm.update(it)
        },
        onLaunch = {
            scope.launch {
                val show = vm.prepare(cfg)
                if (show.items.isEmpty()) empty = true else onLaunch(show)
            }
        },
        modifier = modifier,
    )
}

@Composable
fun SlideshowForm(
    config: SlideshowConfig,
    empty: Boolean,
    onChange: (SlideshowConfig) -> Unit,
    onLaunch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Choices(
            stringResource(R.string.slide_source),
            listOf(
                stringResource(R.string.slide_source_folders) to SlideSource.FOLDERS,
                stringResource(R.string.slide_source_favorites) to SlideSource.FAVORITES,
            ),
            config.source,
        ) { onChange(config.copy(source = it)) }
        Choices(
            stringResource(R.string.slide_type),
            listOf(
                stringResource(R.string.slide_type_photos) to SlideType.PHOTOS,
                stringResource(R.string.slide_type_videos) to SlideType.VIDEOS,
                stringResource(R.string.slide_type_both) to SlideType.BOTH,
            ),
            config.type,
        ) { onChange(config.copy(type = it)) }
        Choices(
            stringResource(R.string.slide_order),
            listOf(stringResource(R.string.slide_order_random) to true, stringResource(R.string.slide_order_chrono) to false),
            config.shuffle,
        ) { onChange(config.copy(shuffle = it)) }
        Choices(
            stringResource(R.string.slide_photo_duration),
            listOf(3, 5, 10, 20).map { stringResource(R.string.seconds, it) to it },
            config.photoSeconds,
        ) { onChange(config.copy(photoSeconds = it)) }
        Choices(
            stringResource(R.string.slide_videos),
            listOf(stringResource(R.string.slide_videos_full) to null) +
                listOf(5, 10, 30).map { stringResource(R.string.slide_videos_cut, it) to it },
            config.videoMaxSeconds,
        ) { onChange(config.copy(videoMaxSeconds = it)) }
        Choices(
            stringResource(R.string.slide_length),
            listOf(stringResource(R.string.slide_loop) to SlideLength.Loop) +
                listOf(10, 25, 50).map { stringResource(R.string.slide_count, it) to SlideLength.Count(it) } +
                listOf(5, 15, 30).map { stringResource(R.string.slide_minutes, it) to SlideLength.Minutes(it) },
            config.length,
        ) { onChange(config.copy(length = it)) }
        Choices(
            stringResource(R.string.slide_transition),
            listOf(stringResource(R.string.slide_fade) to true, stringResource(R.string.slide_none) to false),
            config.fade,
        ) { onChange(config.copy(fade = it)) }
        if (empty) Text(stringResource(R.string.slide_empty), color = MaterialTheme.colorScheme.error)
        Button(onClick = onLaunch, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.slide_start)) }
    }
}

/** Plein écran, écran maintenu allumé. Un toucher met en pause et affiche les contrôles. */
@Composable
fun SlideshowPlayer(show: Slideshow, onExit: () -> Unit, modifier: Modifier = Modifier) {
    val cfg = show.config
    var sequence by remember { mutableStateOf(show.items) }
    var index by remember { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) } // change à chaque diapo, même si le média se répète
    var paused by remember { mutableStateOf(false) }
    val latestOnExit by rememberUpdatedState(onExit)

    fun go(step: Int) {
        val next = index + step
        when {
            next < 0 -> index = 0
            next < sequence.size -> index = next
            cfg.length is SlideLength.Count -> latestOnExit()
            else -> { // Loop et Minutes recommencent ; Minutes s'arrête à l'échéance
                if (cfg.shuffle) sequence = buildSequence(sequence, cfg, Random)
                index = 0
            }
        }
        tick++
    }

    val activity = LocalActivity.current
    val view = LocalView.current
    DisposableEffect(activity, view) {
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = true
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            view.keepScreenOn = false
        }
    }
    BackHandler(onBack = onExit)

    val item = sequence[index]
    val context = LocalContext.current
    LaunchedEffect(tick) { prefetch(context, listOfNotNull(sequence.getOrNull(index + 1))) }
    LaunchedEffect(tick, paused) {
        if (paused) return@LaunchedEffect
        val seconds = if (item.isVideo) cfg.videoMaxSeconds else cfg.photoSeconds
        if (seconds != null) {
            delay(seconds * 1000L)
            go(1)
        }
    }
    val minutes = (cfg.length as? SlideLength.Minutes)?.m
    if (minutes != null) {
        LaunchedEffect(Unit) {
            var elapsed = 0L
            while (elapsed < minutes * 60_000L) {
                delay(1000)
                if (!paused) elapsed += 1000
            }
            latestOnExit()
        }
    }

    Box(modifier.fillMaxSize().background(Color.Black)) {
        Crossfade(targetState = tick to item, animationSpec = tween(if (cfg.fade) Motion.LONG else 0), label = "slide") { (slideTick, shown) ->
            MediaView(
                item = shown,
                soundOn = show.soundOn,
                modifier = Modifier.fillMaxSize(),
                loop = false,
                paused = paused,
                onEnded = { if (slideTick == tick && !paused) go(1) },
            )
        }
        // Toucher : pause au centre ; en « Toucher un bord », tiers gauche/droit = précédent/suivant.
        // En « Glisser », un glissement horizontal change de média.
        val edgeTap = show.navMode == NavMode.EDGE_TAP
        Box(
            Modifier
                .matchParentSize()
                .pointerInput(edgeTap) {
                    detectTapGestures { p ->
                        val x = p.x / size.width
                        when {
                            edgeTap && x < 1f / 3 -> go(-1)
                            edgeTap && x > 2f / 3 -> go(1)
                            else -> paused = !paused
                        }
                    }
                }
                .pointerInput(edgeTap) {
                    if (edgeTap) return@pointerInput
                    var total = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = { if (total < -100) go(1) else if (total > 100) go(-1) },
                    ) { _, dx -> total += dx }
                },
        )
        if (paused) {
            Row(
                Modifier.align(Alignment.BottomCenter).padding(32.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Control(TossItIcons.Previous, stringResource(R.string.previous)) { go(-1) }
                Control(TossItIcons.Play, stringResource(R.string.resume), primary = true) { paused = false }
                Control(TossItIcons.Next, stringResource(R.string.next)) { go(1) }
                Control(TossItIcons.Close, stringResource(R.string.quit), onClick = onExit)
            }
        }
    }
}

/** Pastille claire sur fond noir : lisible quelle que soit l'image ; « Reprendre » à l'accent. */
@Composable
private fun Control(icon: ImageVector, label: String, primary: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(if (primary) 64.dp else 52.dp)
            .background(if (primary) colors.primary else Color.White.copy(alpha = 0.9f), CircleShape),
    ) {
        Icon(icon, contentDescription = label, tint = if (primary) colors.onPrimary else Color.Black)
    }
}
