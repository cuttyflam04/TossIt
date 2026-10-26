package app.tossit.export

import android.app.Application
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.provider.OpenableColumns
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tossit.R
import app.tossit.data.Folder
import app.tossit.data.MediaItem
import app.tossit.data.MediaRepository
import app.tossit.data.SettingsStore
import app.tossit.media.MediaThumbnail
import app.tossit.random.SectionTitle
import app.tossit.slideshow.SlideTransition
import app.tossit.slideshow.SlidePreview
import app.tossit.slideshow.SlideshowConfig
import app.tossit.slideshow.SlowMotionRow
import app.tossit.slideshow.TransitionChoices
import app.tossit.ui.Choices
import app.tossit.ui.FolderTile
import app.tossit.ui.TossItIcons
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Clé du « dossier » Favoris dans l'atelier. */
private const val FAVORITES = ":favoris:"

/** Sélection ordonnée : retoucher retire (les suivants remontent), au-delà de [max] rien n'est ajouté. */
fun togglePick(picks: List<Long>, id: Long, max: Int): List<Long> = when {
    id in picks -> picks - id
    picks.size >= max -> picks
    else -> picks + id
}

/** « Tout » : dans l'ordre d'affichage, jusqu'au plafond. */
fun pickAll(ids: List<Long>, max: Int): List<Long> = ids.take(max)

/** État de l'atelier : il survit à la rotation et au changement de thème. */
class AtelierViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = MediaRepository(app)
    val pinned = SettingsStore(app).pinnedFolders.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    var step by mutableIntStateOf(1)
    var folders by mutableStateOf<List<Folder>?>(null)
    var folderName by mutableStateOf("")
    var photos by mutableStateOf<List<MediaItem>?>(null)
    var picks by mutableStateOf(emptyList<Long>())
    var transition by mutableStateOf(SlideTransition.RANDOM)
    var slowMotion by mutableStateOf(true)
    var photoSeconds by mutableIntStateOf(5)
    var music by mutableStateOf<android.net.Uri?>(null) // morceau choisi sur le téléphone
    var musicName by mutableStateOf("")
    private var started = false

    /** Une seule fois : effets repris du diaporama, liste des dossiers (Favoris en tête s'il y en a). */
    fun start(config: SlideshowConfig, favoritesLabel: String) {
        if (started) return
        started = true
        transition = config.transition
        slowMotion = config.slowMotion
        photoSeconds = config.photoSeconds
        viewModelScope.launch {
            val favorites = repo.favorites().filter { !it.isVideo }
            val favoritesFolder = favorites.maxByOrNull { it.dateTaken }?.let { Folder(FAVORITES, favoritesLabel, favorites.size, it) }
            folders = listOfNotNull(favoritesFolder) + repo.folders()
        }
    }

    fun open(folder: Folder) {
        folderName = folder.name
        photos = null
        picks = emptyList()
        step = 2
        viewModelScope.launch {
            val all = if (folder.relativePath == FAVORITES) repo.favorites() else repo.media(setOf(folder.relativePath), images = true, videos = false)
            photos = all.filter { !it.isVideo }.sortedByDescending { it.dateTaken }
        }
    }

    val max get() = maxPhotos(photoSeconds)
}

/**
 * Atelier vidéo, en trois étapes : le dossier de travail, les photos piquées dans l'ordre voulu, puis les effets
 * (aperçu vivant de la sélection) et « Lancer le craft », qui fabrique la vidéo en arrière-plan.
 */
@Composable
fun AtelierScreen(start: SlideshowConfig, onClose: () -> Unit, modifier: Modifier = Modifier, vm: AtelierViewModel = viewModel()) {
    val favoritesLabel = stringResource(R.string.tab_favorites)
    LaunchedEffect(Unit) { vm.start(start, favoritesLabel) }
    BackHandler { if (vm.step > 1) vm.step-- else onClose() }

    Column(modifier.fillMaxSize()) {
        Header(vm.step, onBack = { if (vm.step > 1) vm.step-- else onClose() })
        when (vm.step) {
            1 -> FolderStep(vm)
            2 -> PickStep(vm)
            else -> EffectsStep(vm, onClose)
        }
    }
}

/** Titre, retour, et les trois étapes (la courante en couleur). */
@Composable
private fun Header(step: Int, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(TossItIcons.Back, contentDescription = stringResource(R.string.atelier_back)) }
        Text(stringResource(R.string.atelier_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
        listOf(R.string.atelier_step_folder, R.string.atelier_step_photos, R.string.atelier_step_effects).forEachIndexed { i, label ->
            val on = i + 1 == step
            Text(
                "${i + 1}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .size(28.dp)
                    .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
                    .padding(top = 4.dp),
            )
            if (on) Text(stringResource(label), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 8.dp))
        }
    }
}

