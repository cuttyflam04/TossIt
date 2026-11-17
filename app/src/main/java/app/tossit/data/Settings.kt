package app.tossit.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.tossit.slideshow.SlideshowConfig
import app.tossit.slideshow.slideshowConfigFromJson
import app.tossit.slideshow.toJson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("settings")

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Types de médias montrés dans Random. */
enum class MediaFilter { ALL, PHOTOS, VIDEOS }

/** Suivant/précédent : en glissant à gauche/droite, ou en touchant le tiers droit/gauche de l'écran. */
enum class NavMode { SWIPE, EDGE_TAP }

/** Ordre des Favoris. */
enum class FavoritesOrder { RECENT, OLDEST, RANDOM }

/** Onglet ouvert au lancement de l'app (noms identiques à ceux de l'énumération Tab). */
enum class StartTab { GALLERY, RANDOM, FAVORITES, SLIDESHOW }

/** Vue de l'onglet Galerie, retenue d'une ouverture à l'autre. */
enum class GalleryView { PHOTOS, ALBUMS }

class SettingsStore(context: Context) {
    private val store = context.applicationContext.dataStore

    private object Keys {
        val theme = stringPreferencesKey("theme")
        val swipeThreshold = floatPreferencesKey("swipe_threshold")
        val invertGestures = booleanPreferencesKey("invert_gestures")
        val videoSoundOn = booleanPreferencesKey("video_sound_on")
        val undoSeconds = intPreferencesKey("undo_seconds")
        val selectedFolders = stringSetPreferencesKey("selected_folders")
        val pinnedFolders = stringPreferencesKey("pinned_folders")
        val slideshow = stringPreferencesKey("slideshow")
        val navMode = stringPreferencesKey("nav_mode")
        val mediaFilter = stringPreferencesKey("media_filter")
        val immersive = booleanPreferencesKey("immersive")
        val tiltSwipe = booleanPreferencesKey("tilt_swipe")
        val showFolderRibbon = booleanPreferencesKey("show_folder_ribbon")
        val allFilesAsked = booleanPreferencesKey("all_files_asked")
        val randomGridMode = booleanPreferencesKey("random_grid_mode")
        val hiddenFolders = stringSetPreferencesKey("hidden_folders")
        val galleryView = stringPreferencesKey("gallery_view")
        fun gridColumns(key: String) = intPreferencesKey("grid_columns_$key")
        val startTab = stringPreferencesKey("start_tab")
        val vibrations = booleanPreferencesKey("vibrations")
        val videoSeekSeconds = intPreferencesKey("video_seek_seconds")
        val videoSpeed = floatPreferencesKey("video_speed")
        val videoEndNext = booleanPreferencesKey("video_end_next")
        val favoritesOrder = stringPreferencesKey("favorites_order")
        val widgetVeilSeconds = intPreferencesKey("widget_veil_seconds")
        val deckOrder = stringPreferencesKey("deck_order") // anciennes versions, effacé au démarrage
        val deckPosition = intPreferencesKey("deck_position")
    }

    val theme: Flow<ThemeMode> = store.data.map { p -> p[Keys.theme]?.let(ThemeMode::valueOf) ?: ThemeMode.SYSTEM }
    val swipeThreshold: Flow<Float> = store.data.map { it[Keys.swipeThreshold] ?: 0.25f }
    val invertGestures: Flow<Boolean> = store.data.map { it[Keys.invertGestures] ?: false }
    val videoSoundOn: Flow<Boolean> = store.data.map { it[Keys.videoSoundOn] ?: false }
    val undoSeconds: Flow<Int> = store.data.map { it[Keys.undoSeconds] ?: 5 }
    val selectedFolders: Flow<Set<String>> = store.data.map { it[Keys.selectedFolders] ?: emptySet() }
    /** Dossiers épinglés, dans l'ordre où ils ont été épinglés (figés en tête des grilles de dossiers). */
    val pinnedFolders: Flow<List<String>> = store.data.map { p ->
        p[Keys.pinnedFolders]?.split('\n')?.filter { it.isNotEmpty() } ?: emptyList()
    }

    val navMode: Flow<NavMode> = store.data.map { p -> p[Keys.navMode]?.let(NavMode::valueOf) ?: NavMode.SWIPE }
    suspend fun setNavMode(value: NavMode) = set(Keys.navMode, value.name)

    val mediaFilter: Flow<MediaFilter> = store.data.map { p -> p[Keys.mediaFilter]?.let(MediaFilter::valueOf) ?: MediaFilter.ALL }
    suspend fun setMediaFilter(value: MediaFilter) = set(Keys.mediaFilter, value.name)
    val immersive: Flow<Boolean> = store.data.map { it[Keys.immersive] ?: true }
    suspend fun setImmersive(value: Boolean) = set(Keys.immersive, value)

    /** Animation des swipes : inclinée (true, défaut) ou simple, en ligne droite. */
    val tiltSwipe: Flow<Boolean> = store.data.map { it[Keys.tiltSwipe] ?: true }
    suspend fun setTiltSwipe(value: Boolean) = set(Keys.tiltSwipe, value)

    /** Ruban du dossier d'origine en haut du média (défaut : affiché). */
    val showFolderRibbon: Flow<Boolean> = store.data.map { it[Keys.showFolderRibbon] ?: true }
    suspend fun setShowFolderRibbon(value: Boolean) = set(Keys.showFolderRibbon, value)

