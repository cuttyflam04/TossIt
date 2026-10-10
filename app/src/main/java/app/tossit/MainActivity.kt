package app.tossit

import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tossit.data.MediaRequestLauncher
import app.tossit.data.SettingsStore
import app.tossit.data.ThemeMode
import app.tossit.favorites.FavoritesScreen
import app.tossit.media.ShareReturn
import app.tossit.media.VolumeKeys
import app.tossit.media.installImageLoader
import app.tossit.random.RandomScreen
import app.tossit.random.RandomViewModel
import app.tossit.settings.SettingsScreen
import app.tossit.slideshow.Slideshow
import app.tossit.slideshow.SlideshowPlayer
import app.tossit.slideshow.SlideshowScreen
import app.tossit.ui.AllFilesPrompt
import app.tossit.ui.AppScaffold
import app.tossit.ui.PermissionScreen
import app.tossit.ui.RequestMediaLocationIfMissing
import app.tossit.ui.Tab
import app.tossit.ui.TossItTheme
import app.tossit.ui.hasReadAccess

class MainActivity : ComponentActivity() {
    private var hasAccess by mutableStateOf(false)
    private val randomVm: RandomViewModel by viewModels() // même instance que l'onglet Random

    /**
     * Retour dans l'app après l'avoir quittée, même brièvement : nouveau tirage du paquet Random.
     * onRestart n'est pas appelé quand l'écran est seulement recréé (rotation, thème, langue).
     */
    override fun onRestart() {
        super.onRestart()
        if (hasAccess && !ShareReturn.consume()) randomVm.reshuffleOnReturn() // pas après un partage
    }

    /** Partage annulé sans quitter l'app : le marqueur ne doit pas survivre jusqu'au prochain vrai retour. */
    override fun onResume() {
        super.onResume()
        ShareReturn.consume()
    }

    /** Volume + : le son de la vidéo affichée s'active (l'appui garde son effet normal sur le volume). */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP && event.action == KeyEvent.ACTION_DOWN) VolumeKeys.presses++
        return super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        installImageLoader(applicationContext)
        hasAccess = hasReadAccess(this)
        val launcher = MediaRequestLauncher(this)
        val settings = SettingsStore(this)
        setContent {
            val theme by settings.theme.collectAsStateWithLifecycle(ThemeMode.SYSTEM)
            val dark = when (theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            TossItTheme(dark = dark) {
                if (hasAccess) {
                    RequestMediaLocationIfMissing()
                    AllFilesPrompt()
                    // Le lecteur se superpose : l'onglet courant reste en mémoire pendant le diaporama.
                    var slideshow by remember { mutableStateOf<Slideshow?>(null) }
                    var settingsOpen by rememberSaveable { mutableStateOf(false) }
                    var favoritesReselect by remember { mutableIntStateOf(0) }
                    var slideshowReselect by remember { mutableIntStateOf(0) }
                    val context = LocalContext.current
                    AppScaffold(
                        onOpenSettings = { settingsOpen = true },
                        onTabClick = { settingsOpen = false },
                        // Onglet déjà ouvert touché de nouveau : Random remélange, Slideshow se lance,
                        // Favoris ouvre un favori au hasard (ou revient à la grille). Depuis les Paramètres : les ferme.
                        onTabReselect = { tab ->
                            if (settingsOpen) {
                                settingsOpen = false
                            } else {
                                when (tab) {
                                    Tab.RANDOM -> {
                                        randomVm.reshuffle()
                                        Toast.makeText(context, R.string.reshuffled, Toast.LENGTH_SHORT).show()
                                    }
                                    Tab.FAVORITES -> favoritesReselect++
                                    Tab.SLIDESHOW -> slideshowReselect++
                                }
                            }
                        },
                    ) { tab ->
                        if (settingsOpen) {
                            SettingsScreen(onBack = { settingsOpen = false })
                        } else {
                            when (tab) {
                                Tab.RANDOM -> RandomScreen(launcher)
                                Tab.FAVORITES -> FavoritesScreen(launcher, reselect = favoritesReselect)
                                Tab.SLIDESHOW -> SlideshowScreen(onLaunch = { slideshow = it }, launchRequest = slideshowReselect)
                            }
                        }
                    }
                    slideshow?.let { SlideshowPlayer(it, onExit = { slideshow = null }) }
                } else {
                    PermissionScreen(onGranted = { hasAccess = true })
                }
            }
        }
    }
}
