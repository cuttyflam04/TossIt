package app.tossit.gallery

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tossit.R
import app.tossit.data.GalleryView
import app.tossit.data.MediaItem
import app.tossit.data.MediaRequestLauncher
import app.tossit.media.MediaThumbnail
import app.tossit.media.thumbRequest
import app.tossit.random.SwipeableSnackbar
import app.tossit.ui.TossItIcons
import app.tossit.ui.ZoomableGrid
import coil3.compose.AsyncImage
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.withTimeoutOrNull

/** À partir de ce nombre de colonnes, la grille se range par mois plutôt que par jour. */
private const val MONTH_COLUMNS = 7

/** Chemin réservé de l'album Récents (aucun dossier réel ne commence par un caractère nul). */
private const val RECENTS = "\u0000recents"

/** Onglet Galerie : Photos (tout, par date) ou Albums (dossiers, Récents en tête) ; toucher un média ouvre le visionneur. */
@Composable
fun GalleryScreen(launcher: MediaRequestLauncher, modifier: Modifier = Modifier, vm: GalleryViewModel = viewModel()) {
    val all by vm.items.collectAsStateWithLifecycle()
    val columns by vm.columns.collectAsStateWithLifecycle()
    val albumColumns by vm.albumColumns.collectAsStateWithLifecycle()
    val hidden by vm.hidden.collectAsStateWithLifecycle()
    val pinned by vm.pinned.collectAsStateWithLifecycle()
    val view by vm.view.collectAsStateWithLifecycle()
    val undo by vm.undo.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val undoSeconds by vm.undoSeconds.collectAsStateWithLifecycle()
    var openedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var album by rememberSaveable { mutableStateOf<String?>(null) } // album ouvert (ou RECENTS)
    // États de défilement gardés pendant le visionneur ou un album ouvert : retour au même endroit.
    val photosGrid = rememberLazyGridState()
    val albumsGrid = rememberLazyGridState()
    val albumGrid = key(album) { rememberLazyGridState() }
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    val undoText = stringResource(R.string.undo)
    LaunchedEffect(undo) {
        val u = undo ?: return@LaunchedEffect
        val text = when (u) {
            is GalleryUndo.Trash -> context.getString(R.string.trashed)
            is GalleryUndo.Move -> context.getString(R.string.moved_to, u.toName)
            is GalleryUndo.Crop -> context.getString(R.string.cropped)
        }
        val result = withTimeoutOrNull(undoSeconds * 1000L) {
            snackbar.showSnackbar(text, actionLabel = undoText, duration = SnackbarDuration.Indefinite)
        }
        if (result == SnackbarResult.ActionPerformed) vm.undo(launcher::run) else vm.undoExpired(u)
    }
    LaunchedEffect(message) {
        val m = message ?: return@LaunchedEffect
        snackbar.showSnackbar(context.getString(m))
        vm.messageShown()
    }

    val list = all
    val inAlbum = view == GalleryView.ALBUMS && album != null
    // La liste affichée (et parcourue par le visionneur).
    val shown: List<MediaItem> = remember(list, view, album, hidden) {
        when {
            list == null -> emptyList()
            view == GalleryView.PHOTOS -> visiblePhotos(list, hidden)
            album == RECENTS -> recents(list)
            album != null -> albumItems(list, album!!)
            else -> emptyList()
        }
    }
    val byMonth = columns >= MONTH_COLUMNS
    val groups = remember(shown, byMonth, album, view) {
        val dateOf: (MediaItem) -> Long = if (album == RECENTS && inAlbum) ({ it.dateAdded }) else ({ it.dateTaken })
        groupMedia(shown, LocalDate.now(), ZoneId.systemDefault(), byMonth, dateOf)
    }
    val gridState = if (inAlbum) albumGrid else photosGrid
    val opened = openedId

    if (inAlbum && opened == null) BackHandler { album = null }

    Box(modifier) {
        when {
            list == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            opened != null && shown.isNotEmpty() -> GalleryViewer(
                items = shown,
                startId = opened,
                vm = vm,
                launcher = launcher,
                onClose = { lastId ->
                    openedId = null
                    val target = gridIndexOf(groups, lastId)
                    if (target >= 0 && gridState.layoutInfo.visibleItemsInfo.none { it.index == target }) {
                        gridState.requestScrollToItem(target)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            else -> Column(Modifier.fillMaxSize()) {
                if (inAlbum) {
                    val path = album!!
                    AlbumBar(
                        name = if (path == RECENTS) stringResource(R.string.recents) else folderName(path),
                        count = shown.size,
                        hidden = path != RECENTS && path in hidden,
                        onBack = { album = null },
                        onToggleHidden = if (path == RECENTS) null else ({ vm.toggleHidden(path) }),
                    )
                } else {
                    ViewSwitch(view, onChange = { vm.setView(it) })
                }
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    when {
                        view == GalleryView.ALBUMS && album == null -> AlbumGrid(
                            all = list,
                            pinned = pinned,
                            hidden = hidden,
                            columns = albumColumns,
                            onColumnsChange = { vm.setAlbumColumns(it) },
                            state = albumsGrid,
                            onOpen = { album = it },
                            onToggleHidden = { vm.toggleHidden(it) },
                            onTogglePinned = { vm.togglePinned(it) },
                        )
                        shown.isEmpty() -> Text(
                            stringResource(R.string.no_media),
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        )
                        else -> MediaGrid(groups, columns, { vm.setColumns(it) }, gridState, onOpen = { openedId = it })
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter)) { key(it) { SwipeableSnackbar(it) } }
    }
}

private fun folderName(path: String) = path.trimEnd('/').substringAfterLast('/')

/** Photos | Albums, même style que le filtre de Random. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ViewSwitch(view: GalleryView, onChange: (GalleryView) -> Unit) {
    val options = listOf(GalleryView.PHOTOS to R.string.gallery_photos, GalleryView.ALBUMS to R.string.gallery_albums)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        options.forEachIndexed { i, (v, label) ->
            SegmentedButton(
                selected = view == v,
                onClick = { onChange(v) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                icon = {},
            ) { Text(stringResource(label)) }
        }
    }
}

/** Barre d'un album ouvert : retour, nom, nombre ; œil pour masquer/afficher l'album dans Photos. */
@Composable
private fun AlbumBar(name: String, count: Int, hidden: Boolean, onBack: () -> Unit, onToggleHidden: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(TossItIcons.Back, stringResource(R.string.back)) }
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(count.toString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onToggleHidden != null) {
            IconButton(onClick = onToggleHidden) {
                Icon(
                    if (hidden) TossItIcons.Hidden else TossItIcons.Eye,
                    stringResource(if (hidden) R.string.show_in_photos else R.string.hide_from_photos),
                    tint = if (hidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/** Grille de médias groupés par jour (ou mois), avec leurs intitulés. */
@Composable
private fun MediaGrid(groups: List<GalleryGroup>, columns: Int, onColumnsChange: (Int) -> Unit, state: LazyGridState, onOpen: (Long) -> Unit) {
    ZoomableGrid(columns = columns, onColumnsChange = onColumnsChange, state = state, maxColumns = 8, modifier = Modifier.fillMaxSize()) {
        groups.forEach { group ->
            item(key = group.key, span = { GridItemSpan(maxLineSpan) }, contentType = "header") { GroupHeader(group.label) }
            items(group.items, key = { it.id }, contentType = { "media" }) { item ->
                MediaThumbnail(item, Modifier.clickable { onOpen(item.id) })
            }
        }
    }
}

/** Albums : Récents d'abord, puis les dossiers (épinglés en tête). Appui long : masquer / épingler. */
@Composable
private fun AlbumGrid(
    all: List<MediaItem>,
    pinned: List<String>,
    hidden: Set<String>,
    columns: Int,
    onColumnsChange: (Int) -> Unit,
    state: LazyGridState,
    onOpen: (String) -> Unit,
    onToggleHidden: (String) -> Unit,
    onTogglePinned: (String) -> Unit,
) {
    val list = remember(all, pinned, hidden) { albums(all, pinned, hidden) }
    val recent = remember(all) { recents(all) }
    ZoomableGrid(columns = columns, onColumnsChange = onColumnsChange, state = state, minColumns = 2, maxColumns = 4, modifier = Modifier.fillMaxSize()) {
        recent.firstOrNull()?.let { cover ->
            item(key = RECENTS) {
                AlbumCard(stringResource(R.string.recents), recent.size, cover, hidden = false, pinned = false, onClick = { onOpen(RECENTS) })
            }
        }
        items(list, key = { it.path }) { a ->
            AlbumCard(
                a.name, a.count, a.cover, a.hidden, pinned = a.path in pinned,
                onClick = { onOpen(a.path) },
                onToggleHidden = { onToggleHidden(a.path) },
                onTogglePinned = { onTogglePinned(a.path) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumCard(
    name: String,
    count: Int,
    cover: MediaItem,
    hidden: Boolean,
    pinned: Boolean,
    onClick: () -> Unit,
    onToggleHidden: (() -> Unit)? = null,
    onTogglePinned: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    Column(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = if (onToggleHidden != null) ({ menu = true }) else null)
            .padding(6.dp),
    ) {
        Box {
            AsyncImage(
                model = thumbRequest(context, cover),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .alpha(if (hidden) 0.4f else 1f),
            )
            if (hidden || pinned) {
                Icon(
                    if (hidden) TossItIcons.Hidden else TossItIcons.Pin,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                        .padding(4.dp)
                        .size(14.dp),
                )
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                onToggleHidden?.let {
                    DropdownMenuItem(
                        text = { Text(stringResource(if (hidden) R.string.show_in_photos else R.string.hide_from_photos)) },
                        leadingIcon = { Icon(if (hidden) TossItIcons.Eye else TossItIcons.Hidden, null) },
                        onClick = { menu = false; it() },
                    )
                }
                onTogglePinned?.let {
                    DropdownMenuItem(
                        text = { Text(stringResource(if (pinned) R.string.album_unpin else R.string.album_pin)) },
                        leadingIcon = { Icon(TossItIcons.Pin, null) },
                        onClick = { menu = false; it() },
                    )
                }
            }
        }
        Spacer(Modifier.size(6.dp))
        Text(
            name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (hidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
        Text(count.toString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Rang dans la grille (intitulés compris) du média [id], -1 s'il n'y est plus. */
private fun gridIndexOf(groups: List<GalleryGroup>, id: Long): Int {
    var index = 0
    for (g in groups) {
        index++ // intitulé
        val i = g.items.indexOfFirst { it.id == id }
        if (i >= 0) return index + i
        index += g.items.size
    }
    return -1
}

/** Intitulé d'un jour ou d'un mois, dans la langue du téléphone. */
@Composable
private fun GroupHeader(label: GroupLabel) {
    val locale = LocalConfiguration.current.locales[0]
    val text = when (label) {
        GroupLabel.Today -> stringResource(R.string.today)
        GroupLabel.Yesterday -> stringResource(R.string.yesterday)
        is GroupLabel.Day -> DateTimeFormatter.ofPattern(if (label.withYear) "EEEE d MMMM yyyy" else "EEEE d MMMM", locale).format(label.date)
        is GroupLabel.Month -> DateTimeFormatter.ofPattern("MMMM yyyy", locale).format(label.month)
    }.replaceFirstChar { it.titlecase(locale) }
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = 10.dp, top = 18.dp, bottom = 6.dp),
    )
}
