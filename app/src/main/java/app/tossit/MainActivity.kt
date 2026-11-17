package app.tossit

import android.content.Intent
import kotlinx.coroutines.flow.first
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import app.tossit.update.RequestNotificationsOnce
import app.tossit.update.UpdateDialog
import app.tossit.update.UpdatePrompt
import app.tossit.update.Updates
import app.tossit.ui.AppScaffold
import app.tossit.ui.PermissionScreen
import app.tossit.ui.RequestMediaLocationIfMissing
import app.tossit.ui.Tab
import app.tossit.ui.TossItTheme
import app.tossit.ui.hasReadAccess

class MainActivity : ComponentActivity() {
    private var hasAccess by mutableStateOf(false)
    private val randomVm: RandomViewModel by viewModels() // même instance que l'onglet Random
    private var widgetMediaId by mutableStateOf<Long?>(null) // photo touchée sur le widget

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Updates.ACTION_INSTALL) UpdatePrompt.requests++ // notification « TossIt X est prête »
        widgetMediaId = intent.mediaId()
    }

    private fun Intent.mediaId(): Long? = getLongExtra(EXTRA_MEDIA_ID, -1L).takeIf { it >= 0 }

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
        // Une seule fois : pas à la recréation (rotation, thème) ni à la réouverture depuis les applis récentes.
        val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromHistory) widgetMediaId = intent.mediaId()
        if (savedInstanceState == null && intent.action == Updates.ACTION_INSTALL) UpdatePrompt.requests++
        Updates.schedule(this) // vérification tous les 3 jours (une seule planification)
        val launcher = MediaRequestLauncher(this)
        val settings = SettingsStore(this)
        // Onglet de démarrage : lu une fois, avant le premier affichage (lecture locale, quelques millisecondes).
        val startTab = kotlinx.coroutines.runBlocking { settings.startTab.first() }
        setContent {
            val theme by settings.theme.collectAsStateWithLifecycle(ThemeMode.SYSTEM)
            val dark = when (theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // Icônes de la barre d'état (heure, Wi-Fi, batterie) lisibles sur le thème de l'app, pas celui du système.
            DisposableEffect(dark) {
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
                onDispose {}
            }
            val uiPrefs by kotlinx.coroutines.flow.combine(
                settings.videoSeekSeconds, settings.videoSpeed, settings.videoEndNext, settings.vibrations,
            ) { seek, speed, endNext, vibrations -> app.tossit.media.UiPrefs(seek, speed, endNext, vibrations) }
                .collectAsStateWithLifecycle(app.tossit.media.UiPrefs())
            TossItTheme(dark = dark) {
              androidx.compose.runtime.CompositionLocalProvider(app.tossit.media.LocalUiPrefs provides uiPrefs) {
                if (hasAccess) {
                    RequestMediaLocationIfMissing()
                    AllFilesPrompt()
                    RequestNotificationsOnce()
                    UpdateDialog()
                    app.tossit.export.VideoReadyDialog() // vidéo de l'atelier tout juste prête
                    // Le lecteur se superpose : l'onglet courant reste en mémoire pendant le diaporama.
                    var slideshow by remember { mutableStateOf<Slideshow?>(null) }
                    var settingsOpen by rememberSaveable { mutableStateOf(false) }
                    var currentTab by rememberSaveable { mutableStateOf(Tab.valueOf(startTab.name)) }
                    // Photo touchée sur un widget : ouverte en plein écran dans Random.
                    LaunchedEffect(widgetMediaId) {
                        val id = widgetMediaId ?: return@LaunchedEffect
                        settingsOpen = false
                        slideshow = null
                        currentTab = Tab.RANDOM
                        randomVm.showMedia(id)
                        widgetMediaId = null
                        intent.removeExtra(EXTRA_MEDIA_ID)
                    }
                    AppScaffold(
                        tab = currentTab,
                        onTabChange = { currentTab = it },
                        onOpenSettings = { settingsOpen = true },
                        onTabClick = { settingsOpen = false },
                    ) { tab ->
                        if (settingsOpen) {
                            SettingsScreen(onBack = { settingsOpen = false })
                        } else {
                            when (tab) {
                                Tab.GALLERY -> app.tossit.gallery.GalleryScreen(launcher)
                                Tab.RANDOM -> RandomScreen(launcher)
                                Tab.FAVORITES -> FavoritesScreen(launcher)
                                Tab.SLIDESHOW -> SlideshowScreen(onLaunch = { slideshow = it })
                            }
                        }
                    }
                    slideshow?.let { SlideshowPlayer(it, onExit = { slideshow = null }) }
                } else {
                    // Surface : fond et couleur de texte du thème (hors Scaffold, le texte serait noir sur fond sombre).
                    Surface { PermissionScreen(onGranted = { hasAccess = true }) }
                }
              }
            }
        }
    }

    companion object {
        /** Id MediaStore d'une photo à ouvrir (toucher sur le widget). */
        const val EXTRA_MEDIA_ID = "app.tossit.MEDIA_ID"
    }
}
