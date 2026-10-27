package app.tossit.settings

import android.app.Application
import android.app.LocaleManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tossit.R
import app.tossit.data.FavoritesOrder
import app.tossit.data.NavMode
import app.tossit.data.SettingsStore
import app.tossit.data.StartTab
import app.tossit.data.ThemeMode
import app.tossit.random.RandomViewModel
import app.tossit.ui.AllFilesSettingRow
import app.tossit.update.UpdatesSettingRow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val SITE = "https://aracho-dommum.pages.dev/tossit/"

class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SettingsStore(app)
    private fun <T> Flow<T>.state(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.Eagerly, initial)

    val theme = store.theme.state(ThemeMode.SYSTEM)
    val startTab = store.startTab.state(StartTab.RANDOM)
    val tiltSwipe = store.tiltSwipe.state(true)
    val navMode = store.navMode.state(NavMode.SWIPE)
    val swipeThreshold = store.swipeThreshold.state(0.25f)
    val invertGestures = store.invertGestures.state(false)
    val vibrations = store.vibrations.state(true)
    val undoSeconds = store.undoSeconds.state(5)
    val immersive = store.immersive.state(true)
    val showRibbon = store.showFolderRibbon.state(true)
    val videoSoundOn = store.videoSoundOn.state(false)
    val seekSeconds = store.videoSeekSeconds.state(10)
    val speed = store.videoSpeed.state(2f)
    val endNext = store.videoEndNext.state(false)
    val favoritesOrder = store.favoritesOrder.state(FavoritesOrder.RECENT)
    val veilSeconds = store.widgetVeilSeconds.state(10)

    /** Lance une écriture de réglage ; elle s'applique dès que DataStore l'a enregistrée. */
    fun save(block: suspend SettingsStore.() -> Unit) {
        viewModelScope.launch { store.block() }
    }
}

/**
 * Paramètres en sections : un en-tête (emoji + nom), puis une carte de lignes.
 * Chaque ligne : titre court en gras, une ligne de description grise, l'interrupteur à droite ou les choix dessous.
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    vm: SettingsViewModel = viewModel(),
    randomVm: RandomViewModel = viewModel(), // la même instance que l'onglet Random (portée : l'activité)
) {
    val theme by vm.theme.collectAsStateWithLifecycle()
    val startTab by vm.startTab.collectAsStateWithLifecycle()
    val tilt by vm.tiltSwipe.collectAsStateWithLifecycle()
    val navMode by vm.navMode.collectAsStateWithLifecycle()
    val threshold by vm.swipeThreshold.collectAsStateWithLifecycle()
    val inverted by vm.invertGestures.collectAsStateWithLifecycle()
    val vibrations by vm.vibrations.collectAsStateWithLifecycle()
    val undo by vm.undoSeconds.collectAsStateWithLifecycle()
    val immersive by vm.immersive.collectAsStateWithLifecycle()
    val ribbon by vm.showRibbon.collectAsStateWithLifecycle()
    val sound by vm.videoSoundOn.collectAsStateWithLifecycle()
    val seek by vm.seekSeconds.collectAsStateWithLifecycle()
    val speed by vm.speed.collectAsStateWithLifecycle()
    val endNext by vm.endNext.collectAsStateWithLifecycle()
    val favOrder by vm.favoritesOrder.collectAsStateWithLifecycle()
    val veil by vm.veilSeconds.collectAsStateWithLifecycle()
    var confirmReshuffle by remember { mutableStateOf(false) }
    val context = LocalContext.current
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
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = onBack) { Text(stringResource(R.string.close)) }
        }

        Section("🎨", R.string.section_appearance) {
            ChoiceRow(
                R.string.setting_theme, R.string.setting_theme_desc,
                listOf(
                    stringResource(R.string.theme_system) to ThemeMode.SYSTEM,
                    stringResource(R.string.theme_light) to ThemeMode.LIGHT,
                    stringResource(R.string.theme_dark) to ThemeMode.DARK,
                ),
                theme,
            ) { vm.save { setTheme(it) } }
            LanguageRow()
            ChoiceRow(
                R.string.setting_start_tab, R.string.setting_start_tab_desc,
                listOf(
                    stringResource(R.string.tab_random) to StartTab.RANDOM,
                    stringResource(R.string.tab_favorites) to StartTab.FAVORITES,
                    stringResource(R.string.tab_slideshow) to StartTab.SLIDESHOW,
                ),
                startTab,
            ) { vm.save { setStartTab(it) } }
            ChoiceRow(
                R.string.setting_swipe_animation, R.string.setting_swipe_animation_desc,
                listOf(stringResource(R.string.swipe_tilted) to true, stringResource(R.string.swipe_simple) to false),
                tilt,
            ) { vm.save { setTiltSwipe(it) } }
        }

        Section("👆", R.string.section_gestures) {
            ChoiceRow(
                R.string.setting_navigation, R.string.setting_navigation_desc,
                listOf(stringResource(R.string.nav_swipe) to NavMode.SWIPE, stringResource(R.string.nav_edge_tap) to NavMode.EDGE_TAP),
                navMode,
            ) { vm.save { setNavMode(it) } }
            ChoiceRow(
                R.string.setting_sensitivity, R.string.setting_sensitivity_desc,
                listOf(
                    stringResource(R.string.sensitivity_low) to 0.35f,
                    stringResource(R.string.sensitivity_normal) to 0.25f,
                    stringResource(R.string.sensitivity_high) to 0.15f,
                ),
                threshold,
            ) { vm.save { setSwipeThreshold(it) } }
            SwitchRow(R.string.setting_invert, R.string.setting_invert_desc, inverted) { vm.save { setInvertGestures(it) } }
            SwitchRow(R.string.setting_vibrations, R.string.setting_vibrations_desc, vibrations) { vm.save { setVibrations(it) } }
            ChoiceRow(R.string.setting_undo, R.string.setting_undo_desc, secondsOptions(listOf(3, 5, 10)), undo) { vm.save { setUndoSeconds(it) } }
        }

        Section("🖼️", R.string.section_display) {
            SwitchRow(R.string.setting_immersive, R.string.setting_immersive_desc, immersive) { vm.save { setImmersive(it) } }
            SwitchRow(R.string.setting_folder_ribbon, R.string.setting_folder_ribbon_desc, ribbon) { vm.save { setShowFolderRibbon(it) } }
        }

        Section("🎬", R.string.section_videos) {
            SwitchRow(R.string.setting_sound, R.string.setting_sound_desc, sound) { vm.save { setVideoSoundOn(it) } }
            ChoiceRow(R.string.setting_seek, R.string.setting_seek_desc, secondsOptions(listOf(5, 10, 15)), seek) { vm.save { setVideoSeekSeconds(it) } }
            ChoiceRow(
                R.string.setting_speed, R.string.setting_speed_desc,
                listOf("×1,5" to 1.5f, "×2" to 2f, "×3" to 3f),
                speed,
            ) { vm.save { setVideoSpeed(it) } }
            ChoiceRow(
                R.string.setting_video_end, R.string.setting_video_end_desc,
                listOf(stringResource(R.string.video_end_replay) to false, stringResource(R.string.video_end_next) to true),
                endNext,
            ) { vm.save { setVideoEndNext(it) } }
        }

        Section("❤️", R.string.section_favorites) {
            ChoiceRow(
                R.string.setting_fav_order, R.string.setting_fav_order_desc,
                listOf(
                    stringResource(R.string.fav_order_recent) to FavoritesOrder.RECENT,
                    stringResource(R.string.fav_order_oldest) to FavoritesOrder.OLDEST,
                    stringResource(R.string.fav_order_random) to FavoritesOrder.RANDOM,
                ),
                favOrder,
            ) { vm.save { setFavoritesOrder(it) } }
        }

        Section("🧩", R.string.section_widgets) {
            ChoiceRow(R.string.setting_veil, R.string.setting_veil_desc, secondsOptions(listOf(5, 10, 30)), veil) { vm.save { setWidgetVeilSeconds(it) } }
        }

        Section("📁", R.string.section_storage) { Padded { AllFilesSettingRow() } }

        Section("🔀", R.string.section_random) {
            ButtonRow(R.string.setting_reshuffle, R.string.setting_reshuffle_desc, R.string.reshuffle) { confirmReshuffle = true }
        }

        Section("⬇️", R.string.section_updates) { Padded { UpdatesSettingRow() } }

        Section("✨", R.string.section_about) {
            ButtonRow(R.string.about_site, R.string.about_site_desc, R.string.about_open) {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SITE)))
            }
            Text(
                stringResource(R.string.about_byline),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun secondsOptions(list: List<Int>) = list.map { stringResource(R.string.seconds, it) to it }

/** En-tête de section puis ses lignes dans une carte, séparées par un trait fin (celui du haut est caché sous le bord). */
@Composable
private fun Section(emoji: String, title: Int, content: @Composable ColumnScope.() -> Unit) {
    Text(
        "$emoji  " + stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp),
    )
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.offset(y = (-1).dp), content = content)
    }
}