@Composable
private fun FolderStep(vm: AtelierViewModel) {
    val folders = vm.folders ?: return Loading()
    val pinned by vm.pinned.collectAsStateWithLifecycle()
    val favorites = folders.filter { it.relativePath == FAVORITES }
    val pinnedFolders = pinned.mapNotNull { path -> folders.find { it.relativePath == path } }
    val others = folders.filter { it.relativePath != FAVORITES && it.relativePath !in pinned }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxSize().padding(horizontal = 2.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(stringResource(R.string.atelier_folder_hint), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp))
        }
        (favorites + pinnedFolders).takeIf { it.isNotEmpty() }?.let { top ->
            items(top, key = { "top:${it.relativePath}" }) { FolderTile(it, checked = null, onClick = { vm.open(it) }, pinned = it.relativePath != FAVORITES) }
            item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle(stringResource(R.string.all_folders)) }
        }
        items(others, key = { it.relativePath }) { FolderTile(it, checked = null, onClick = { vm.open(it) }) }
    }
}

@Composable
private fun PickStep(vm: AtelierViewModel) {
    val photos = vm.photos ?: return Loading()
    val context = LocalContext.current
    val limitText = stringResource(R.string.atelier_limit, 5)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(vm.folderName, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.atelier_picked, vm.picks.size, duration(vm.picks.size * vm.photoSeconds)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = { vm.picks = pickAll(photos.map { it.id }, vm.max) }) { Text(stringResource(R.string.select_all)) }
            TextButton(onClick = { vm.picks = emptyList() }) { Text(stringResource(R.string.select_none)) }
        }
        if (photos.isEmpty()) {
            Text(stringResource(R.string.atelier_no_photos), modifier = Modifier.padding(24.dp))
            return
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f).padding(horizontal = 2.dp),
        ) {
            items(photos, key = { it.id }) { photo ->
                val number = vm.picks.indexOf(photo.id) + 1
                val accent = MaterialTheme.colorScheme.primary
                Box(
                    Modifier.clickable {
                        val next = togglePick(vm.picks, photo.id, vm.max)
                        if (next == vm.picks) Toast.makeText(context, limitText, Toast.LENGTH_SHORT).show()
                        vm.picks = next
                    },
                ) {
                    MediaThumbnail(photo, if (number > 0) Modifier.border(3.dp, accent) else Modifier)
                    if (number > 0) {
                        Text(
                            "$number",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Black,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).background(accent, CircleShape).padding(top = 3.dp),
                        )
                    }
                }
            }
        }
        Button(
            onClick = { vm.step = 3 },
            enabled = vm.picks.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().padding(12.dp).height(56.dp),
        ) { Text(stringResource(R.string.atelier_next), style = MaterialTheme.typography.titleMedium) }
    }
}

@Composable
private fun EffectsStep(vm: AtelierViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val byId = vm.photos.orEmpty().associateBy { it.id }
    val selection = vm.picks.mapNotNull { byId[it] }
    val launched = stringResource(R.string.atelier_launched)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SlidePreview(selection, vm.transition, vm.slowMotion, onClick = {})
        Button(
            onClick = {
                ExportService.start(context, ExportJob(vm.picks, vm.transition, vm.slowMotion, vm.photoSeconds, vm.music))
                Toast.makeText(context, launched, Toast.LENGTH_LONG).show()
                onClose()
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            Icon(TossItIcons.Play, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.atelier_craft), style = MaterialTheme.typography.titleMedium)
        }
        Text(
            stringResource(R.string.atelier_summary, selection.size, duration(selection.size * vm.photoSeconds)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        TransitionChoices(vm.transition) { vm.transition = it }
        SlowMotionRow(vm.slowMotion) { vm.slowMotion = it }
        Choices(
            stringResource(R.string.slide_photo_duration),
            listOf(3, 5, 10, 20).map { stringResource(R.string.seconds, it) to it },
            vm.photoSeconds,
        ) {
            vm.photoSeconds = it
            vm.picks = vm.picks.take(vm.max) // une durée plus longue peut faire dépasser 5 min
        }
        MusicRow(vm)
    }
}

/**
 * Musique : aucune, ou un morceau du téléphone choisi dans le sélecteur de fichiers d'Android (aucune autorisation :
 * l'accès porte sur ce seul fichier, gardé pour que la fabrication en arrière-plan puisse le lire).
 */
@Composable
private fun MusicRow(vm: AtelierViewModel) {
    val context = LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        vm.music = uri
        vm.musicName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }?.substringBeforeLast('.') ?: ""
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.atelier_music), style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (vm.music == null) stringResource(R.string.atelier_music_none) else vm.musicName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (vm.music != null) TextButton(onClick = { vm.music = null }) { Text(stringResource(R.string.atelier_music_remove)) }
            OutlinedButton(onClick = { pick.launch(arrayOf("audio/*")) }) {
                Text(stringResource(if (vm.music == null) R.string.atelier_music_pick else R.string.atelier_music_change))
            }
        }
        Text(stringResource(R.string.atelier_music_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Loading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

/** « 1 min 30 s », « 45 s ». */
@Composable
private fun duration(seconds: Int): String =
    if (seconds < 60) stringResource(R.string.seconds, seconds)
    else if (seconds % 60 == 0) stringResource(R.string.slide_minutes, seconds / 60)
    else stringResource(R.string.atelier_min_sec, seconds / 60, seconds % 60)
