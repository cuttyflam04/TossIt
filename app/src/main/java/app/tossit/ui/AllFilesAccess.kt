package app.tossit.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tossit.R
import app.tossit.data.SettingsStore
import app.tossit.data.hasAllFilesAccess
import kotlinx.coroutines.launch

/** Ouvre l'interrupteur Android « Accès à tous les fichiers » de TossIt. */
fun openAllFilesSetting(context: Context) {
    context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, "package:app.tossit".toUri()))
}

/** Proposition unique (premier lancement) : ouvrir l'interrupteur, ou plus tard. */
@Composable
fun AllFilesPrompt() {
    val context = LocalContext.current
    val settings = remember { SettingsStore(context) }
    val asked by settings.allFilesAsked.collectAsStateWithLifecycle(initialValue = true)
    val scope = rememberCoroutineScope()
    if (asked || hasAllFilesAccess()) return
    AlertDialog(
        onDismissRequest = { scope.launch { settings.setAllFilesAsked() } },
        title = { Text(stringResource(R.string.all_files_title)) },
        text = { Text(stringResource(R.string.all_files_text)) },
        confirmButton = {
            TextButton(onClick = {
                scope.launch { settings.setAllFilesAsked() }
                openAllFilesSetting(context)
            }) { Text(stringResource(R.string.all_files_open)) }
        },
        dismissButton = { TextButton(onClick = { scope.launch { settings.setAllFilesAsked() } }) { Text(stringResource(R.string.later)) } },
    )
}

/** Ligne des Paramètres : état de l'accès (relu au retour dans l'app) et bouton vers l'interrupteur. */
@Composable
fun AllFilesSettingRow() {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasAllFilesAccess()) }
    LifecycleResumeEffect(Unit) {
        granted = hasAllFilesAccess()
        onPauseOrDispose { }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(R.string.all_files_setting))
            Text(
                stringResource(if (granted) R.string.all_files_on else R.string.all_files_off),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(onClick = { openAllFilesSetting(context) }) { Text(stringResource(R.string.all_files_open)) }
    }
}
