package app.tossit.gallery

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tossit.crop.CropScreen
import app.tossit.data.MediaItem
import app.tossit.data.MediaRequestLauncher
import app.tossit.data.NavMode
import app.tossit.media.ActionsBar
import app.tossit.media.FolderRibbon
import app.tossit.media.HeartBurst
import app.tossit.media.InfoSheet
import app.tossit.media.LocalUiPrefs
import app.tossit.media.MediaView
import app.tossit.media.prefetch
import app.tossit.media.shareMedia
import app.tossit.random.FolderSheet
import app.tossit.random.SwipeAction
import app.tossit.random.SwipeableMedia
import app.tossit.ui.HideChrome
import kotlinx.coroutines.launch

/**
 * Visionneur de la galerie, façon Random : gauche/droite dans l'ordre de la galerie, haut/bas = corbeille ou
 * déplacer (selon l'inversion réglée), barre d'actions, gestes vidéo, rognage. [onClose] reçoit le dernier média vu.
 */
@Composable
fun GalleryViewer(
    items: List<MediaItem>,
    startId: Long,
    vm: GalleryViewModel,
    launcher: MediaRequestLauncher,
    onClose: (lastId: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val prefs = LocalUiPrefs.current
    val threshold by vm.threshold.collectAsStateWithLifecycle()
    val inverted by vm.inverted.collectAsStateWithLifecycle()
    val navMode by vm.navMode.collectAsStateWithLifecycle()
    val tilt by vm.tilt.collectAsStateWithLifecycle()
    val immersive by vm.immersive.collectAsStateWithLifecycle()
    val showRibbon by vm.showRibbon.collectAsStateWithLifecycle()
    val soundDefault by vm.soundOn.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val pinned by vm.pinned.collectAsStateWithLifecycle()
    val folderColumns by vm.folderColumns.collectAsStateWithLifecycle()

    // Le visionneur suit un média, pas un rang : une capture qui arrive en tête de liste ne le fait pas sauter.
    // Si le média n'est plus là (corbeille, déplacé hors de l'album…), on montre celui qui a pris son rang.
    var currentId by rememberSaveable { mutableLongStateOf(startId) }
    var lastIndex by rememberSaveable { mutableIntStateOf(0) }
    val found = items.indexOfFirst { it.id == currentId }
    val index = if (found >= 0) found else lastIndex.coerceIn(0, items.lastIndex)
    val item = items[index]
    SideEffect {
        lastIndex = index
        currentId = item.id
    }
    fun goTo(i: Int) {
        currentId = items[i].id
    }
    var settled by remember { mutableIntStateOf(0) }
    var heart by remember { mutableIntStateOf(0) }
    var showInfo by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var cropping by remember { mutableStateOf<MediaItem?>(null) }
    var showControls by remember { mutableStateOf(false) }
    var zoomed by remember(item.id) { mutableStateOf(false) }
    var sound by remember(item.id, soundDefault) { mutableStateOf(soundDefault) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val view = LocalView.current
    val run = launcher::run

    BackHandler { onClose(item.id) }
    LaunchedEffect(item.id) { prefetch(context, listOfNotNull(items.getOrNull(index + 1), items.getOrNull(index - 1))) }

    cropping?.let { target ->
        CropScreen(
            target,
            onClose = { cropping = null },
            // Le visionneur suit la version rognée (elle remplace l'original).
            onSave = { fractions -> vm.crop(target, fractions, run)?.also { currentId = it.id } != null },
            modifier = modifier,
        )
        return
    }
    if (showInfo) InfoSheet(item, onDismiss = { showInfo = false })
    if (picking) {
        FolderSheet(
            folders = folders.filter { it.relativePath != item.relativePath },
            pinned = pinned.filter { it != item.relativePath },
            isVideo = item.isVideo,
            onTogglePin = { vm.togglePinned(it) },
            columns = folderColumns,
            onColumnsChange = { vm.setFolderColumns(it) },
            onPick = { path ->
                picking = false
                scope.launch {
                    vm.move(item, path, run).join()
                    settled++
                }
            },
            onDismiss = {
                picking = false
                settled++
            },
        )
    }

    val controlsVisible = !immersive || showControls
    HideChrome(!controlsVisible)
    val toggleFavorite: () -> Unit = {
        if (prefs.vibrations) view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        heart++
        vm.toggleFavorite(item, run)
    }

    Column(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            SwipeableMedia(
                threshold = threshold,
                inverted = inverted,
                enabled = !zoomed && !picking,
                itemKey = item.id,
                settled = settled,
                flyAway = false,
                edgeTap = navMode == NavMode.EDGE_TAP,
                tilt = tilt,
                onAction = { action ->
                    when (action) {
                        SwipeAction.NEXT -> if (index < items.lastIndex) goTo(index + 1) else settled++
                        SwipeAction.PREVIOUS -> if (index > 0) goTo(index - 1) else settled++
                        SwipeAction.TRASH -> scope.launch {
                            vm.trash(item, run).join()
                            settled++
                        }
                        SwipeAction.MOVE -> {
                            vm.loadFolders()
                            picking = true
                        }
                    }
                },
                onDoubleTap = toggleFavorite,
                onCenterTap = { if (immersive) showControls = !showControls },
                modifier = Modifier.fillMaxSize(),
            ) { tapAt ->
                MediaView(
                    item = item,
                    soundOn = sound,
                    modifier = Modifier.fillMaxSize(),
                    onTap = { x -> tapAt(x) || immersive.also { if (it) showControls = !showControls } },
                    onToggleSound = { sound = !sound },
                    onZoomChange = { zoomed = it },
                    showControls = controlsVisible,
                    minimalBar = immersive,
                    onSoundOn = { sound = true },
                    loop = !prefs.endNext,
                    onEnded = { if (prefs.endNext && index < items.lastIndex) goTo(index + 1) },
                )
            }
            if (showRibbon) FolderRibbon(item.relativePath, Modifier.align(Alignment.TopStart).padding(12.dp))
            HeartBurst(trigger = heart, favorite = !item.isFavorite)
        }
        if (controlsVisible) {
            ActionsBar(
                item = item,
                onShare = { shareMedia(context, item) },
                onCrop = { cropping = item },
                onInfo = { showInfo = true },
                onToggleFavorite = toggleFavorite,
                soundOn = sound,
                onToggleSound = { sound = !sound },
            )
        }
    }
}
