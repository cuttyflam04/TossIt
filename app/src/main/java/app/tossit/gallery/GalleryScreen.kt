package app.tossit.gallery

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import app.tossit.media.LocalUiPrefs
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.produceState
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

/** Chemin réservé de l'album Corbeille. */
private const val TRASH = "\u0000trash"
private const val TRASH_DAYS_MS = 30 * 86_400_000L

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
    val trashed by vm.trashed.collectAsStateWithLifecycle()
    val threshold by vm.threshold.collectAsStateWithLifecycle()
    val tilt by vm.tilt.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf<List<MediaItem>?>(null) } // suppression définitive à confirmer
    var openedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var album by rememberSaveable { mutableStateOf<String?>(null) } // album ouvert (ou RECENTS)
    var query by rememberSaveable { mutableStateOf<String?>(null) } // recherche ouverte (null = fermée)
    val searchGrid = rememberLazyGridState()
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
            is GalleryUndo.TrashMany -> context.resources.getQuantityString(R.plurals.trashed_many, u.entries.size, u.entries.size)
            is GalleryUndo.MoveMany -> context.resources.getQuantityString(R.plurals.moved_many, u.entries.size, u.entries.size, u.toName)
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
    val searching = query != null
    val inAlbum = !searching && view == GalleryView.ALBUMS && album != null
    // La liste affichée (et parcourue par le visionneur).
    val inTrash = inAlbum && album == TRASH
    // Recherche hors du fil de l'écran : index préparé une fois par liste, puis 150 ms après la dernière lettre.
    val searchIdx by produceState(emptyList<SearchEntry>(), list, hidden, searching) {
        value = if (list == null || !searching) emptyList()
        else withContext(Dispatchers.Default) { searchIndex(visiblePhotos(list, hidden), ZoneId.systemDefault()) }
    }
    val results by produceState(emptyList<MediaItem>(), searchIdx, query) {
        val q = query ?: return@produceState
        delay(150)
        value = withContext(Dispatchers.Default) { search(searchIdx, q) }
    }
    val shown: List<MediaItem> = remember(list, view, album, hidden, trashed, query, results) {
        when {
            list == null -> emptyList()
            query != null -> results
            view == GalleryView.PHOTOS -> visiblePhotos(list, hidden)
            album == RECENTS -> recents(list)
            album == TRASH -> trashed
            album != null -> albumItems(list, album!!)
            else -> emptyList()
        }
    }
    val byMonth = columns >= MONTH_COLUMNS
    val groups = remember(shown, byMonth, album, view) {
        val dateOf: (MediaItem) -> Long = when {
            album == RECENTS && inAlbum -> ({ it.dateAdded })
            album == TRASH && inAlbum -> ({ it.dateExpires - TRASH_DAYS_MS }) // jour où il a été jeté
            else -> ({ it.dateTaken })
        }
        groupMedia(shown, LocalDate.now(), ZoneId.systemDefault(), byMonth, dateOf)
    }
    val gridState = when {
        searching -> searchGrid
        inAlbum -> albumGrid
        else -> photosGrid
    }
    val opened = openedId

    // Sélection multiple : vide = mode normal. Effacée quand on change de vue ou d'album.
    var selected by remember { mutableStateOf(emptySet<Long>()) }
    var movingSelection by remember { mutableStateOf(false) }
    LaunchedEffect(view, album, searching) { selected = emptySet() }
    // Les médias disparus (corbeille ailleurs…) quittent la sélection.
    LaunchedEffect(shown) { if (selected.isNotEmpty()) selected = selected intersect shown.mapTo(HashSet()) { it.id } }
    val selecting = selected.isNotEmpty()
    val selectedItems = { shown.filter { it.id in selected } }

    // Un seul Retour, dans l'ordre : sélection, puis recherche, puis album (le visionneur a le sien).
    BackHandler(enabled = opened == null && (selecting || searching || inAlbum)) {
        when {
            selecting -> selected = emptySet()
            searching -> query = null
            else -> album = null
        }
    }
    // Liste vidée pendant la visite (dernier élément jeté, restauré…) : retour à la grille.
    LaunchedEffect(shown.isEmpty(), list != null) { if (list != null && shown.isEmpty()) openedId = null }

    confirmDelete?.let { targets ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            icon = { Icon(TossItIcons.Trash, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.delete_confirm_title)) },
            text = { Text(context.resources.getQuantityString(R.plurals.delete_confirm, targets.size, targets.size)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteForever(targets, launcher::run)
                    confirmDelete = null
                    selected = emptySet()
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (movingSelection) {
        val folders by vm.folders.collectAsStateWithLifecycle()
        val folderColumns by vm.folderColumns.collectAsStateWithLifecycle()
        app.tossit.random.FolderSheet(
            folders = folders,
            pinned = pinned,
            isVideo = selectedItems().any { it.isVideo },
            onTogglePin = { vm.togglePinned(it) },
            columns = folderColumns,
            onColumnsChange = { vm.setFolderColumns(it) },
            onPick = { path ->
                movingSelection = false
                vm.moveMany(selectedItems(), path, launcher::run)
                selected = emptySet()
            },
            onDismiss = { movingSelection = false },
        )
    }

    Box(modifier) {
        when {
            list == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            opened != null && shown.isNotEmpty() && inTrash -> TrashViewer(
                items = shown,
                startId = opened,
                threshold = threshold,
                tilt = tilt,
                onRestore = { vm.restore(listOf(it), launcher::run) },
                onDelete = { confirmDelete = listOf(it) },
                onClose = { openedId = null },
                modifier = Modifier.fillMaxSize(),
            )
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
                if (selecting) {
                    SelectionBar(
                        count = selected.size,
                        onClose = { selected = emptySet() },
                        onSelectAll = { selected = shown.mapTo(HashSet()) { it.id } },
                    )
                } else if (searching) {
                    SearchBar(query.orEmpty(), onChange = { query = it }, onClose = { query = null })
                } else if (inAlbum) {
                    val path = album!!
                    val virtual = path == RECENTS || path == TRASH
                    AlbumBar(
                        name = when (path) {
                            RECENTS -> stringResource(R.string.recents)
                            TRASH -> stringResource(R.string.trash_album)
                            else -> folderName(path)
                        },
                        count = shown.size,
                        hidden = !virtual && path in hidden,
                        onBack = { album = null },
                        onToggleHidden = if (virtual) null else ({ vm.toggleHidden(path) }),
                        onEmptyTrash = if (path == TRASH && shown.isNotEmpty()) ({ confirmDelete = shown }) else null,
                    )
                } else {
                    ViewSwitch(view, onChange = { vm.setView(it) }, onSearch = { query = "" })
                }
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    when {
                        searching && query.isNullOrBlank() -> Unit // rien tant qu'on n'a rien tapé
                        !searching && view == GalleryView.ALBUMS && album == null -> AlbumGrid(
                            all = list,
                            trashed = trashed,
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
                            stringResource(
                                when {
                                    searching -> R.string.no_results
                                    inTrash -> R.string.trash_empty_state
                                    else -> R.string.no_media
                                },
                            ),
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        )
                        else -> MediaGrid(
                            groups, columns, { vm.setColumns(it) }, gridState,
                            selected = selected,
                            onSelectionChange = { selected = it },
                            onOpen = { openedId = it },
                            showDaysLeft = inTrash,
                        )
                    }
                }
                if (selecting && inTrash) {
                    val items = selectedItems()
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        IconButton(onClick = {
                            vm.restore(items, launcher::run)
                            selected = emptySet()
                        }) { Icon(TossItIcons.Reset, stringResource(R.string.restore)) }
                        IconButton(onClick = { confirmDelete = items }) {
                            Icon(TossItIcons.Trash, stringResource(R.string.delete_forever), tint = MaterialTheme.colorScheme.error)
                        }
                    }
                } else if (selecting) {
                    val items = selectedItems()
                    val addFavorite = favoriteTarget(items)
                    SelectionActions(
                        addFavorite = addFavorite,
                        onShare = {
                            if (items.size > app.tossit.media.SHARE_MAX) {
                                android.widget.Toast.makeText(
                                    context, context.getString(R.string.share_too_many, app.tossit.media.SHARE_MAX), android.widget.Toast.LENGTH_LONG,
                                ).show()
                            } else {
                                app.tossit.media.shareMany(context, items)
                            }
                        },
                        onFavorite = { vm.favoriteMany(items, addFavorite, launcher::run) },
                        onMove = {
                            vm.loadFolders()
                            movingSelection = true
                        },
                        onTrash = {
                            vm.trashMany(items, launcher::run)
                            selected = emptySet()
                        },
                    )
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter)) { key(it) { SwipeableSnackbar(it) } }
    }
}