    /** La proposition « accès à tous les fichiers » n'est faite qu'une fois. */
    val allFilesAsked: Flow<Boolean> = store.data.map { it[Keys.allFilesAsked] ?: false }
    suspend fun setAllFilesAsked() = set(Keys.allFilesAsked, true)

    /** Colonnes d'une grille ([key] = "random", "favorites" ou "folders"), 4 par défaut. */
    fun gridColumns(key: String, default: Int = 4): Flow<Int> = store.data.map { it[Keys.gridColumns(key)] ?: default }

    /** Galerie : dossiers masqués de la vue Photos (toujours listés dans Albums). */
    val hiddenFolders: Flow<Set<String>> = store.data.map { it[Keys.hiddenFolders] ?: emptySet() }
    suspend fun toggleHidden(path: String) {
        store.edit { p ->
            val now = p[Keys.hiddenFolders] ?: emptySet()
            p[Keys.hiddenFolders] = if (path in now) now - path else now + path
        }
    }
    val galleryView: Flow<GalleryView> = store.data.map { p -> p[Keys.galleryView]?.let { runCatching { GalleryView.valueOf(it) }.getOrNull() } ?: GalleryView.PHOTOS }
    suspend fun setGalleryView(value: GalleryView) = set(Keys.galleryView, value.name)
    suspend fun setGridColumns(key: String, columns: Int) = set(Keys.gridColumns(key), columns)
    val randomGridMode: Flow<Boolean> = store.data.map { it[Keys.randomGridMode] ?: false }
    suspend fun setRandomGridMode(value: Boolean) = set(Keys.randomGridMode, value)

    val startTab: Flow<StartTab> = store.data.map { p -> p[Keys.startTab]?.let { runCatching { StartTab.valueOf(it) }.getOrNull() } ?: StartTab.RANDOM }
    suspend fun setStartTab(value: StartTab) = set(Keys.startTab, value.name)

    /** Petite vibration quand un geste trie un média (défaut : oui). */
    val vibrations: Flow<Boolean> = store.data.map { it[Keys.vibrations] ?: true }
    suspend fun setVibrations(value: Boolean) = set(Keys.vibrations, value)

    /** Vidéos : saut du double toucher (s), vitesse de l'appui long, et fin de vidéo (rejouer ou passer à la suivante). */
    val videoSeekSeconds: Flow<Int> = store.data.map { it[Keys.videoSeekSeconds] ?: 5 }
    suspend fun setVideoSeekSeconds(value: Int) = set(Keys.videoSeekSeconds, value)
    val videoSpeed: Flow<Float> = store.data.map { it[Keys.videoSpeed] ?: 2f }
    suspend fun setVideoSpeed(value: Float) = set(Keys.videoSpeed, value)
    val videoEndNext: Flow<Boolean> = store.data.map { it[Keys.videoEndNext] ?: false }
    suspend fun setVideoEndNext(value: Boolean) = set(Keys.videoEndNext, value)

    val favoritesOrder: Flow<FavoritesOrder> = store.data.map { p ->
        p[Keys.favoritesOrder]?.let { runCatching { FavoritesOrder.valueOf(it) }.getOrNull() } ?: FavoritesOrder.RECENT
    }
    suspend fun setFavoritesOrder(value: FavoritesOrder) = set(Keys.favoritesOrder, value.name)

    /** Délai avant que le voile du widget revienne (s). */
    val widgetVeilSeconds: Flow<Int> = store.data.map { it[Keys.widgetVeilSeconds] ?: 10 }
    suspend fun setWidgetVeilSeconds(value: Int) = set(Keys.widgetVeilSeconds, value)

    val slideshowConfig: Flow<SlideshowConfig> = store.data.map { slideshowConfigFromJson(it[Keys.slideshow]) }
    suspend fun setSlideshowConfig(value: SlideshowConfig) = set(Keys.slideshow, value.toJson())

    suspend fun setTheme(value: ThemeMode) = set(Keys.theme, value.name)
    suspend fun setSwipeThreshold(value: Float) = set(Keys.swipeThreshold, value)
    suspend fun setInvertGestures(value: Boolean) = set(Keys.invertGestures, value)
    suspend fun setVideoSoundOn(value: Boolean) = set(Keys.videoSoundOn, value)
    suspend fun setUndoSeconds(value: Int) = set(Keys.undoSeconds, value)
    suspend fun setSelectedFolders(value: Set<String>) = set(Keys.selectedFolders, value)

    /** Épingle le dossier s'il ne l'est pas, sinon le désépingle. */
    suspend fun togglePinned(path: String) {
        store.edit { p ->
            val pinned = p[Keys.pinnedFolders]?.split('\n')?.filter { it.isNotEmpty() } ?: emptyList()
            p[Keys.pinnedFolders] = (if (path in pinned) pinned - path else pinned + path).joinToString("\n")
        }
    }

    /**
     * Le paquet Random n'est plus sauvegardé (il est remélangé à chaque retour dans l'app). Efface l'ancien
     * paquet enregistré par les versions précédentes : DataStore relit tout le fichier à chaque lecture.
     */
    suspend fun forgetSavedDeck() {
        store.edit {
            it.remove(Keys.deckOrder)
            it.remove(Keys.deckPosition)
        }
    }

    private suspend fun <T> set(key: Preferences.Key<T>, value: T) {
        store.edit { it[key] = value }
    }
}
