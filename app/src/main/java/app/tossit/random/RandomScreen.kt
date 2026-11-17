package app.tossit.random

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tossit.R
import app.tossit.crop.CropScreen
import app.tossit.data.MediaFilter
import app.tossit.data.MediaItem
import app.tossit.data.MediaRequestLauncher
import app.tossit.data.NavMode
import app.tossit.media.ActionsBar
import app.tossit.media.FolderRibbon
import app.tossit.media.HeartBurst
import app.tossit.media.InfoSheet
import app.tossit.media.MediaThumbnail
import app.tossit.media.MediaView
import app.tossit.media.prefetch
import app.tossit.media.shareMedia
import app.tossit.ui.HideChrome
import app.tossit.ui.TossItIcons
import app.tossit.ui.ZoomableGrid
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun RandomScreen(launcher: MediaRequestLauncher, modifier: Modifier = Modifier, vm: RandomViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val prefs = app.tossit.media.LocalUiPrefs.current

    val undo = state.undo
    val undoText = stringResource(R.string.undo)
    LaunchedEffect(undo) {
        if (undo == null) return@LaunchedEffect
        val result = withTimeoutOrNull(state.undoSeconds * 1000L) {
            val text = when (undo) {
                is Undo.Trash -> context.getString(R.string.trashed)
                is Undo.Move -> context.getString(R.string.moved_to, undo.toName)
                is Undo.Crop -> context.getString(R.string.cropped)
            }
            snackbar.showSnackbar(text, actionLabel = undoText, duration = SnackbarDuration.Indefinite)
        }
        if (result == SnackbarResult.ActionPerformed) vm.undo(launcher::run) else vm.undoExpired(undo)
    }
    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        snackbar.showSnackbar(context.getString(message))
        vm.messageShown()
    }

    var cropping by remember { mutableStateOf<MediaItem?>(null) }
    cropping?.let { item ->
        DisposableEffect(Unit) {
            vm.editing = true
            onDispose { vm.editing = false }
        }
        Box(modifier) {
            CropScreen(
                item,
                onClose = { cropping = null },
                onSave = { fractions -> vm.crop(item, fractions, launcher::run) },
                modifier = Modifier.fillMaxSize(),
            )
            // Messages d'échec pendant le rognage, au-dessus de la barre de l'éditeur.
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp)) { key(it) { SwipeableSnackbar(it) } }
        }
        return
    }

    Box(modifier) {
        RandomContent(
            state = state,
            onToggleFolder = vm::toggleFolder,
            onSelectAll = vm::selectAll,
            onSelectNone = vm::selectNone,
            onSwipe = { action -> state.current?.let { vm.onSwipe(action, it.id, launcher::run) } },
            onReshuffle = vm::reshuffle,
            onPickFolder = { vm.move(it, launcher::run) },
            onCancelMove = vm::cancelMove,
            // Ignoré pendant une opération (envol, corbeille…) : il viserait le média suivant.
            onToggleFavorite = {
                if (!state.busy) state.current?.let {
                    if (prefs.vibrations) view.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
                    vm.toggleFavorite(it.id, launcher::run)
                }
            },
            onShare = { shareMedia(context, it) },
            onCrop = { cropping = it },
            onToggleGrid = { vm.setGridMode(!state.gridMode) },
            onColumnsChange = vm::setGridColumns,
            onOpenFromGrid = vm::openFromGrid,
            onFolderColumnsChange = vm::setFolderColumns,
            onFilterChange = vm::setFilter,
            onTogglePin = vm::togglePinned,
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter)) { key(it) { SwipeableSnackbar(it) } }
    }
}

/** Un message qu'on écarte d'un glissement, vers la gauche ou la droite (l'annulation n'est alors pas faite). */
@Composable
fun SwipeableSnackbar(data: SnackbarData) {
    val swipe = rememberSwipeToDismissBoxState()
    LaunchedEffect(swipe.currentValue) {
        if (swipe.currentValue != SwipeToDismissBoxValue.Settled) data.dismiss()
    }
    SwipeToDismissBox(swipe, backgroundContent = {}) { Snackbar(data) }
}