private fun folderName(path: String) = path.trimEnd('/').substringAfterLast('/')

/** Photos | Albums, même style que le filtre de Random ; la loupe ouvre la recherche. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ViewSwitch(view: GalleryView, onChange: (GalleryView) -> Unit, onSearch: () -> Unit) {
    val options = listOf(GalleryView.PHOTOS to R.string.gallery_photos, GalleryView.ALBUMS to R.string.gallery_albums)
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
            options.forEachIndexed { i, (v, label) ->
                SegmentedButton(
                    selected = view == v,
                    onClick = { onChange(v) },
                    shape = SegmentedButtonDefaults.itemShape(i, options.size),
                    icon = {},
                ) { Text(stringResource(label)) }
            }
        }
        IconButton(onClick = onSearch) { Icon(TossItIcons.Search, stringResource(R.string.search)) }
    }
}

/** Champ de recherche : retour, saisie (clavier ouvert d'emblée), effacer. */
@Composable
private fun SearchBar(query: String, onChange: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { Icon(TossItIcons.Back, stringResource(R.string.back)) }
        TextField(
            value = query,
            onValueChange = onChange,
            singleLine = true,
            placeholder = { Text(stringResource(R.string.search_hint)) },
            shape = RoundedCornerShape(50),
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            trailingIcon = if (query.isNotEmpty()) ({
                IconButton(onClick = { onChange("") }) { Icon(TossItIcons.Close, stringResource(R.string.clear)) }
            }) else null,
            modifier = Modifier.weight(1f).padding(end = 8.dp).focusRequester(focus),
        )
    }
}

