package app.tossit.random

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import app.tossit.R
import app.tossit.data.Folder
import app.tossit.ui.FolderTile
import app.tossit.ui.ZoomableGrid

/** Grille des dossiers de Random : chaque toucher coche ou décoche, appliqué tout de suite. */
@Composable
fun FolderSelector(
    folders: List<Folder>,
    selected: Set<String>,
    columns: Int,
    onColumnsChange: (Int) -> Unit,
    onToggle: (String) -> Unit,
    onSelectAll: () -> Unit,
    onSelectNone: () -> Unit,
    pinned: List<String>,
    onTogglePin: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onDone)
    Column(modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.folders_title, selected.size),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onSelectAll) { Text(stringResource(R.string.select_all)) }
            TextButton(onClick = onSelectNone) { Text(stringResource(R.string.select_none)) }
            Button(onClick = onDone) { Text(stringResource(R.string.ok)) }
        }
        val pinnedFolders = pinned.mapNotNull { path -> folders.find { it.relativePath == path } }
        val others = folders.filter { it.relativePath !in pinned }
        ZoomableGrid(columns = columns, onColumnsChange = onColumnsChange) {
            if (pinnedFolders.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle(stringResource(R.string.pinned_folders)) }
                items(pinnedFolders, key = { "pinned:${it.relativePath}" }) { folder ->
                    FolderTile(
                        folder, checked = folder.relativePath in selected, onClick = { onToggle(folder.relativePath) },
                        pinned = true, onLongClick = { onTogglePin(folder.relativePath) },
                    )
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle(stringResource(R.string.all_folders), hint = pinnedFolders.isEmpty()) }
            items(others, key = { it.relativePath }) { folder ->
                FolderTile(
                    folder, checked = folder.relativePath in selected, onClick = { onToggle(folder.relativePath) },
                    onLongClick = { onTogglePin(folder.relativePath) },
                )
            }
        }
    }
}