/** Les lignes déjà toutes faites (accès aux fichiers, mises à jour) : seulement la marge de la carte. */
@Composable
private fun Padded(content: @Composable () -> Unit) {
    Column(Modifier.padding(16.dp)) { content() }
}

@Composable
private fun Label(title: Int, desc: Int, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(stringResource(title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        Text(stringResource(desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ColumnScope.Divided(content: @Composable () -> Unit) {
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    content()
}

@Composable
private fun ColumnScope.SwitchRow(title: Int, desc: Int, checked: Boolean, onChange: (Boolean) -> Unit) = Divided {
    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(title, desc, Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ColumnScope.ChoiceRow(title: Int, desc: Int, options: List<Pair<String, T>>, selected: T, onSelect: (T) -> Unit) = Divided {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {
        Label(title, desc)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (label, value) ->
                FilterChip(selected = value == selected, onClick = { onSelect(value) }, label = { Text(label) })
            }
        }
    }
}

@Composable
private fun ColumnScope.ButtonRow(title: Int, desc: Int, button: Int, onClick: () -> Unit) = Divided {
    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(title, desc, Modifier.weight(1f).padding(end = 12.dp))
        OutlinedButton(onClick = onClick) { Text(stringResource(button)) }
    }
}

/**
 * Langue de l'app seule (Android 13+, LocaleManager) ; sans effet visible avant, donc masquée.
 * Android recrée l'écran dans la nouvelle langue.
 */
@Composable
private fun ColumnScope.LanguageRow() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val localeManager = LocalContext.current.getSystemService(LocaleManager::class.java)
    var language by remember { mutableStateOf(localeManager.applicationLocales.toLanguageTags().take(2)) } // "" = système
    ChoiceRow(
        R.string.setting_language, R.string.setting_language_desc,
        listOf(stringResource(R.string.language_system) to "", "Français" to "fr", "English" to "en"),
        language,
    ) {
        language = it
        localeManager.applicationLocales = LocaleList.forLanguageTags(it)
    }
}
