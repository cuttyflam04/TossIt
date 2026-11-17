package app.tossit.random

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.tossit.data.Folder
import androidx.annotation.StringRes
import app.tossit.R
import app.tossit.data.MediaFilter
import app.tossit.data.MediaItem
import app.tossit.data.MediaRepository
import app.tossit.data.NavMode
import app.tossit.data.RequestRunner
import app.tossit.data.SettingsStore
import app.tossit.deck.ShuffleDeck
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import app.tossit.crop.CropResult
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random

/** Dernière action annulable : le média revient à son ancien index dans le paquet. */
sealed interface Undo {
    val item: MediaItem
    val index: Int

    data class Trash(override val item: MediaItem, override val index: Int) : Undo

    /** [from] / [to] = ancien et nouveau RELATIVE_PATH ; [byFile] = déplacé par le système de fichiers (id changé). */
    data class Move(
        override val item: MediaItem,
        override val index: Int,
        val from: String,
        val to: String,
        val byFile: Boolean,
    ) : Undo {
        val toName get() = to.trimEnd('/').substringAfterLast('/')
    }

    /** [item] = l'original, à la corbeille ; [crop] = la version rognée qui a pris sa place. */
    data class Crop(override val item: MediaItem, override val index: Int, val crop: MediaItem) : Undo
}

data class RandomUiState(
    val loading: Boolean = true,
    val folders: List<Folder> = emptyList(),
    val selected: Set<String> = emptySet(),
    val current: MediaItem? = null,
    val soundOn: Boolean = false,
    val swipeThreshold: Float = 0.25f,
    val invertGestures: Boolean = false,
    val undoSeconds: Int = 5,
    val busy: Boolean = false,
    val settled: Int = 0,
    val undo: Undo? = null,
    @StringRes val message: Int? = null,
    val picking: Boolean = false, // panneau des dossiers ouvert
    val flying: Boolean = false, // animation d'envol pendant le déplacement
    val pinned: List<String> = emptyList(), // dossiers épinglés
    val heart: Int = 0, // incrémenté à chaque favori changé, déclenche l'animation du cœur
    val gridMode: Boolean = false,
    val gridColumns: Int = 4,
    val folderColumns: Int = 4,
    val navMode: NavMode = NavMode.SWIPE,
    val filter: MediaFilter = MediaFilter.ALL,
    val immersive: Boolean = true,
    val tiltSwipe: Boolean = true,
    val showFolderRibbon: Boolean = true,
    val upcoming: List<MediaItem> = emptyList(), // paquet à partir du média courant, pour la grille
)

private data class RandomPrefs(
    val soundOn: Boolean,
    val threshold: Float,
    val inverted: Boolean,
    val undoSeconds: Int,
    val navMode: NavMode,
    val immersive: Boolean,
    val tiltSwipe: Boolean,
    val showFolderRibbon: Boolean,
)

private const val GRID_KEY = "random"
private const val FOLDERS_KEY = "folders"

class RandomViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = MediaRepository(app)
    private val settings = SettingsStore(app)
    private val mutex = Mutex() // une opération sur le paquet à la fois
    private var deck = ShuffleDeck(emptyList())
    private var itemsById = emptyMap<Long, MediaItem>() // médias des dossiers sélectionnés

    private val _state = MutableStateFlow(RandomUiState())
    val state: StateFlow<RandomUiState> = _state.asStateFlow()

    init {
        // Réglages suivis en continu : un changement dans Paramètres s'applique tout de suite.
        viewModelScope.launch {
            combine<Any, RandomPrefs>(
                settings.videoSoundOn, settings.swipeThreshold, settings.invertGestures,
                settings.undoSeconds, settings.navMode, settings.immersive, settings.tiltSwipe, settings.showFolderRibbon,
            ) { v ->
                RandomPrefs(v[0] as Boolean, v[1] as Float, v[2] as Boolean, v[3] as Int, v[4] as NavMode, v[5] as Boolean, v[6] as Boolean, v[7] as Boolean)
            }.collect { p ->
                _state.update {
                    it.copy(
                        soundOn = p.soundOn, swipeThreshold = p.threshold, invertGestures = p.inverted,
                        undoSeconds = p.undoSeconds, navMode = p.navMode, immersive = p.immersive, tiltSwipe = p.tiltSwipe,
                        showFolderRibbon = p.showFolderRibbon,
                    )
                }
            }
        }
        viewModelScope.launch { settings.pinnedFolders.collect { p -> _state.update { it.copy(pinned = p) } } }
        viewModelScope.launch {
            mutex.withLock {
                val selected = settings.selectedFolders.first()
                _state.update {
                    it.copy(
                        folders = repo.folders(),
                        selected = selected,
                        filter = settings.mediaFilter.first(),
                        gridMode = settings.randomGridMode.first(),
                        gridColumns = settings.gridColumns(GRID_KEY).first(),
                        folderColumns = settings.gridColumns(FOLDERS_KEY).first(),
                    )
                }
                settings.forgetSavedDeck()
                reshuffleDeck() // nouveau tirage à chaque ouverture (et à chaque retour : voir MainActivity.onRestart)
            }
            repo.changes.collect {
                mutex.withLock {
                    _state.update { it.copy(folders = repo.folders()) }
                    syncWithMediaStore()
                }
            }
        }
    }

    /**
     * [id] = le média sur lequel le geste a été fait. Si un autre est devenu courant entre-temps (synchro,
     * action en file), l'action est abandonnée plutôt que de viser le mauvais média.
     */
    fun onSwipe(action: SwipeAction, id: Long, run: RequestRunner) = when (action) {
        SwipeAction.NEXT -> act { if (isCurrent(id)) deck.next(); showCurrent() }
        SwipeAction.PREVIOUS -> act { if (isCurrent(id)) deck.previous(); showCurrent() }
        SwipeAction.TRASH -> act { if (isCurrent(id)) trash(run) }
        SwipeAction.MOVE -> openFolders()
    }

    /** Le média reste soulevé (gestes bloqués) jusqu'au choix d'un dossier ou à la fermeture du panneau. */
    private fun openFolders() {
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            _state.update { it.copy(picking = true) }
        }
    }

    fun cancelMove() = _state.update { it.copy(picking = false, busy = false, settled = it.settled + 1) }

    fun move(path: String, run: RequestRunner) {
        if (!_state.value.picking) return // panneau déjà fermé : pas de déplacement fantôme
        val id = _state.value.current?.id ?: return
        moveCurrent(path, id, run)
    }

    private fun moveCurrent(path: String, id: Long, run: RequestRunner) = act {
        val item = _state.value.current?.takeIf { it.id == id } ?: return@act
        _state.update { it.copy(picking = false, flying = true) }
        val moved = coroutineScope {
            val animation = async { delay(300) } // laisse l'envol se jouer en entier
            repo.move(item, path, run).also { animation.await() }
        }
        if (moved) {
            val index = deck.remove(item.id)
            val byFile = !folderAccepts(path, item.isVideo)
            _state.update { it.copy(undo = Undo.Move(item, index, item.relativePath, path, byFile)) }
            showCurrent()
        } else {
            _state.update { it.copy(message = R.string.move_failed) }
        }
        _state.update { it.copy(flying = false) }
    }

    fun undo(run: RequestRunner) = act {
        val undo = _state.value.undo ?: return@act
        _state.update { it.copy(undo = null) }
        // id du média restauré : il change quand le fichier a été déplacé par le système de fichiers.
        val restoredId: Long? = when (undo) {
            is Undo.Trash -> undo.item.id.takeIf { request { run(repo.trashRequest(listOf(undo.item), false)) } }
            is Undo.Move -> if (!undo.byFile && folderAccepts(undo.from, undo.item.isVideo)) {
                undo.item.id.takeIf { repo.move(undo.item, undo.from, run) }
            } else {
                repo.moveFile(undo.to, undo.item.name, undo.from)
            }
            is Undo.Crop -> if (repo.undoCrop(undo.item, undo.crop, run)) {
                deck.remove(undo.crop.id)
                itemsById = itemsById - undo.crop.id + (undo.item.id to undo.item)
                undo.item.id
            } else {
                null
            }
        }
        if (restoredId != null) {
            // La synchro a pu remettre le média dans le paquet entre-temps : on l'en retire avant de le replacer.
            deck.remove(undo.item.id)
            deck.remove(restoredId)
            deck.reinsert(restoredId, undo.index)
            showCurrent()
        } else {
            _state.update { it.copy(message = R.string.restore_failed) }
        }
    }

    /**
     * Rogne [item] : la version rognée prend sa place dans le paquet (même rang) et s'affiche aussitôt.
     * Sous le verrou du paquet : la synchro MediaStore (corbeille + nouvelle image) attend la fin.
     * true si la photo a été remplacée ; sinon un message dit pourquoi.
     */
    // viewModelScope : si l'écran part pendant l'enregistrement (Retour, rotation…), l'enregistrement va
    // jusqu'au bout (sinon l'original pouvait rester à la corbeille sans version rognée).
    suspend fun crop(item: MediaItem, fractions: FloatArray, run: RequestRunner): Boolean = viewModelScope.async {
        mutex.withLock { cropLocked(item, fractions, run) }
    }.await()

    private suspend fun cropLocked(item: MediaItem, fractions: FloatArray, run: RequestRunner): Boolean {
        return when (val result = repo.cropItem(item, fractions, run)) {
            is CropResult.Done -> {
                val crop = result.crop
                val index = deck.remove(item.id).takeIf { it >= 0 } ?: deck.position // absent : à la place du courant
                deck.reinsert(crop.id, index)
                itemsById = itemsById - item.id + (crop.id to crop)
                _state.update { it.copy(undo = Undo.Crop(item, index, crop)) }
                showCurrent()
                true
            }
            CropResult.NotAllowed -> false.also { _state.update { it.copy(message = R.string.crop_not_allowed) } }
            CropResult.Failed -> false.also { _state.update { it.copy(message = R.string.crop_failed) } }
        }
    }

    fun toggleFavorite(id: Long, run: RequestRunner) = act {
        val item = _state.value.current?.takeIf { it.id == id } ?: return@act
        val fav = !item.isFavorite
        if (request { run(repo.favoriteRequest(listOf(item), fav)) }) {
            _state.update { it.copy(current = item.copy(isFavorite = fav), heart = it.heart + 1) }
        } else {
            _state.update { it.copy(message = R.string.favorite_failed) }
        }
    }

    fun setGridMode(on: Boolean) {
        _state.update { it.copy(gridMode = on) }
        viewModelScope.launch { settings.setRandomGridMode(on) }
    }

    fun setGridColumns(n: Int) {
        _state.update { it.copy(gridColumns = n) }
        viewModelScope.launch { settings.setGridColumns(GRID_KEY, n) }
    }

    fun setFolderColumns(n: Int) {
        _state.update { it.copy(folderColumns = n) }
        viewModelScope.launch { settings.setGridColumns(FOLDERS_KEY, n) }
    }

    /** Ouvre en plein écran un média touché dans la grille ; ceux qui le précédaient restent à voir. */
    fun openFromGrid(id: Long) = act {
        deck.bringToFront(id)
        setGridMode(false)
        showCurrent()
    }

    fun undoExpired(undo: Undo) = _state.update { if (it.undo == undo) it.copy(undo = null) else it }
    fun messageShown() = _state.update { it.copy(message = null) }

    fun reshuffle() = act { reshuffleDeck() }

    /**
     * Affiche ce média en plein écran (toucher sur un widget) : il devient le média courant ; s'il n'était pas
     * dans le paquet (dossier non sélectionné), il y est ajouté le temps d'être vu.
     */
    fun showMedia(id: Long) = act {
        val item = repo.item(id) ?: return@act
        itemsById = itemsById + (id to item)
        deck.remove(id)
        deck.reinsert(id, deck.position)
        _state.update { it.copy(gridMode = false, picking = false) } // le panneau visait un autre média
        showCurrent()
    }

    fun togglePinned(path: String) {
        viewModelScope.launch { settings.togglePinned(path) }
    }

    /**
     * Nouveau tirage au retour dans l'app. Sauf si le panneau de déplacement est ouvert : le média soulevé
     * changerait sous le doigt, et le dossier choisi viserait un autre média.
     */
    fun reshuffleOnReturn() {
        if (!_state.value.picking && !editing) reshuffle()
    }

    /** Éditeur de rognage ouvert : pas de nouveau tirage au retour (la version rognée doit reprendre la même place). */
    var editing = false
    fun toggleFolder(path: String) = act {
        val s = _state.value.selected
        setSelection(if (path in s) s - path else s + path)
    }
    fun selectAll() = act { setSelection(_state.value.folders.map { it.relativePath }.toSet()) }
    fun selectNone() = act { setSelection(emptySet()) }

    /** Les gestes sont ignorés tant que [RandomUiState.busy] est vrai ; [RandomUiState.settled] signale la fin. */
    private fun act(block: suspend () -> Unit) {
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            mutex.withLock {
                try {
                    block()
                } finally {
                    _state.update { it.copy(busy = false, settled = it.settled + 1) }
                }
            }
        }
    }

    private suspend fun trash(run: RequestRunner) {
        val item = _state.value.current ?: return
        if (request { run(repo.trashRequest(listOf(item), true)) }) {
            val index = deck.remove(item.id)
            _state.update { it.copy(undo = Undo.Trash(item, index)) }
            showCurrent()
        } else {
            _state.update { it.copy(message = R.string.trash_failed) }
        }
    }

    /** Une requête qui lève une exception (média disparu entre-temps…) compte comme un refus. */
    private suspend fun request(block: suspend () -> Boolean) = try {
        block()
    } catch (e: IllegalArgumentException) {
        false
    } catch (e: SecurityException) {
        false
    }

    /** Une sélection de dossiers qui change garde la progression : les nouveaux médias rejoignent la partie non vue. */
    private suspend fun setSelection(selected: Set<String>) {
        settings.setSelectedFolders(selected)
        _state.update { it.copy(selected = selected) }
        syncWithMediaStore()
    }

    private fun isCurrent(id: Long) = _state.value.current?.id == id

    fun setFilter(filter: MediaFilter) = act {
        settings.setMediaFilter(filter)
        _state.update { it.copy(filter = filter) }
        reshuffleDeck()
    }

    /** Médias des dossiers sélectionnés, selon le filtre de type. */
    private suspend fun selectedMedia(): List<MediaItem> {
        val s = _state.value
        return repo.media(s.selected, images = s.filter != MediaFilter.VIDEOS, videos = s.filter != MediaFilter.PHOTOS)
    }

    private suspend fun reshuffleDeck() {
        val media = selectedMedia()
        itemsById = media.associateBy { it.id }
        deck = ShuffleDeck.shuffled(media.map { it.id }, Random)
        showCurrent()
    }

    /** Retire du paquet les médias disparus et glisse les nouveaux dans la partie pas encore vue. */
    private suspend fun syncWithMediaStore() {
        val media = selectedMedia()
        itemsById = media.associateBy { it.id }
        val ids = media.map { it.id }
        val known = deck.order.toSet()
        (known - ids.toSet()).forEach(deck::remove)
        deck.insertNew(ids.filterNot(known::contains).shuffled(), Random) // mélangés : le premier inséré ne reste pas toujours en tête
        showCurrent()
    }

    private suspend fun showCurrent() {
        var item: MediaItem? = null
        while (item == null) {
            val id = deck.current() ?: break
            item = repo.item(id)
            if (item == null) deck.remove(id) // supprimé ailleurs : on passe au suivant
        }
        val upcoming = deck.order.drop(deck.position).mapNotNull(itemsById::get)
        _state.update { it.copy(loading = false, current = item, upcoming = upcoming) }
    }
}