/** Barre d'un album ouvert : retour, nom, nombre ; œil pour masquer/afficher l'album dans Photos. */
@Composable
private fun AlbumBar(
    name: String,
    count: Int,
    hidden: Boolean,
    onBack: () -> Unit,
    onToggleHidden: (() -> Unit)?,
    onEmptyTrash: (() -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(TossItIcons.Back, stringResource(R.string.back)) }
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(count.toString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onEmptyTrash != null) {
            TextButton(onClick = onEmptyTrash) {
                Text(stringResource(R.string.empty_trash), color = MaterialTheme.colorScheme.error)
            }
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

/** État d'un glissement de sélection : point de départ, sélection d'avant, cocher ou décocher. */
private class DragSession {
    var anchor = -1
    var base = emptySet<Long>()
    var adding = true
}

/**
 * Grille de médias groupés par jour (ou mois), avec leurs intitulés. Appui long : sélection ; glisser sans lever
 * coche toute la plage parcourue (la grille défile seule près des bords) ; en sélection, toucher coche/décoche.
 */
@Composable
private fun MediaGrid(
    groups: List<GalleryGroup>,
    columns: Int,
    onColumnsChange: (Int) -> Unit,
    state: LazyGridState,
    selected: Set<Long>,
    onSelectionChange: (Set<Long>) -> Unit,
    onOpen: (Long) -> Unit,
    showDaysLeft: Boolean = false, // corbeille : jours avant l'effacement sur chaque miniature
) {
    val selecting = selected.isNotEmpty()
    val ordered = remember(groups) { groups.flatMap { g -> g.items.map { it.id } } }
    val rank = remember(ordered) { ordered.withIndex().associate { (i, id) -> id to i } }
    val latestSelected by rememberUpdatedState(selected)
    // Lus à jour par le geste, qui ne redémarre pas quand la liste change (sinon une relecture coupait le glisser).
    val latestOrdered by rememberUpdatedState(ordered)
    val latestRank by rememberUpdatedState(rank)
    val latestOnChange by rememberUpdatedState(onSelectionChange)
    val haptics = LocalView.current
    val vibrations = LocalUiPrefs.current.vibrations
    val session = remember { DragSession() }
    var pointer by remember { mutableStateOf<Offset?>(null) } // doigt pendant un glissement de sélection
    val edge = with(LocalDensity.current) { 72.dp.toPx() }

    fun idAt(p: Offset): Long? = state.layoutInfo.visibleItemsInfo.firstOrNull {
        p.x >= it.offset.x && p.x < it.offset.x + it.size.width && p.y >= it.offset.y && p.y < it.offset.y + it.size.height
    }?.key as? Long

    fun extendTo(p: Offset) {
        val r = idAt(p)?.let { latestRank[it] } ?: return
        latestOnChange(dragSelect(session.base, latestOrdered, session.anchor, r, session.adding))
    }

    // Défilement automatique quand le doigt approche du haut ou du bas pendant un glissement.
    LaunchedEffect(pointer != null) {
        while (true) {
            val p = pointer ?: break
            val h = state.layoutInfo.viewportSize.height
            val dy = when {
                p.y < edge -> -(edge - p.y) / 3
                p.y > h - edge -> (p.y - (h - edge)) / 3
                else -> 0f
            }
            if (dy != 0f) {
                state.scrollBy(dy)
                extendTo(p)
            }
            delay(16)
        }
    }

    ZoomableGrid(
        columns = columns,
        onColumnsChange = onColumnsChange,
        state = state,
        maxColumns = 8,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { p ->
                        val id = idAt(p) ?: return@detectDragGesturesAfterLongPress
                        session.anchor = latestRank[id] ?: return@detectDragGesturesAfterLongPress
                        session.adding = id !in latestSelected
                        session.base = latestSelected
                        pointer = p
                        extendTo(p)
                        if (vibrations) haptics.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    },
                    onDragEnd = { pointer = null; session.anchor = -1 },
                    onDragCancel = { pointer = null; session.anchor = -1 },
                    onDrag = { change, _ ->
                        if (session.anchor < 0) return@detectDragGesturesAfterLongPress
                        change.consume()
                        pointer = change.position
                        extendTo(change.position)
                    },
                )
            },
    ) {
        groups.forEach { group ->
            item(key = group.key, span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                val ids = group.items.map { it.id }
                GroupHeader(
                    group.label,
                    checked = if (selecting) selected.containsAll(ids) else null,
                    onClick = { onSelectionChange(toggleGroup(selected, ids)) },
                )
            }
            items(group.items, key = { it.id }, contentType = { "media" }) { item ->
                val isSelected = item.id in selected
                val scale by animateFloatAsState(if (isSelected) 0.86f else 1f, label = "select_scale")
                Box(
                    Modifier
                        .graphicsLayer { scaleX = scale; scaleY = scale }
                        .clickable {
                            when {
                                !selecting -> onOpen(item.id)
                                isSelected -> onSelectionChange(selected - item.id)
                                else -> onSelectionChange(selected + item.id)
                            }
                        },
                ) {
                    MediaThumbnail(item)
                    if (showDaysLeft) DaysLeftPill(item, Modifier.align(Alignment.BottomStart).padding(4.dp))
                    if (selecting) SelectDot(isSelected, Modifier.align(Alignment.TopStart).padding(6.dp))
                }
            }
        }
    }
}

