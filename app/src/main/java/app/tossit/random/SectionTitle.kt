package app.tossit.random

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.tossit.R

/** Titre de section des grilles de dossiers ; [hint] ajoute l'astuce « appui long pour épingler ». */
@Composable
fun SectionTitle(text: String, hint: Boolean = false) {
    Column(Modifier.padding(top = 12.dp, bottom = 4.dp)) {
        Text(text, style = MaterialTheme.typography.titleSmall)
        if (hint) {
            Text(
                stringResource(R.string.pin_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
