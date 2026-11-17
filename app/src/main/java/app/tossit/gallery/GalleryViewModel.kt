package app.tossit.gallery

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.tossit.R
import app.tossit.crop.CropResult
import app.tossit.data.Folder
import app.tossit.data.GalleryView
import app.tossit.data.MediaItem
import app.tossit.data.MediaRepository
import app.tossit.data.NavMode
import app.tossit.data.RequestRunner
import app.tossit.data.SettingsStore
import app.tossit.random.folderAccepts
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Dernière action annulable dans la galerie ; [index] = rang du média dans la liste. */
sealed interface GalleryUndo {
    val item: MediaItem
    val index: Int

    data class Trash(override val item: MediaItem, override val index: Int) : GalleryUndo

    /** [item] = le média avant déplacement ; [byFile] = déplacé par le système de fichiers (id changé). */
    data class Move(override val item: MediaItem, override val index: Int, val to: String, val byFile: Boolean) : GalleryUndo {
        val toName get() = to.trimEnd('/').substringAfterLast('/')
    }

    /** [item] = l'original (à la corbeille), [crop] = la version rognée à sa place. */
    data class Crop(override val item: MediaItem, override val index: Int, val crop: MediaItem) : GalleryUndo

    /** Sélection mise à la corbeille : chaque média avec son rang. */
    data class TrashMany(val entries: List<Pair<MediaItem, Int>>) : GalleryUndo {
        override val item get() = entries.first().first
        override val index get() = entries.first().second
    }

    /** Sélection déplacée vers [to] : chaque média (avant déplacement) et s'il a été déplacé par fichier. */
    data class MoveMany(val entries: List<Pair<MediaItem, Boolean>>, val to: String) : GalleryUndo {
        override val item get() = entries.first().first
        override val index get() = -1
        val toName get() = to.trimEnd('/').substringAfterLast('/')
    }
}

private const val GRID_KEY = "gallery"
private const val FOLDERS_KEY = "folders"
private const val ALBUMS_KEY = "albums"

/**
 * Galerie : tout le téléphone, du plus récent au plus ancien, relu à chaque changement. Les actions du visionneur
 * (corbeille, déplacer, favori, rognage) modifient aussi la liste tout de suite, sans attendre la relecture.
 */
class GalleryViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = MediaRepository(app)
    private val settings = SettingsStore(app)
    private val mutex = Mutex() // une action ou une relecture à la fois

    private val _items = MutableStateFlow<List<MediaItem>?>(null) // null = chargement
    val items: StateFlow<List<MediaItem>?> = _items.asStateFlow()
    private val _undo = MutableStateFlow<GalleryUndo?>(null)
    val undo: StateFlow<GalleryUndo?> = _undo.asStateFlow()
    private val _message = MutableStateFlow<Int?>(null)
    val message: StateFlow<Int?> = _message.asStateFlow()
    private val _folders = MutableStateFlow<List<Folder>>(emptyList())
    val folders: StateFlow<List<Folder>> = _folders.asStateFlow()

    private fun <T> setting(flow: kotlinx.coroutines.flow.Flow<T>, initial: T) = flow.stateIn(viewModelScope, SharingStarted.Eagerly, initial)
    val columns = setting(settings.gridColumns(GRID_KEY), 4)
    val albumColumns = setting(settings.gridColumns(ALBUMS_KEY, default = 3), 3)
    val hidden = setting(settings.hiddenFolders, emptySet())
    val view = setting(settings.galleryView, GalleryView.PHOTOS)
    val folderColumns = setting(settings.gridColumns(FOLDERS_KEY), 4)
    val pinned = setting(settings.pinnedFolders, emptyList())
    val undoSeconds = setting(settings.undoSeconds, 5)
    val threshold = setting(settings.swipeThreshold, 0.25f)
    val inverted = setting(settings.invertGestures, false)
    val navMode = setting(settings.navMode, NavMode.SWIPE)
    val tilt = setting(settings.tiltSwipe, true)
    val immersive = setting(settings.immersive, true)
    val showRibbon = setting(settings.showFolderRibbon, true)
    val soundOn = setting(settings.videoSoundOn, false)

    init {
        viewModelScope.launch {
            refresh()
            repo.changes.collect { refresh() }
        }
    }

    private val _trashed = MutableStateFlow<List<MediaItem>>(emptyList())
    val trashed: StateFlow<List<MediaItem>> = _trashed.asStateFlow()

    private suspend fun refresh() = mutex.withLock {
        _items.value = repo.allMedia()
        _trashed.value = repo.trashed()
    }

    /** Corbeille : remet les médias à leur place. */
    fun restore(items: List<MediaItem>, run: RequestRunner) = viewModelScope.launch {
        mutex.withLock {
            if (items.isEmpty()) return@withLock
            if (request { run(repo.trashRequest(items, false)) }) {
                val ids = items.mapTo(HashSet()) { it.id }
                _trashed.value = _trashed.value.filterNot { it.id in ids }
            } else {
                fail(R.string.restore_failed)
            }
        }
    }

    /** Corbeille : suppression définitive (l'écran a déjà demandé confirmation). */
    fun deleteForever(items: List<MediaItem>, run: RequestRunner) = viewModelScope.launch {
        mutex.withLock {
            if (items.isEmpty()) return@withLock
            if (request { run(repo.deleteRequest(items)) }) {
                val ids = items.mapTo(HashSet()) { it.id }
                _trashed.value = _trashed.value.filterNot { it.id in ids }
            } else {
                fail(R.string.delete_failed)
            }
        }
    }

    fun setColumns(n: Int) = viewModelScope.launch { settings.setGridColumns(GRID_KEY, n) }
    fun setAlbumColumns(n: Int) = viewModelScope.launch { settings.setGridColumns(ALBUMS_KEY, n) }
    fun setView(v: GalleryView) = viewModelScope.launch { settings.setGalleryView(v) }
    fun toggleHidden(path: String) = viewModelScope.launch { settings.toggleHidden(path) }
    fun setFolderColumns(n: Int) = viewModelScope.launch { settings.setGridColumns(FOLDERS_KEY, n) }
    fun togglePinned(path: String) = viewModelScope.launch { settings.togglePinned(path) }
    fun loadFolders() = viewModelScope.launch { _folders.value = repo.folders() }

    private fun list() = _items.value.orEmpty()
    private fun indexOf(item: MediaItem) = list().indexOfFirst { it.id == item.id }

    /** Remplace (ou retire si [with] est nul) l'élément [id] ; ajoute [with] au rang [at] s'il n'y était pas. */
    private fun put(id: Long, with: MediaItem?, at: Int = -1) {
        val l = list().toMutableList()
        val i = l.indexOfFirst { it.id == id }
        when {
            i >= 0 && with != null -> l[i] = with
            i >= 0 -> l.removeAt(i)
            with != null -> l.add(at.coerceIn(0, l.size), with)
        }
        _items.value = l
    }

    /** Une requête qui lève une exception (média disparu entre-temps…) compte comme un refus. */
    private suspend fun request(block: suspend () -> Boolean) = try {
        block()
    } catch (e: IllegalArgumentException) {
        false
    } catch (e: SecurityException) {
        false
    }

    private fun fail(@StringRes text: Int) {
        _message.value = text
    }

    fun trash(item: MediaItem, run: RequestRunner) = viewModelScope.launch {
        mutex.withLock {
            if (request { run(repo.trashRequest(listOf(item), true)) }) {
                val index = indexOf(item)
                put(item.id, null)
                _undo.value = GalleryUndo.Trash(item, index)
            } else {
                fail(R.string.trash_failed)
            }
        }
    }

    fun move(item: MediaItem, path: String, run: RequestRunner) = viewModelScope.launch {
        mutex.withLock {
            if (path == item.relativePath) return@withLock
            if (repo.move(item, path, run)) {
                val byFile = !folderAccepts(path, item.isVideo)
                // Même média, nouveau dossier : il garde sa place dans la galerie (par fichier, la relecture
                // le remplacera par son nouvel id).
                put(item.id, item.copy(relativePath = path))
                _undo.value = GalleryUndo.Move(item, indexOf(item), path, byFile)
            } else {
                fail(R.string.move_failed)
            }
        }
    }

    fun toggleFavorite(item: MediaItem, run: RequestRunner) = viewModelScope.launch {
        mutex.withLock {
            val fav = !item.isFavorite
            if (request { run(repo.favoriteRequest(listOf(item), fav)) }) put(item.id, item.copy(isFavorite = fav))
            else fail(R.string.favorite_failed)
        }
    }

    /** Sélection à la corbeille, en une seule requête. */
    fun trashMany(items: List<MediaItem>, run: RequestRunner) = viewModelScope.launch {
        mutex.withLock {
            if (items.isEmpty()) return@withLock
            if (request { run(repo.trashRequest(items, true)) }) {
                val entries = items.map { it to indexOf(it) }.sortedBy { it.second }
                items.forEach { put(it.id, null) }
                _undo.value = GalleryUndo.TrashMany(entries)
            } else {
                fail(R.string.trash_failed)
            }
        }
    }

    /** Sélection déplacée vers [path] (les médias déjà dans ce dossier sont laissés). */
    fun moveMany(items: List<MediaItem>, path: String, run: RequestRunner) = viewModelScope.launch {
        mutex.withLock {
            val moved = mutableListOf<Pair<MediaItem, Boolean>>()
            for (item in items.filter { it.relativePath != path }) {
                if (repo.move(item, path, run)) {
                    moved += item to !folderAccepts(path, item.isVideo)
                    put(item.id, item.copy(relativePath = path))
                }
            }
            if (moved.isNotEmpty()) _undo.value = GalleryUndo.MoveMany(moved, path)
            if (moved.size < items.count { it.relativePath != path }) fail(R.string.move_failed)
        }
    }

    /** Favori sur une sélection, en une seule requête. */
    fun favoriteMany(items: List<MediaItem>, fav: Boolean, run: RequestRunner) = viewModelScope.launch {
        mutex.withLock {
            if (items.isEmpty()) return@withLock
            if (request { run(repo.favoriteRequest(items, fav)) }) items.forEach { put(it.id, it.copy(isFavorite = fav)) }
            else fail(R.string.favorite_failed)
        }
    }

    /** Rogne [item] (au rang [index]) ; la version rognée prend sa place. Va au bout même si l'écran part. */
    suspend fun crop(item: MediaItem, index: Int, fractions: FloatArray, run: RequestRunner): Boolean = viewModelScope.async {
        mutex.withLock {
            when (val result = repo.cropItem(item, fractions, run)) {
                is CropResult.Done -> {
                    put(item.id, null)
                    put(result.crop.id, result.crop, index)
                    _undo.value = GalleryUndo.Crop(item, index, result.crop)
                    true
                }
                CropResult.NotAllowed -> false.also { fail(R.string.crop_not_allowed) }
                CropResult.Failed -> false.also { fail(R.string.crop_failed) }
            }
        }
    }.await()

    fun undo(run: RequestRunner) {
        val undo = _undo.value ?: return
        _undo.value = null
        viewModelScope.launch {
            mutex.withLock {
                val ok = when (undo) {
                    is GalleryUndo.Trash -> request { run(repo.trashRequest(listOf(undo.item), false)) }.also {
                        if (it) put(undo.item.id, undo.item, undo.index)
                    }
                    is GalleryUndo.Move -> {
                        val back = if (!undo.byFile && folderAccepts(undo.item.relativePath, undo.item.isVideo)) {
                            repo.move(undo.item.copy(relativePath = undo.to), undo.item.relativePath, run)
                        } else {
                            repo.moveFile(undo.to, undo.item.name, undo.item.relativePath) != null
                        }
                        back.also { if (it && !undo.byFile) put(undo.item.id, undo.item) }
                    }
                    is GalleryUndo.TrashMany -> request { run(repo.trashRequest(undo.entries.map { it.first }, false)) }.also {
                        if (it) undo.entries.forEach { (item, index) -> put(item.id, item, index) }
                    }
                    is GalleryUndo.MoveMany -> undo.entries.map { (item, byFile) ->
                        val back = if (!byFile && folderAccepts(item.relativePath, item.isVideo)) {
                            repo.move(item.copy(relativePath = undo.to), item.relativePath, run)
                        } else {
                            repo.moveFile(undo.to, item.name, item.relativePath) != null
                        }
                        back.also { ok -> if (ok && !byFile) put(item.id, item) }
                    }.all { it }
                    is GalleryUndo.Crop -> repo.undoCrop(undo.item, undo.crop, run).also {
                        if (it) {
                            put(undo.crop.id, null)
                            put(undo.item.id, undo.item, undo.index)
                        }
                    }
                }
                if (!ok) fail(R.string.restore_failed)
            }
        }
    }

    fun undoExpired(undo: GalleryUndo) {
        if (_undo.value == undo) _undo.value = null
    }

    fun messageShown() {
        _message.value = null
    }
}
