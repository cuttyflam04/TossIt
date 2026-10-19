package app.tossit.update

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.tossit.R
import kotlinx.coroutines.launch
import java.util.Locale

/** Incrémenté pour (ré)afficher la fenêtre de mise à jour : notification touchée, « Rechercher maintenant ». */
object UpdatePrompt {
    var requests by mutableIntStateOf(0)
}

/** Fenêtre « TossIt X est prête » avec les nouveautés, à l'ouverture de l'app ou à la demande. */
@Composable
fun UpdateDialog() {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var ready by remember { mutableStateOf<UpdateInfo?>(null) }
    var dismissed by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        ready = Updates.ready(context) // au retour du réglage « installer des applis », la fenêtre est toujours là
        onPauseOrDispose { }
    }
    LaunchedEffect(UpdatePrompt.requests) {
        ready = Updates.ready(context)
        if (UpdatePrompt.requests > 0) dismissed = false
    }
    val info = ready ?: return
    if (dismissed) return
    AlertDialog(
        onDismissRequest = { dismissed = true },
        title = { Text(stringResource(R.string.update_ready_title, info.versionName)) },
        text = { Text(info.notes(Locale.getDefault().language)) },
        confirmButton = { TextButton(onClick = { activity?.let { Updates.install(it, info) } }) { Text(stringResource(R.string.update_install)) } },
        dismissButton = { TextButton(onClick = { dismissed = true }) { Text(stringResource(R.string.later)) } },
    )
}

/** Une seule fois : autorisation d'afficher les notifications (pour « TossIt X est prête »). */
@Composable
fun RequestNotificationsOnce() {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("updates", 0)
        if (prefs.getBoolean("notif_asked", false)) return@LaunchedEffect
        prefs.edit { putBoolean("notif_asked", true) }
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

/** Paramètres : version installée, vérification automatique, « Rechercher maintenant ». */
@Composable
fun UpdatesSettingRow() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var auto by remember { mutableStateOf(Updates.autoEnabled(context)) }
    var checking by remember { mutableStateOf(false) }
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(stringResource(R.string.update_auto))
                Text(
                    stringResource(R.string.update_auto_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = auto, onCheckedChange = {
                auto = it
                Updates.setAuto(context, it)
            })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.update_version, version), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(
                enabled = !checking,
                onClick = {
                    checking = true
                    scope.launch {
                        when (Updates.check(context)) {
                            Updates.Result.UpToDate -> Toast.makeText(context, R.string.update_up_to_date, Toast.LENGTH_SHORT).show()
                            is Updates.Result.Ready -> UpdatePrompt.requests++
                            Updates.Result.Failed -> Toast.makeText(context, R.string.update_check_failed, Toast.LENGTH_LONG).show()
                        }
                        checking = false
                    }
                },
            ) { Text(stringResource(if (checking) R.string.update_checking else R.string.update_check_now)) }
        }
    }
}
