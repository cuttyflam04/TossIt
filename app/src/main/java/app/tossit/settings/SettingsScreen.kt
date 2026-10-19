package app.tossit.settings

import android.app.Application
import android.app.LocaleManager
import android.os.Build
import android.os.LocaleList
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.tossit.R
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tossit.data.NavMode
import app.tossit.data.SettingsStore
import app.tossit.data.ThemeMode
import app.tossit.random.RandomViewModel
import app.tossit.ui.AllFilesSettingRow
import app.tossit.update.UpdatesSettingRow
import app.tossit.ui.Choices
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SettingsStore(app)
    private fun <T> Flow<T>.state(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.Eagerly, initial)

    val theme = store.theme.state(ThemeMode.SYSTEM)
    val swipeThreshold = store.swipeThreshold.state(0.25f)
    val invertGestures = store.invertGestures.state(false)
    val navMode = store.navMode.state(NavMode.SWIPE)
    val videoSoundOn = store.videoSoundOn.state(false)
    val undoSeconds = store.undoSeconds.state(5)
    val immersive = store.immersive.state(true)
    val tiltSwipe = store.tiltSwipe.state(true)
    val showRibbon = store.showFolderRibbon.state(true)

    /** Lance une écriture de réglage ; elle s'applique dès que DataStore l'a enregistrée. */
    fun save(block: suspend SettingsStore.() -> Unit) {
        viewModelScope.launch { store.block() }
    }
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    vm: SettingsViewModel = viewModel(),
    randomVm: RandomViewModel = viewModel(), // la même instance que l'onglet Random (portée : l'activité)
) {
    val theme by vm.theme.collectAsStateWithLifecycle()
    val threshold by vm.swipeThreshold.collectAsStateWithLifecycle()
    val inverted by vm.invertGestures.collectAsStateWithLifecycle()
    val navMode by vm.navMode.collectAsStateWithLifecycle()
    val sound by vm.videoSoundOn.collectAsStateWithLifecycle()
    val undo by vm.undoSeconds.collectAsStateWithLifecycle()
    val immersive by vm.immersive.collectAsStateWithLifecycle()
    val tilt by vm.tiltSwipe.collectAsStateWithLifecycle()
    val ribbon by vm.showRibbon.collectAsStateWithLifecycle()
    var confirmReshuffle by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)

    if (confirmReshuffle) {
        AlertDialog(
            onDismissRequest = { confirmReshuffle = false },
            title = { Text(stringResource(R.string.reshuffle_title)) },
            text = { Text(stringResource(R.string.reshuffle_text)) },
            confirmButton = {
                TextButton(onClick = {
                    randomVm.reshuffle()
                    confirmReshuffle = false
                }) { Text(stringResource(R.string.reshuffle)) }
            },
            dismissButton = { TextButton(onClick = { confirmReshuffle = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = onBack) { Text(stringResource(R.string.close)) }
        }
        Choices(
            stringResource(R.string.setting_theme),
            listOf(
                stringResource(R.string.theme_system) to ThemeMode.SYSTEM,
                stringResource(R.string.theme_light) to ThemeMode.LIGHT,
                stringResource(R.string.theme_dark) to ThemeMode.DARK,
            ),
            theme,
        ) { vm.save { setTheme(it) } }
        LanguageChoice()
        AllFilesSettingRow()
        Choices(
            stringResource(R.string.setting_navigation),
            listOf(stringResource(R.string.nav_swipe) to NavMode.SWIPE, stringResource(R.string.nav_edge_tap) to NavMode.EDGE_TAP),
            navMode,
        ) { vm.save { setNavMode(it) } }
        SwitchRow(stringResource(R.string.setting_immersive), immersive) { vm.save { setImmersive(it) } }
        SwitchRow(stringResource(R.string.setting_folder_ribbon), ribbon) { vm.save { setShowFolderRibbon(it) } }
        Choices(
            stringResource(R.string.setting_swipe_animation),
            listOf(stringResource(R.string.swipe_tilted) to true, stringResource(R.string.swipe_simple) to false),
            tilt,
        ) { vm.save { setTiltSwipe(it) } }
        Choices(
            stringResource(R.string.setting_sensitivity),
            listOf(
                stringResource(R.string.sensitivity_low) to 0.35f,
                stringResource(R.string.sensitivity_normal) to 0.25f,
                stringResource(R.string.sensitivity_high) to 0.15f,
            ),
            threshold,
        ) { vm.save { setSwipeThreshold(it) } }
        SwitchRow(stringResource(R.string.setting_invert), inverted) { vm.save { setInvertGestures(it) } }
        SwitchRow(stringResource(R.string.setting_sound), sound) { vm.save { setVideoSoundOn(it) } }
        Choices(stringResource(R.string.setting_undo), listOf(3, 5, 10).map { stringResource(R.string.seconds, it) to it }, undo) {
            vm.save { setUndoSeconds(it) }
        }
        OutlinedButton(onClick = { confirmReshuffle = true }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.setting_reshuffle))
        }
        UpdatesSettingRow()
    }
}

/**
 * Langue de l'app seule (Android 13+, LocaleManager) ; sans effet visible avant, donc masquée.
 * Android recrée l'écran dans la nouvelle langue.
 */
@Composable
private fun LanguageChoice() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val localeManager = LocalContext.current.getSystemService(LocaleManager::class.java)
    var language by remember { mutableStateOf(localeManager.applicationLocales.toLanguageTags().take(2)) } // "" = système
    Choices(
        stringResource(R.string.setting_language),
        listOf(stringResource(R.string.language_system) to "", "Français" to "fr", "English" to "en"),
        language,
    ) {
        language = it
        localeManager.applicationLocales = LocaleList.forLanguageTags(it)
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
