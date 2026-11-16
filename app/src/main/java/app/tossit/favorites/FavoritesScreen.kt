package app.tossit.favorites

import kotlinx.coroutines.flow.first

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tossit.crop.CropScreen
import app.tossit.data.MediaItem
import app.tossit.data.MediaRepository
import app.tossit.data.MediaRequestLauncher
import app.tossit.data.RequestRunner
import app.tossit.data.SettingsStore
import app.tossit.media.ActionsBar
import app.tossit.media.FolderRibbon
import app.tossit.media.HeartBurst
import app.tossit.media.InfoSheet
import app.tossit.media.MediaThumbnail
import app.tossit.media.MediaView
import app.tossit.media.shareMedia
import app.tossit.data.NavMode
import app.tossit.media.prefetch
import app.tossit.random.SwipeAction
import app.tossit.random.SwipeableMedia
import androidx.compose.runtime.LaunchedEffect
import app.tossit.ui.HideChrome
import app.tossit.ui.ZoomableGrid
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.res.stringResource
import app.tossit.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class FavoritesViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = MediaRepository(app)
    private val settings = SettingsStore(app)
    private val _items = MutableStateFlow<List<MediaItem>?>(null) // null = chargement
    val items: StateFlow<List<MediaItem>?> = _items.asStateFlow()
    val columns: StateFlow<Int> = settings.gridColumns(GRID_KEY).stateIn(viewModelScope, SharingStarted.Eagerly, 4)
    val immersive: StateFlow<Boolean> = settings.immersive.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val tilt: StateFlow<Boolean> = settings.tiltSwipe.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val navMode: StateFlow<NavMode> = settings.navMode.stateIn(viewModelScope, SharingStarted.Eagerly, NavMode.SWIPE)
    val threshold: StateFlow<Float> = settings.swipeThreshold.stateIn(viewModelScope, SharingStarted.Eagerly, 0.25f)
    val showRibbon: StateFlow<Boolean> = settings.showFolderRibbon.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setColumns(n: Int) {
        viewModelScope.launch { settings.setGridColumns(GRID_KEY, n) }
    }

    init {
        viewModelScope.launch {
            refresh()
            repo.changes.collect { refresh() }
        }
    }

    private suspend fun refresh() {
        val all = repo.favorites()
        _items.value = when (settings.favoritesOrder.first()) {
            app.tossit.data.FavoritesOrder.RECENT -> all.sortedByDescending { it.dateTaken }
            app.tossit.data.FavoritesOrder.OLDEST -> all.sortedBy { it.dateTaken }
            app.tossit.data.FavoritesOrder.RANDOM -> all.shuffled()
        }
    }

    fun toggleFavorite(item: MediaItem, run: RequestRunner) {
        viewModelScope.launch {
            val ok = try {
                run(repo.favoriteRequest(listOf(item), !item.isFavorite))
            } catch (e: IllegalArgumentException) {
                false
            }
            if (ok) refresh()
        }
    }
}

private const val GRID_KEY = "favorites"

@Composable
fun FavoritesScreen(launcher: MediaRequestLauncher, modifier: Modifier = Modifier, vm: FavoritesViewModel = viewModel()) {
    val items by vm.items.collectAsStateWithLifecycle()
    val columns by vm.columns.collectAsStateWithLifecycle()
    val immersive by vm.immersive.collectAsStateWithLifecycle()
    val tilt by vm.tilt.collectAsStateWithLifecycle()
    val navMode by vm.navMode.collectAsStateWithLifecycle()
    val threshold by vm.threshold.collectAsStateWithLifecycle()
    val showRibbon by vm.showRibbon.collectAsStateWithLifecycle()
    var opened by rememberSaveable { mutableStateOf<Int?>(null) }
    val context = LocalContext.current
    val list = items

    val index = opened
    when {
        list == null -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        index != null && list.isNotEmpty() -> {
            BackHandler { opened = null }
            FullscreenViewer(
                items = list,
                start = index.coerceAtMost(list.lastIndex),
                onShare = { shareMedia(context, it) },
                onToggleFavorite = { vm.toggleFavorite(it, launcher::run) },
                immersive = immersive,
                tilt = tilt,
                edgeTap = navMode == NavMode.EDGE_TAP,
                threshold = threshold,
                showRibbon = showRibbon,
                modifier = modifier,
            )
        }
        list.isEmpty() -> Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.no_favorites), textAlign = TextAlign.Center)
        }
        else -> ZoomableGrid(columns = columns, onColumnsChange = vm::setColumns, modifier = modifier) {
            itemsIndexed(list, key = { _, item -> item.id }) { i, item ->
                MediaThumbnail(item, Modifier.clickable { opened = i })
            }
        }
    }
}