/** Corbeille : jours restants avant l'effacement automatique (« 12 j »), en pastille sombre. */
@Composable
internal fun DaysLeftPill(item: MediaItem, modifier: Modifier = Modifier) {
    val days = daysLeft(item.dateExpires, System.currentTimeMillis())
    Text(
        stringResource(R.string.days_left, days),
        color = Color.White,
        style = MaterialTheme.typography.labelSmall,
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** Rond de sélection : contour blanc, ou plein (couleur d'accent) avec une coche. */
@Composable
private fun SelectDot(checked: Boolean, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier
            .size(22.dp)
            .background(if (checked) accent else Color.Black.copy(alpha = 0.25f), CircleShape)
            .border(2.dp, if (checked) accent else Color.White, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(TossItIcons.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp))
    }
}

/** Barre du haut en sélection : fermer, nombre, tout sélectionner. */
@Composable
private fun SelectionBar(count: Int, onClose: () -> Unit, onSelectAll: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { Icon(TossItIcons.Close, stringResource(R.string.close_selection)) }
        Text(
            LocalContext.current.resources.getQuantityString(R.plurals.selected_count, count, count),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onSelectAll) { Text(stringResource(R.string.select_all)) }
    }
}

/** Barre du bas en sélection : mêmes boutons-icônes que la barre d'actions du visionneur. */
@Composable
private fun SelectionActions(addFavorite: Boolean, onShare: () -> Unit, onFavorite: () -> Unit, onMove: () -> Unit, onTrash: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        IconButton(onClick = onShare) { Icon(TossItIcons.Share, stringResource(R.string.share)) }
        IconButton(onClick = onFavorite) {
            if (addFavorite) Icon(TossItIcons.Heart, stringResource(R.string.add_favorite))
            else Icon(TossItIcons.HeartFilled, stringResource(R.string.remove_favorite), tint = MaterialTheme.colorScheme.primary)
        }
        IconButton(onClick = onMove) { Icon(TossItIcons.Folder, stringResource(R.string.move)) }
        IconButton(onClick = onTrash) { Icon(TossItIcons.Trash, stringResource(R.string.trash)) }
    }
}

