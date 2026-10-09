package app.tossit.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import app.tossit.R
import app.tossit.data.Folder
import app.tossit.media.MediaThumbnail

/** Miniature (dernier média), nom et nombre. [checked] null = pas de coche (grille de déplacement). */
@Composable
fun FolderTile(
    folder: Folder,
    checked: Boolean?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pinned: Boolean = false,
    onLongClick: (() -> Unit)? = null, // appui long : épingler / désépingler
) {
    val accent = MaterialTheme.colorScheme.primary
    Column(modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(bottom = 6.dp)) {
        Box {
            MediaThumbnail(
                folder.cover,
                if (checked == true) Modifier.border(3.dp, accent) else Modifier,
            )
            if (pinned) {
                Icon(
                    TossItIcons.Pin,
                    contentDescription = stringResource(R.string.pinned),
                    tint = Color.White,
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp).background(Color.Black.copy(alpha = 0.45f), CircleShape).padding(4.dp).size(14.dp),
                )
            }
            if (checked == true) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp).background(accent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(TossItIcons.Check, contentDescription = stringResource(R.string.selected), tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp)) }
            }
        }
        Text(
            folder.name,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
        Text("${folder.count}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Case « + Nouveau dossier », de la taille d'une miniature. */
@Composable
fun NewFolderTile(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.clickable(onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(TossItIcons.Plus, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(36.dp)) }
        Text(stringResource(R.string.new_folder), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