/**
 * Visionneur : même geste que Random (le média suit le doigt et s'envole), mais gauche/droite seulement,
 * sans les gestes de tri.
 */
@Composable
fun FullscreenViewer(
    items: List<MediaItem>,
    start: Int,
    onShare: (MediaItem) -> Unit,
    onToggleFavorite: (MediaItem) -> Unit,
    immersive: Boolean,
    tilt: Boolean,
    edgeTap: Boolean,
    threshold: Float,
    showRibbon: Boolean,
    modifier: Modifier = Modifier,
) {
    val uiPrefs = app.tossit.media.LocalUiPrefs.current
    var index by remember { mutableIntStateOf(start) }
    var heart by remember { mutableIntStateOf(0) }
    var showInfo by remember { mutableStateOf(false) }
    var cropping by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(false) }
    val item = items[index.coerceAtMost(items.lastIndex)]
    if (cropping) {
        CropScreen(item, onDone = { cropping = false }, modifier = modifier)
        return
    }
    val controlsVisible = !immersive || showControls
    HideChrome(!controlsVisible)
    var sound by remember(item.id) { mutableStateOf(false) }
    var zoomed by remember(item.id) { mutableStateOf(false) }
    var settled by remember { mutableIntStateOf(0) } // au premier ou dernier favori : retour en place
    val view = androidx.compose.ui.platform.LocalView.current
    val toggle = {
        if (uiPrefs.vibrations) view.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
        heart++
        onToggleFavorite(item)
    }
    val context = LocalContext.current
    LaunchedEffect(item.id) { prefetch(context, listOfNotNull(items.getOrNull(index + 1), items.getOrNull(index - 1))) }

    if (showInfo) InfoSheet(item, onDismiss = { showInfo = false })
    Column(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            SwipeableMedia(
                threshold = threshold,
                inverted = false,
                enabled = !zoomed,
                itemKey = item.id,
                settled = settled,
                flyAway = false,
                edgeTap = edgeTap,
                tilt = tilt,
                vertical = false,
                onAction = { action ->
                    index = index.coerceAtMost(items.lastIndex) // la liste a pu rétrécir (favori retiré)
                    when {
                        action == SwipeAction.NEXT && index < items.lastIndex -> index++
                        action == SwipeAction.PREVIOUS && index > 0 -> index--
                        else -> settled++
                    }
                },
                onDoubleTap = toggle,
                onCenterTap = { if (immersive) showControls = !showControls },
                modifier = Modifier.fillMaxSize(),
            ) { tapAt ->
                MediaView(
                    item = item,
                    soundOn = sound,
                    modifier = Modifier.fillMaxSize(),
                    onTap ={ x -> tapAt(x) || immersive.also { if (it) showControls = !showControls } },
                    onToggleSound = { sound = !sound },
                    onZoomChange = { zoomed = it },
                    showControls = controlsVisible,
                    minimalBar = immersive,
                    onSoundOn = { sound = true },
                    loop = !uiPrefs.endNext,
                    onEnded = { if (uiPrefs.endNext && index < items.lastIndex) index++ }, // réglage « à la fin : la suivante »
                )
            }
            if (showRibbon) FolderRibbon(item.relativePath, Modifier.align(Alignment.TopStart).padding(12.dp))
            HeartBurst(trigger = heart, favorite = !item.isFavorite)
        }
        if (controlsVisible) {
            ActionsBar(
                item = item,
                onShare = { onShare(item) },
                onCrop = { cropping = true },
                onInfo = { showInfo = true },
                onToggleFavorite = toggle,
                soundOn = sound,
                onToggleSound = { sound = !sound },
            )
        }
    }
}
