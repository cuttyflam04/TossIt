package app.tossit.data

import android.app.PendingIntent
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.graphics.Bitmap
import android.util.Log
import android.media.MediaScannerConnection
import android.os.Environment
import app.tossit.random.folderAccepts
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.net.Uri
import app.tossit.crop.cropTargetPath
import app.tossit.crop.mapCropRect
import java.io.IOException
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.withContext

/** « Accès à tous les fichiers » accordé : déplacement vers n'importe quel dossier. */
fun hasAllFilesAccess(): Boolean = Environment.isExternalStorageManager()

/** Seul code qui parle à MediaStore. Les éléments à la corbeille sont exclus par défaut. */
class MediaRepository(context: Context) {
    private val appContext = context.applicationContext
    private val resolver = context.contentResolver
    private val storageRoot = Environment.getExternalStorageDirectory()
    private val files = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
    private val images = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    private val videos = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)

    suspend fun folders(): List<Folder> = query(typesSql(true, true), emptyArray())
        .groupBy { it.relativePath }
        .map { (path, items) ->
            Folder(path, path.trimEnd('/').substringAfterLast('/'), items.size, items.maxBy { it.dateTaken })
        }
        .sortedBy { it.name.lowercase() }

    suspend fun media(folders: Set<String>, images: Boolean = true, videos: Boolean = true): List<MediaItem> {
        if (folders.isEmpty() || !(images || videos)) return emptyList()
        val sql = "${typesSql(images, videos)} AND ${FileColumns.RELATIVE_PATH} IN (${folders.joinToString { "?" }})"
        return query(sql, folders.toTypedArray())
    }

    /** null si le média a disparu. */
    suspend fun item(id: Long): MediaItem? =
        query("${typesSql(true, true)} AND ${FileColumns._ID} = ?", arrayOf(id.toString())).firstOrNull()

    /** Toutes les photos du téléphone (widget « au hasard »). */
    suspend fun photos(): List<MediaItem> = query(typesSql(images = true, videos = false), emptyArray())

    suspend fun favorites(): List<MediaItem> = query(typesSql(true, true), emptyArray(), favoritesOnly = true)

    fun trashRequest(items: List<MediaItem>, trashed: Boolean): PendingIntent =
        MediaStore.createTrashRequest(resolver, items.map { it.uri }, trashed)

    fun favoriteRequest(items: List<MediaItem>, fav: Boolean): PendingIntent =
        MediaStore.createFavoriteRequest(resolver, items.map { it.uri }, fav)

    fun writeRequest(items: List<MediaItem>): PendingIntent =
        MediaStore.createWriteRequest(resolver, items.map { it.uri })

    /** Change le RELATIVE_PATH sur place (le dossier est créé si besoin) ; jamais de copie suivie d'un effacement. */
    /**
     * Déplace le média. Vers un dossier qu'Android accepte pour ce type (folderAccepts) : par MediaStore.
     * Ailleurs : par le système de fichiers, seulement avec l'accès à tous les fichiers (moveFile).
     */
    suspend fun move(item: MediaItem, relativePath: String, run: RequestRunner): Boolean = when {
        folderAccepts(relativePath, item.isVideo) -> moveInMediaStore(item, relativePath, run)
        hasAllFilesAccess() -> moveFile(item.relativePath, item.name, relativePath) != null
        else -> false
    }

    /**
     * Déplacement par le système de fichiers (accès à tous les fichiers) : renommage sur le même volume, jamais
     * d'écrasement (échec si le fichier existe déjà), puis MediaStore relit les deux chemins.
     * Retourne l'id MediaStore du média à son nouvel emplacement, ou null en cas d'échec.
     */
    suspend fun moveFile(fromRelativePath: String, name: String, toRelativePath: String): Long? = withContext(Dispatchers.IO) {
        try {
            val source = File(storageRoot, fromRelativePath + name)
            val dir = File(storageRoot, toRelativePath)
            val target = File(dir, name)
            if (!source.exists() || target.exists()) return@withContext null
            dir.mkdirs()
            if (!source.renameTo(target)) return@withContext null
            scan(source.path)
            scan(target.path)?.let { ContentUris.parseId(it) }
        } catch (e: Exception) {
            Log.w(TAG, "move: échec par fichiers vers $toRelativePath", e)
            null
        }
    }

    private suspend fun scan(path: String): Uri? = suspendCancellableCoroutine { c ->
        MediaScannerConnection.scanFile(appContext, arrayOf(path), null) { _, uri -> c.resume(uri) }
    }

    private suspend fun moveInMediaStore(item: MediaItem, relativePath: String, run: RequestRunner): Boolean = try {
        run(writeRequest(listOf(item))) && withContext(Dispatchers.IO) {
            val values = ContentValues().apply { put(FileColumns.RELATIVE_PATH, relativePath) }
            resolver.update(item.uri, values, null) > 0
        }
    } catch (e: IllegalArgumentException) {
        false // ex. : une vidéo vers un dossier qui n'accepte que des images
    } catch (e: SecurityException) {
        false
    }

    /**
     * Taille du fichier brut et rotation (sens horaire) ; null si illisible. La rotation vient de MediaStore,
     * comme à l'affichage (voir mediaRequest) : sur Samsung, elle n'est parfois pas dans l'EXIF.
     */
    suspend fun geometry(item: MediaItem): ImageGeometry? = withContext(Dispatchers.IO) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(item.uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ImageGeometry(bounds.outWidth, bounds.outHeight, item.orientation).takeIf { it.rawWidth > 0 && it.rawHeight > 0 }
        } catch (e: IOException) {
            null
        }
    }

    /**
     * Enregistre la zone [rect] (fractions de l'image affichée) dans une copie `<nom>_crop.jpg`, JPEG 95, dans le
     * dossier de l'original s'il l'accepte, sinon dans Pictures/TossIt/ (voir cropTargetPath).
     * L'original n'est jamais touché ; en cas d'erreur l'entrée en attente est supprimée.
     * Retourne le dossier où la copie a été enregistrée, ou null en cas d'échec.
     */
    suspend fun saveCrop(item: MediaItem, rect: FloatArray): String? = withContext(Dispatchers.IO) {
        val target = cropTargetPath(item.relativePath)
        val nextToOriginal = target != item.relativePath && hasAllFilesAccess()
        val g = geometry(item) ?: return@withContext null.also {
            Log.w(TAG, "crop: dimensions illisibles pour ${item.relativePath}${item.name}")
        }
        val r = mapCropRect(rect[0], rect[1], rect[2], rect[3], g.rotation, g.rawWidth, g.rawHeight)
        var copy: Uri? = null
        try {
            val values = ContentValues().apply {
                put(FileColumns.DISPLAY_NAME, "${item.name.substringBeforeLast('.')}_crop.jpg")
                put(FileColumns.MIME_TYPE, "image/jpeg")
                put(FileColumns.RELATIVE_PATH, target)
                put(FileColumns.IS_PENDING, 1)
            }
            if (nextToOriginal) return@withContext saveCropFile(item, bitmapFor(item, g, r))
            copy = resolver.insert(images, values) ?: return@withContext null.also {
                Log.w(TAG, "crop: insertion refusée dans $target")
            }
            // ponytail: région décodée en pleine résolution ; inSampleSize si une région dépasse ~50 Mpx
            val region = resolver.openInputStream(item.uri)!!.use {
                BitmapRegionDecoder.newInstance(it)!!.decodeRegion(Rect(r[0], r[1], r[2], r[3]), null)
            }
            val bitmap = if (g.rotation == 0) region else {
                Bitmap.createBitmap(region, 0, 0, region.width, region.height, Matrix().apply { postRotate(g.rotation.toFloat()) }, true)
            }
            resolver.openOutputStream(copy)!!.use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
            resolver.update(copy, ContentValues().apply { put(FileColumns.IS_PENDING, 0) }, null, null)
            target
        } catch (e: Exception) {
            Log.w(TAG, "crop: échec pour ${item.relativePath}${item.name}", e)
            copy?.let { resolver.delete(it, null, null) }
            null
        }
    }

    @OptIn(FlowPreview::class)
    val changes: Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        resolver.registerContentObserver(images, true, observer)
        resolver.registerContentObserver(videos, true, observer)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.debounce(500)

    private fun typesSql(images: Boolean, videos: Boolean): String {
        val types = listOfNotNull(
            FileColumns.MEDIA_TYPE_IMAGE.takeIf { images },
            FileColumns.MEDIA_TYPE_VIDEO.takeIf { videos },
        )
        return "${FileColumns.MEDIA_TYPE} IN (${types.joinToString()})"
    }

    private suspend fun query(sql: String, args: Array<String>, favoritesOnly: Boolean = false) =
        withContext(Dispatchers.IO) {
            val queryArgs = Bundle().apply {
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION, sql)
                putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args)
            }
            if (favoritesOnly) queryArgs.putInt(MediaStore.QUERY_ARG_MATCH_FAVORITE, MediaStore.MATCH_ONLY)
            resolver.query(files, PROJECTION, queryArgs, null)?.use { c ->
                val id = c.getColumnIndexOrThrow(FileColumns._ID)
                val type = c.getColumnIndexOrThrow(FileColumns.MEDIA_TYPE)
                val name = c.getColumnIndexOrThrow(FileColumns.DISPLAY_NAME)
                val path = c.getColumnIndexOrThrow(FileColumns.RELATIVE_PATH)
                val taken = c.getColumnIndexOrThrow(FileColumns.DATE_TAKEN)
                val modified = c.getColumnIndexOrThrow(FileColumns.DATE_MODIFIED)
                val size = c.getColumnIndexOrThrow(FileColumns.SIZE)
                val width = c.getColumnIndexOrThrow(FileColumns.WIDTH)
                val height = c.getColumnIndexOrThrow(FileColumns.HEIGHT)
                val favorite = c.getColumnIndexOrThrow(FileColumns.IS_FAVORITE)
                val orientation = c.getColumnIndexOrThrow(FileColumns.ORIENTATION)
                buildList {
                    while (c.moveToNext()) {
                        val isVideo = c.getInt(type) == FileColumns.MEDIA_TYPE_VIDEO
                        add(
                            MediaItem(
                                id = c.getLong(id),
                                isVideo = isVideo,
                                name = c.getString(name).orEmpty(),
                                relativePath = c.getString(path).orEmpty(),
                                dateTaken = c.getLong(taken).takeIf { it > 0 } ?: (c.getLong(modified) * 1000),
                                size = c.getLong(size),
                                width = c.getInt(width),
                                height = c.getInt(height),
                                isFavorite = c.getInt(favorite) == 1,
                                orientation = if (isVideo) 0 else c.getInt(orientation),
                            ),
                        )
                    }
                }
            }.orEmpty()
        }

    /** Décode la région [r] du fichier brut et la tourne selon [g]. */
    private fun bitmapFor(item: MediaItem, g: ImageGeometry, r: IntArray): Bitmap {
        // ponytail: région décodée en pleine résolution ; inSampleSize si une région dépasse ~50 Mpx
        val region = resolver.openInputStream(item.uri)!!.use {
            BitmapRegionDecoder.newInstance(it)!!.decodeRegion(Rect(r[0], r[1], r[2], r[3]), null)
        }
        return if (g.rotation == 0) region else {
            Bitmap.createBitmap(region, 0, 0, region.width, region.height, Matrix().apply { postRotate(g.rotation.toFloat()) }, true)
        }
    }

    /** Copie rognée écrite directement à côté de l'original (accès à tous les fichiers), sans écraser. */
    private suspend fun saveCropFile(item: MediaItem, bitmap: Bitmap): String? {
        val dir = File(storageRoot, item.relativePath)
        val base = item.name.substringBeforeLast('.') + "_crop"
        val file = generateSequence(0) { it + 1 }.map { File(dir, if (it == 0) "$base.jpg" else "$base ($it).jpg") }.first { !it.exists() }
        try {
            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
        } catch (e: Exception) {
            file.delete() // pas de JPEG à moitié écrit à côté de l'original
            throw e
        }
        scan(file.path)
        return item.relativePath
    }

    /** Image réduite (côté max ~[maxSide] px), tournée selon MediaStore, pour le widget. null si illisible. */
    suspend fun widgetBitmap(item: MediaItem, maxSide: Int): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val g = geometry(item) ?: return@withContext null
            var sample = 1
            while (maxOf(g.rawWidth, g.rawHeight) / (sample * 2) >= maxSide) sample *= 2
            val small = resolver.openInputStream(item.uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@withContext null
            if (g.rotation == 0) small else {
                Bitmap.createBitmap(small, 0, 0, small.width, small.height, Matrix().apply { postRotate(g.rotation.toFloat()) }, true)
            }
        } catch (e: Exception) {
            Log.w(TAG, "widget: image illisible", e)
            null
        }
    }

    private companion object {
        const val TAG = "TossIt"
        val PROJECTION = arrayOf(
            FileColumns._ID, FileColumns.MEDIA_TYPE, FileColumns.DISPLAY_NAME, FileColumns.RELATIVE_PATH,
            FileColumns.DATE_TAKEN, FileColumns.DATE_MODIFIED, FileColumns.SIZE, FileColumns.WIDTH,
            FileColumns.HEIGHT, FileColumns.IS_FAVORITE, FileColumns.ORIENTATION,
        )
    }
}