/** Albums : Récents d'abord, puis les dossiers (épinglés en tête). Appui long : masquer / épingler. */
@Composable
private fun AlbumGrid(
    all: List<MediaItem>,
    trashed: List<MediaItem>,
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
        item(key = TRASH) {
            AlbumCard(
                stringResource(R.string.trash_album), trashed.size, trashed.firstOrNull(), hidden = false, pinned = false,
                placeholder = TossItIcons.Trash,
                onClick = { onOpen(TRASH) },
            )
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
    cover: MediaItem?,
    hidden: Boolean,
    pinned: Boolean,
    onClick: () -> Unit,
    placeholder: androidx.compose.ui.graphics.vector.ImageVector? = null, // album vide (corbeille)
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
            val tile = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .alpha(if (hidden) 0.4f else 1f)
            if (cover != null) {
                AsyncImage(model = thumbRequest(context, cover), contentDescription = null, contentScale = ContentScale.Crop, modifier = tile)
            } else {
                Box(tile, contentAlignment = Alignment.Center) {
                    placeholder?.let { Icon(it, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(36.dp)) }
                }
            }
            if (cover != null && placeholder != null) {
                // Corbeille non vide : son icône en pastille, pour la distinguer d'un dossier.
                Icon(
                    placeholder, null, tint = Color.White,
                    modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape).padding(4.dp).size(14.dp),
                )
            }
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

/**
 * Intitulé d'un jour ou d'un mois, dans la langue du téléphone. En sélection ([checked] non nul), un rond à droite
 * et un toucher coche/décoche tout le groupe.
 */
@Composable
private fun GroupHeader(label: GroupLabel, checked: Boolean? = null, onClick: () -> Unit = {}) {
    val locale = LocalConfiguration.current.locales[0]
    val text = when (label) {
        GroupLabel.Today -> stringResource(R.string.today)
        GroupLabel.Yesterday -> stringResource(R.string.yesterday)
        is GroupLabel.Day -> DateTimeFormatter.ofPattern(if (label.withYear) "EEEE d MMMM yyyy" else "EEEE d MMMM", locale).format(label.date)
        is GroupLabel.Month -> DateTimeFormatter.ofPattern("MMMM yyyy", locale).format(label.month)
    }.replaceFirstChar { it.titlecase(locale) }
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (checked != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 10.dp, end = 8.dp, top = 18.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (checked != null) SelectDot(checked, Modifier.size(20.dp))
    }
}
