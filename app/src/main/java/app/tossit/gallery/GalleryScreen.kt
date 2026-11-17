package app.tossit.gallery

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tossit.R
import app.tossit.data.MediaRequestLauncher
import app.tossit.media.MediaThumbnail
import app.tossit.random.SwipeableSnackbar
import app.tossit.ui.ZoomableGrid
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.withTimeoutOrNull

/** À partir de ce nombre de colonnes, la grille se range par mois plutôt que par jour. */
private const val MONTH_COLUMNS = 7

/** Onglet Galerie : tout le téléphone par date ; toucher une miniature ouvre le visionneur. */
@Composable
fun GalleryScreen(launcher: MediaRequestLauncher, modifier: Modifier = Modifier, vm: GalleryViewModel = viewModel()) {
    val items by vm.items.collectAsStateWithLifecycle()
    val columns by vm.columns.collectAsStateWithLifecycle()
    val undo by vm.undo.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val undoSeconds by vm.undoSeconds.collectAsStateWithLifecycle()
    var openedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val gridState = rememberLazyGridState() // gardé pendant que le visionneur est ouvert : retour au même endroit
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

    val list = items
    val byMonth = columns >= MONTH_COLUMNS
    val groups = remember(list, byMonth) {
        list?.let { groupMedia(it, LocalDate.now(), ZoneId.systemDefault(), byMonth) }.orEmpty()
    }
    val opened = openedId

    Box(modifier) {
        when {
            list == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            opened != null && list.isNotEmpty() -> GalleryViewer(
                items = list,
                startId = opened,
                vm = vm,
                launcher = launcher,
                onClose = { lastId ->
                    openedId = null
                    // La grille garde le média regardé en vue (il a pu changer pendant la visite).
                    val target = gridIndexOf(groups, lastId)
                    if (target >= 0) {
                        val visible = gridState.layoutInfo.visibleItemsInfo
                        if (visible.none { it.index == target }) gridState.requestScrollToItem(target)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            list.isEmpty() -> Text(
                stringResource(R.string.no_media),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
            )
            else -> ZoomableGrid(
                columns = columns,
                onColumnsChange = { vm.setColumns(it) },
                state = gridState,
                maxColumns = 8,
                modifier = Modifier.fillMaxSize(),
            ) {
                groups.forEach { group ->
                    item(key = group.key, span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                        GroupHeader(group.label)
                    }
                    items(group.items, key = { it.id }, contentType = { "media" }) { item ->
                        MediaThumbnail(item, Modifier.clickable { openedId = item.id })
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter)) { key(it) { SwipeableSnackbar(it) } }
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
