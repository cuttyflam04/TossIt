package app.tossit.random

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import app.tossit.R
import app.tossit.data.Folder
import app.tossit.data.hasAllFilesAccess
import app.tossit.ui.FolderTile
import app.tossit.ui.NewFolderTile
import app.tossit.ui.ZoomableGrid

/** null si le nom convient, sinon l'identifiant du message d'erreur (traduisible) à afficher. */
@StringRes
fun validateFolderName(name: String, existing: Set<String>): Int? {
    val trimmed = name.trim()
    return when {
        trimmed.isEmpty() -> R.string.error_name_empty
        '/' in trimmed -> R.string.error_name_slash
        existing.any { it.equals(trimmed, ignoreCase = true) } -> R.string.error_name_exists
        else -> null
    }
}

/**
 * Grille de déplacement : « + Nouveau dossier », puis les récents, puis les autres.
 * [folders] et [pinned] arrivent déjà sans le dossier actuel du média ; seuls les dossiers qui acceptent
 * le type du média sont montrés (folderAccepts).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderSheet(
    folders: List<Folder>,
    pinned: List<String>,
    isVideo: Boolean,
    onTogglePin: (String) -> Unit,
    columns: Int,
    onColumnsChange: (Int) -> Unit,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    val existing = remember(folders) { folders.map { it.name }.toSet() }
    val error = validateFolderName(name, existing)
    // Un récent absent de folders (dossier créé puis vidé) est ignoré.
    val allFiles = remember { hasAllFilesAccess() }
    val possible = remember(folders, isVideo) { folders.filter { allFiles || folderAccepts(it.relativePath, isVideo) } }
    val pinnedFolders = remember(possible, pinned) { pinned.mapNotNull { path -> possible.find { it.relativePath == path } } }
    val others = remember(possible, pinned) { possible.filter { it.relativePath !in pinned } }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        if (creating) {
            Row(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.folder_name)) },
                    singleLine = true,
                    isError = name.isNotEmpty() && error != null,
                    supportingText = { if (name.isNotEmpty() && error != null) Text(stringResource(error)) },
                    modifier = Modifier.weight(1f),
                )
                Button(enabled = error == null, onClick = { onPick("Pictures/${name.trim()}/") }) { Text(stringResource(R.string.create)) }
            }
        }
        ZoomableGrid(columns = columns, onColumnsChange = onColumnsChange) {
            item { NewFolderTile(onClick = { creating = true }) }
            if (pinnedFolders.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle(stringResource(R.string.pinned_folders)) }
                items(pinnedFolders, key = { "pinned:${it.relativePath}" }) {
                    FolderTile(
                        it, checked = null, onClick = { onPick(it.relativePath) },
                        pinned = true, onLongClick = { onTogglePin(it.relativePath) },
                    )
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle(stringResource(R.string.all_folders), hint = pinnedFolders.isEmpty()) }
            items(others, key = { it.relativePath }) {
                FolderTile(it, checked = null, onClick = { onPick(it.relativePath) }, onLongClick = { onTogglePin(it.relativePath) })
            }
        }
    }
}


