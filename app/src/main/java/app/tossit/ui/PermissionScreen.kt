package app.tossit.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.annotation.StringRes
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import app.tossit.R
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri

private val READ_PERMISSIONS =
    arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)

fun hasReadAccess(context: Context) = READ_PERMISSIONS.all {
    context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
}

/**
 * Android n'accorde un déplacement sans fenêtre (createWriteRequest + MANAGE_MEDIA) que si l'app a aussi
 * ACCESS_MEDIA_LOCATION (MediaProvider, PermissionActivity.shouldShowActionDialog). Facultative : sans elle,
 * Android demande simplement confirmation à chaque déplacement.
 */
private const val MEDIA_LOCATION = Manifest.permission.ACCESS_MEDIA_LOCATION

/** Pour les installations déjà autorisées avant l'ajout de ACCESS_MEDIA_LOCATION : demandée au démarrage si absente. */
@Composable
fun RequestMediaLocationIfMissing() {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    var asked by rememberSaveable { mutableStateOf(false) } // pas de nouvelle demande à chaque rotation
    LaunchedEffect(Unit) {
        if (!asked && context.checkSelfPermission(MEDIA_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            asked = true
            launcher.launch(MEDIA_LOCATION)
        }
    }
}

@Composable
fun PermissionScreen(onGranted: () -> Unit) {
    val context = LocalContext.current
    var denied by remember { mutableStateOf(false) }

    // Quel que soit le choix sur MANAGE_MEDIA, on continue : l'app marche avec les fenêtres système.
    val manageMedia = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { onGranted() }
    val appSettings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (hasReadAccess(context)) onGranted()
    }
    val read = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        when {
            !READ_PERMISSIONS.all { result[it] == true } -> denied = true
            MediaStore.canManageMedia(context) -> onGranted()
            else -> manageMedia.launch(Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA, "package:app.tossit".toUri()))
        }
    }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier.size(112.dp).background(BrandOrange, RoundedCornerShape(32.dp)),
        )
        Wordmark(style = MaterialTheme.typography.displaySmall)
        if (denied) {
            Text(
                stringResource(R.string.permission_denied),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            // Ce qu'Android va demander, dans l'ordre, et quoi choisir : pas de surprise pour un non-technicien.
            Text(stringResource(R.string.permission_title), style = MaterialTheme.typography.titleLarge)
            PermissionStep(1, R.string.permission_photos_title, R.string.permission_photos_text)
            PermissionStep(2, R.string.permission_manage_title, R.string.permission_manage_text)
            Text(
                stringResource(R.string.permission_private),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Button(
            onClick = {
                if (denied) {
                    appSettings.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:app.tossit".toUri()))
                } else {
                    read.launch(READ_PERMISSIONS + MEDIA_LOCATION)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(if (denied) R.string.open_settings else R.string.allow)) }
    }
}

/** Une étape annoncée : pastille numérotée, titre, et ce qu'il faut choisir dans la fenêtre d'Android. */
@Composable
private fun PermissionStep(number: Int, @StringRes title: Int, @StringRes text: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            number.toString(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.size(36.dp).background(MaterialTheme.colorScheme.primary, CircleShape).wrapContentHeight(),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