@Composable
fun RandomContent(
    state: RandomUiState,
    onToggleFolder: (String) -> Unit,
    onSelectAll: () -> Unit,
    onSelectNone: () -> Unit,
    onSwipe: (SwipeAction) -> Unit,
    onReshuffle: () -> Unit,
    onPickFolder: (String) -> Unit,
    onCancelMove: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShare: (MediaItem) -> Unit,
    onCrop: (MediaItem) -> Unit,
    onToggleGrid: () -> Unit,
    onColumnsChange: (Int) -> Unit,
    onOpenFromGrid: (Long) -> Unit,
    onFolderColumnsChange: (Int) -> Unit,
    onFilterChange: (MediaFilter) -> Unit,
    onTogglePin: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val endNext = app.tossit.media.LocalUiPrefs.current.endNext
    val current = state.current
    var showInfo by remember { mutableStateOf(false) }
    var choosingFolders by rememberSaveable { mutableStateOf(false) }
    if (choosingFolders) {
        FolderSelector(
            folders = state.folders,
            selected = state.selected,
            columns = state.folderColumns,
            onColumnsChange = onFolderColumnsChange,
            onToggle = onToggleFolder,
            onSelectAll = onSelectAll,
            onSelectNone = onSelectNone,
            pinned = state.pinned,
            onTogglePin = onTogglePin,
            onDone = { choosingFolders = false },
            modifier = modifier,
        )
        return
    }
    if (state.picking && current != null) {
        FolderSheet(
            folders = state.folders.filter { it.relativePath != current.relativePath },
            pinned = state.pinned.filter { it != current.relativePath },
            isVideo = current.isVideo,
            onTogglePin = onTogglePin,
            columns = state.folderColumns,
            onColumnsChange = onFolderColumnsChange,
            onPick = onPickFolder,
            onDismiss = onCancelMove,
        )
    }
    if (showInfo && current != null) InfoSheet(current, onDismiss = { showInfo = false })

    // Mode immersif : sur un média seul, l'interface se masque ; un toucher au centre l'affiche ou la masque.
    val immersive = state.immersive && !state.gridMode && current != null
    var showControls by remember { mutableStateOf(false) }
    val controlsVisible = !immersive || showControls
    HideChrome(!controlsVisible)
    var sound by remember(current?.id, state.soundOn) { mutableStateOf(state.soundOn) }
    var zoomed by remember(current?.id) { mutableStateOf(false) } // image zoomée : swipes de tri suspendus
    // Pré-charge les médias suivants : après un swipe, le prochain s'affiche sans temps blanc.
    val context = LocalContext.current
    LaunchedEffect(current?.id) { prefetch(context, state.upcoming.drop(1).take(3)) }

    Column(modifier.fillMaxSize()) {
        if (controlsVisible) TopControls(state, onOpenFolders = { choosingFolders = true }, onFilterChange, onToggleGrid)
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            when {
                state.loading -> CircularProgressIndicator()
                current == null -> EmptyDeck(noSelection = state.selected.isEmpty(), onReshuffle = onReshuffle)
                state.gridMode -> ZoomableGrid(columns = state.gridColumns, onColumnsChange = onColumnsChange) {
                    items(state.upcoming, key = { it.id }) { item ->
                        MediaThumbnail(item, Modifier.clickable { onOpenFromGrid(item.id) })
                    }
                }
                else -> SwipeableMedia(
                    threshold = state.swipeThreshold,
                    inverted = state.invertGestures,
                    enabled = !state.busy && !zoomed,
                    itemKey = current.id,
                    settled = state.settled,
                    flyAway = state.flying,
                    edgeTap = state.navMode == NavMode.EDGE_TAP,
                    tilt = state.tiltSwipe,
                    onAction = onSwipe,
                    onDoubleTap = onToggleFavorite,
                    onCenterTap = { if (immersive) showControls = !showControls },
                    modifier = Modifier.fillMaxSize(),
                ) { tapAt ->
                    MediaView(
                        item = current,
                        soundOn = sound,
                        modifier = Modifier.fillMaxSize(),
                        onTap = { x ->
                            tapAt(x) || immersive.also { if (it) showControls = !showControls }
                        },
                        onToggleSound = { sound = !sound },
                        onZoomChange = { zoomed = it },
                        showControls = controlsVisible,
                        minimalBar = immersive,
                        onSoundOn = { sound = true },
                        loop = !endNext,
                        onEnded = { if (endNext) onSwipe(SwipeAction.NEXT) }, // réglage « à la fin : la suivante »
                    )
                }
            }
            if (state.showFolderRibbon && current != null && !state.gridMode) {
                FolderRibbon(current.relativePath, Modifier.align(Alignment.TopStart).padding(12.dp))
            }
            HeartBurst(trigger = state.heart, favorite = current?.isFavorite == true)
        }
        if (current != null && !state.gridMode && controlsVisible) {
            ActionsBar(
                item = current,
                onShare = { onShare(current) },
                onCrop = { onCrop(current) },
                onInfo = { showInfo = true },
                onToggleFavorite = onToggleFavorite,
                soundOn = sound,
                onToggleSound = { sound = !sound },
            )
        }
    }
}

/** Dossiers, filtre de type (Tout · Photos · Vidéos) et bascule grille / un par un. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopControls(
    state: RandomUiState,
    onOpenFolders: () -> Unit,
    onFilterChange: (MediaFilter) -> Unit,
    onToggleGrid: () -> Unit,
) {
    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = onOpenFolders, contentPadding = PaddingValues(horizontal = 14.dp)) {
            Icon(TossItIcons.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.folders_count, state.selected.size))
        }
        Spacer(Modifier.size(8.dp))
        val filters = listOf(
            Triple(MediaFilter.ALL, TossItIcons.All, R.string.filter_all),
            Triple(MediaFilter.PHOTOS, TossItIcons.Photo, R.string.filter_photos),
            Triple(MediaFilter.VIDEOS, TossItIcons.Video, R.string.filter_videos),
        )
        SingleChoiceSegmentedButtonRow {
            filters.forEachIndexed { i, (filter, icon, label) ->
                SegmentedButton(
                    selected = state.filter == filter,
                    onClick = { onFilterChange(filter) },
                    shape = SegmentedButtonDefaults.itemShape(i, filters.size),
                    icon = {},
                ) { Icon(icon, contentDescription = stringResource(label), modifier = Modifier.size(18.dp)) }
            }
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onToggleGrid) {
            Icon(
                if (state.gridMode) TossItIcons.Single else TossItIcons.Grid,
                contentDescription = stringResource(if (state.gridMode) R.string.show_single else R.string.show_grid),
            )
        }
    }
}

@Composable
private fun EmptyDeck(noSelection: Boolean, onReshuffle: () -> Unit) {
    Column(
        Modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (noSelection) {
            Text(
                stringResource(R.string.choose_folders_hint),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
        } else {
            Text(stringResource(R.string.all_seen), style = MaterialTheme.typography.headlineMedium)
            Button(onClick = onReshuffle) { Text(stringResource(R.string.reshuffle)) }
            Text(
                stringResource(R.string.change_folders_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
