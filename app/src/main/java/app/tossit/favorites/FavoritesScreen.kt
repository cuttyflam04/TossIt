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
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.key
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.async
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

    val undoSeconds: StateFlow<Int> = settings.undoSeconds.stateIn(viewModelScope, SharingStarted.Eagerly, 5)

    /** Dernier rognage annulable : original à la corbeille, version rognée, rang dans la liste. */
    data class CropUndo(val original: MediaItem, val crop: MediaItem, val index: Int)
    private val _cropUndo = MutableStateFlow<CropUndo?>(null)
    val cropUndo: StateFlow<CropUndo?> = _cropUndo.asStateFlow()
    private val _message = MutableStateFlow<Int?>(null)
    val message: StateFlow<Int?> = _message.asStateFlow()
    private var lastOrder: app.tossit.data.FavoritesOrder? = null

    private suspend fun refresh() {
        val all = repo.favorites()
        val order = settings.favoritesOrder.first()
        val previous = _items.value
        _items.value = when (order) {
            app.tossit.data.FavoritesOrder.RECENT -> all.sortedByDescending { it.dateTaken }
            app.tossit.data.FavoritesOrder.OLDEST -> all.sortedBy { it.dateTaken }
            // Mélangé une fois ; ensuite chacun garde son rang (un rognage ne déplace pas la photo).
            app.tossit.data.FavoritesOrder.RANDOM ->
                if (previous == null || lastOrder != order) all.shuffled() else keepOrder(previous, all) { it.id }
        }
        lastOrder = order
    }

    /** Met [item] au rang [index] de la liste, à la place de [replaced]. */
    private fun putAt(index: Int, item: MediaItem, replaced: MediaItem) {
        val rest = _items.value.orEmpty().filterNot { it.id == item.id || it.id == replaced.id }
        _items.value = rest.toMutableList().apply { add(index.coerceIn(0, size), item) }
    }

    /** Rogne [item] (au rang [index] du visionneur) : la version rognée prend sa place. true si remplacée. */
    // viewModelScope : l'enregistrement va jusqu'au bout même si l'écran part entre-temps (Retour, rotation…).
    suspend fun crop(item: MediaItem, index: Int, fractions: FloatArray, run: RequestRunner): Boolean = viewModelScope.async {
        when (val result = repo.cropItem(item, fractions, run)) {
            is app.tossit.crop.CropResult.Done -> {
                putAt(index, result.crop, item)
                _cropUndo.value = CropUndo(item, result.crop, index)
                true
            }
            app.tossit.crop.CropResult.NotAllowed -> false.also { _message.value = R.string.crop_not_allowed }
            app.tossit.crop.CropResult.Failed -> false.also { _message.value = R.string.crop_failed }
        }
    }.await()

    fun undoCrop(run: RequestRunner) {
        val undo = _cropUndo.value ?: return
        _cropUndo.value = null
        viewModelScope.launch {
            if (repo.undoCrop(undo.original, undo.crop, run)) {
                putAt(undo.index, undo.original, undo.crop)
            } else {
                _message.value = R.string.restore_failed
            }
        }
    }

    fun cropUndoExpired() {
        _cropUndo.value = null
    }

    fun messageShown() {
        _message.value = null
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

    // « Rognée · Annuler », et messages d'échec du rognage.
    val snackbar = remember { SnackbarHostState() }
    val cropUndo by vm.cropUndo.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val undoSeconds by vm.undoSeconds.collectAsStateWithLifecycle()
    val undoText = stringResource(R.string.undo)
    LaunchedEffect(cropUndo) {
        if (cropUndo == null) return@LaunchedEffect
        val result = withTimeoutOrNull(undoSeconds * 1000L) {
            snackbar.showSnackbar(context.getString(R.string.cropped), actionLabel = undoText, duration = SnackbarDuration.Indefinite)
        }
        if (result == SnackbarResult.ActionPerformed) vm.undoCrop(launcher::run) else vm.cropUndoExpired()
    }
    LaunchedEffect(message) {
        val m = message ?: return@LaunchedEffect
        snackbar.showSnackbar(context.getString(m))
        vm.messageShown()
    }

    val index = opened
    Box(modifier) { when {
        list == null -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        index != null && list.isNotEmpty() -> {
            BackHandler { opened = null }
            FullscreenViewer(
                items = list,
                start = index.coerceAtMost(list.lastIndex),
                onShare = { shareMedia(context, it) },
                onToggleFavorite = { vm.toggleFavorite(it, launcher::run) },
                onCropSave = { item, i, fractions -> vm.crop(item, i, fractions, launcher::run) },
                immersive = immersive,
                tilt = tilt,
                edgeTap = navMode == NavMode.EDGE_TAP,
                threshold = threshold,
                showRibbon = showRibbon,
                modifier = Modifier.fillMaxSize(),
            )
        }
        list.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.no_favorites), textAlign = TextAlign.Center)
        }
        else -> ZoomableGrid(columns = columns, onColumnsChange = vm::setColumns, modifier = Modifier.fillMaxSize()) {
            itemsIndexed(list, key = { _, item -> item.id }) { i, item ->
                MediaThumbnail(item, Modifier.clickable { opened = i })
            }
        }
    }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp)) {
            key(it) { app.tossit.random.SwipeableSnackbar(it) }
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
    onCropSave: suspend (item: MediaItem, index: Int, fractions: FloatArray) -> Boolean,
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
    // Photo et rang fixés à l'ouverture de l'éditeur : la liste change pendant l'enregistrement (corbeille).
    var cropping by remember { mutableStateOf<Pair<MediaItem, Int>?>(null) }
    var showControls by remember { mutableStateOf(false) }
    val item = items[index.coerceAtMost(items.lastIndex)]
    cropping?.let { (target, at) ->
        CropScreen(
            target,
            onClose = { cropping = null },
            onSave = { fractions -> onCropSave(target, at, fractions) },
            modifier = modifier,
        )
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
                onCrop = { cropping = item to index.coerceAtMost(items.lastIndex) },
                onInfo = { showInfo = true },
                onToggleFavorite = toggle,
                soundOn = sound,
                onToggleSound = { sound = !sound },
            )
        }
    }
}
