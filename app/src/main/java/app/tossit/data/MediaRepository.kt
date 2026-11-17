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
import android.media.ExifInterface
import app.tossit.crop.CropOutput
import app.tossit.crop.CropResult
import app.tossit.crop.CropStore
import app.tossit.crop.OutFormat
import app.tossit.crop.cropOutput
import app.tossit.crop.mapCropRect
import app.tossit.crop.replaceWithCrop
import java.io.ByteArrayOutputStream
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

    /** Tout le téléphone (galerie), du plus récent au plus ancien. */
    suspend fun allMedia(): List<MediaItem> = query(typesSql(true, true), emptyArray()).sortedByDescending { it.dateTaken }

    /** Corbeille Android (partagée avec la Galerie Samsung), du plus récemment jeté au plus ancien. */
    suspend fun trashed(): List<MediaItem> =
        query(typesSql(true, true), emptyArray(), trashedOnly = true).sortedByDescending { it.dateExpires }

    /** Suppression définitive (la confirmation est demandée par l'app avant). */
    fun deleteRequest(items: List<MediaItem>): PendingIntent =
        MediaStore.createDeleteRequest(resolver, items.map { it.uri })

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
     * Déplace une sélection : une seule autorisation (par paquet de [CHUNK]) pour ce que MediaStore peut déplacer,
     * au lieu d'une fenêtre par média ; le reste par fichiers (accès à tous les fichiers).
     * Rend chaque média déplacé (tel qu'avant) et s'il l'a été par fichier (id changé).
     */
    suspend fun moveMany(items: List<MediaItem>, relativePath: String, run: RequestRunner): List<Pair<MediaItem, Boolean>> {
        val viaStore = items.filter { folderAccepts(relativePath, it.isVideo) }
        val viaFile = items.filterNot { folderAccepts(relativePath, it.isVideo) }
        val moved = mutableListOf<Pair<MediaItem, Boolean>>()
        for (chunk in viaStore.chunked(CHUNK)) {
            if (!request { run(writeRequest(chunk)) }) continue
            withContext(Dispatchers.IO) {
                val values = ContentValues().apply { put(FileColumns.RELATIVE_PATH, relativePath) }
                chunk.forEach { item ->
                    val ok = try { resolver.update(item.uri, values, null) > 0 } catch (e: RuntimeException) { false }
                    if (ok) moved += item to false
                }
            }
        }
        if (hasAllFilesAccess()) viaFile.forEach { if (moveFile(it.relativePath, it.name, relativePath) != null) moved += it to true }
        return moved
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
     * Remplace la photo par sa zone [fractions] (fractions de l'image affichée) : l'original part à la corbeille
     * Android, la version rognée prend son dossier, son nom, sa date et son favori (voir replaceWithCrop pour l'ordre).
     */
    suspend fun cropItem(item: MediaItem, fractions: FloatArray, run: RequestRunner): CropResult<MediaItem> {
        val out = cropOutput(item.name, item.mimeType)
        val store = object : CropStore<MediaItem> {
            override suspend fun canWriteIn(item: MediaItem) = folderAccepts(item.relativePath, false) || hasAllFilesAccess()
            override suspend fun trash(item: MediaItem) = request { run(trashRequest(listOf(item), true)) }
            override suspend fun untrash(item: MediaItem) = request { run(trashRequest(listOf(item), false)) }
            override suspend fun write(original: MediaItem, bytes: ByteArray, out: CropOutput) = writeCrop(original, bytes, out, run)
        }
        return replaceWithCrop(store, item, out) { encodeCrop(item, fractions, out.format) }
    }

    /**
     * Annule un rognage, sans rien perdre : la version rognée part à la corbeille (pas d'effacement définitif),
     * puis l'original en sort. Si l'original ne peut pas revenir, la version rognée ressort aussi.
     * Une version rognée déjà disparue (effacée ailleurs) ne bloque pas le retour de l'original.
     */
    suspend fun undoCrop(original: MediaItem, crop: MediaItem, run: RequestRunner): Boolean {
        val cropStillThere = item(crop.id) != null
        if (cropStillThere && !request { run(trashRequest(listOf(crop), true)) }) {
            Log.w(TAG, "crop: annulation, version rognée non mise à la corbeille")
            return false
        }
        if (request { run(trashRequest(listOf(original), false)) }) return true
        Log.w(TAG, "crop: annulation, original non restauré")
        if (cropStillThere) request { run(trashRequest(listOf(crop), false)) }
        return false
    }

    /**
     * Garde la date de l'original (sinon la photo rognée remonte en tête des tris par date) : Android efface la
     * DATE_TAKEN fournie à l'insertion quand il analyse le fichier (vu sur le Galaxy A15, PNG).
     * [file] non nul : sa date de modification est aussi remise (accès à tous les fichiers), puis le fichier relu.
     */
    private suspend fun keepDate(uri: Uri, file: File?, dateTaken: Long) {
        try {
            if (file != null && hasAllFilesAccess() && file.setLastModified(dateTaken)) scan(file.path)
            resolver.update(uri, ContentValues().apply { put(FileColumns.DATE_TAKEN, dateTaken) }, null, null)
        } catch (e: Exception) {
            Log.w(TAG, "crop: date de l'original non recopiée", e)
        }
    }

    /**
     * Une requête qui lève une exception (média disparu entre-temps, liste trop grosse pour Android…) compte comme
     * un refus.
     */
    private suspend fun request(block: suspend () -> Boolean) = try {
        block()
    } catch (e: RuntimeException) {
        Log.w(TAG, "requête MediaStore refusée", e)
        false
    }

    /** Zone découpée, tournée, encodée dans [format] ; JPEG : dates et appareil recopiés de l'original. */
    private suspend fun encodeCrop(item: MediaItem, fractions: FloatArray, format: OutFormat): ByteArray? = withContext(Dispatchers.IO) {
        try {
            val g = geometry(item) ?: return@withContext null
            val r = mapCropRect(fractions[0], fractions[1], fractions[2], fractions[3], g.rotation, g.rawWidth, g.rawHeight)
            if (r[2] - r[0] < 1 || r[3] - r[1] < 1) return@withContext null
            val bitmap = bitmapFor(item, g, r)
            val compress = when (format) {
                OutFormat.JPEG -> Bitmap.CompressFormat.JPEG
                OutFormat.PNG -> Bitmap.CompressFormat.PNG
                OutFormat.WEBP -> Bitmap.CompressFormat.WEBP_LOSSY
            }
            val bytes = ByteArrayOutputStream().use {
                check(bitmap.compress(compress, 95, it))
                it.toByteArray()
            }
            if (format == OutFormat.JPEG) withExif(item, bytes) else bytes
        } catch (e: Exception) {
            Log.w(TAG, "crop: encodage impossible pour ${item.relativePath}${item.name}", e)
            null
        }
    }

    /** Recopie dates et appareil de l'original dans le JPEG ; orientation « normale » (la rotation est appliquée). */
    private fun withExif(item: MediaItem, jpeg: ByteArray): ByteArray {
        val temp = File.createTempFile("crop", ".jpg", appContext.cacheDir)
        return try {
            temp.writeBytes(jpeg)
            val source = resolver.openInputStream(item.uri)?.use { ExifInterface(it) } ?: return jpeg
            val target = ExifInterface(temp.path)
            EXIF_TAGS.forEach { tag -> source.getAttribute(tag)?.let { target.setAttribute(tag, it) } }
            target.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
            target.saveAttributes()
            temp.readBytes()
        } catch (e: Exception) {
            Log.w(TAG, "crop: EXIF non recopié", e)
            jpeg
        } finally {
            temp.delete()
        }
    }

    /**
     * Écrit la version rognée dans le dossier de l'original : par MediaStore (DCIM/, Pictures/), sinon par le
     * système de fichiers (accès à tous les fichiers). null en cas d'échec, sans rien laisser derrière.
     */
    private suspend fun writeCrop(original: MediaItem, bytes: ByteArray, out: CropOutput, run: RequestRunner): MediaItem? {
        if (folderAccepts(original.relativePath, false)) {
            val id = withContext(Dispatchers.IO) {
                var uri: Uri? = null
                try {
                    val values = ContentValues().apply {
                        put(FileColumns.DISPLAY_NAME, out.displayName)
                        put(FileColumns.MIME_TYPE, out.mimeType)
                        put(FileColumns.RELATIVE_PATH, original.relativePath)
                        put(FileColumns.DATE_TAKEN, original.dateTaken)
                        if (original.isFavorite) put(FileColumns.IS_FAVORITE, 1)
                        put(FileColumns.IS_PENDING, 1)
                    }
                    uri = resolver.insert(images, values) ?: return@withContext null
                    resolver.openOutputStream(uri)!!.use { it.write(bytes) }
                    resolver.update(uri, ContentValues().apply { put(FileColumns.IS_PENDING, 0) }, null, null)
                    keepDate(uri, File(storageRoot, original.relativePath + out.displayName), original.dateTaken)
                    ContentUris.parseId(uri)
                } catch (e: Exception) {
                    Log.w(TAG, "crop: écriture MediaStore impossible dans ${original.relativePath}", e)
                    uri?.let { resolver.delete(it, null, null) }
                    null
                }
            } ?: return null
            return item(id)
        }
        val file = File(storageRoot, original.relativePath + out.displayName)
        val id = withContext(Dispatchers.IO) {
            if (file.exists()) return@withContext null // jamais d'écrasement
            try {
                file.writeBytes(bytes)
                file.setLastModified(original.dateTaken)
                scan(file.path)?.let { uri ->
                    keepDate(uri, null, original.dateTaken)
                    ContentUris.parseId(uri)
                }
            } catch (e: Exception) {
                Log.w(TAG, "crop: écriture fichier impossible dans ${original.relativePath}", e)
                file.delete()
                null
            }
        } ?: return null
        val crop = item(id) ?: return null
        if (!original.isFavorite) return crop
        return if (request { run(favoriteRequest(listOf(crop), true)) }) crop.copy(isFavorite = true) else crop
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

    private suspend fun query(sql: String, args: Array<String>, favoritesOnly: Boolean = false, trashedOnly: Boolean = false) =
        withContext(Dispatchers.IO) {
            val queryArgs = Bundle().apply {
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION, sql)
                putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args)
            }
            if (favoritesOnly) queryArgs.putInt(MediaStore.QUERY_ARG_MATCH_FAVORITE, MediaStore.MATCH_ONLY)
            if (trashedOnly) queryArgs.putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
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
                val mime = c.getColumnIndexOrThrow(FileColumns.MIME_TYPE)
                val added = c.getColumnIndexOrThrow(FileColumns.DATE_ADDED)
                val expires = c.getColumnIndexOrThrow(FileColumns.DATE_EXPIRES)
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
                                mimeType = c.getString(mime).orEmpty(),
                                dateAdded = c.getLong(added) * 1000,
                                dateExpires = c.getLong(expires) * 1000,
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

    companion object {
        /** Taille maximale d'une requête MediaStore groupée (la limite d'Android est d'environ 1 Mo par appel). */
        const val CHUNK = 500
        private const val TAG = "TossIt"
        private val PROJECTION = arrayOf(
            FileColumns._ID, FileColumns.MEDIA_TYPE, FileColumns.DISPLAY_NAME, FileColumns.RELATIVE_PATH,
            FileColumns.DATE_TAKEN, FileColumns.DATE_MODIFIED, FileColumns.SIZE, FileColumns.WIDTH,
            FileColumns.HEIGHT, FileColumns.IS_FAVORITE, FileColumns.ORIENTATION, FileColumns.MIME_TYPE,
            FileColumns.DATE_ADDED, FileColumns.DATE_EXPIRES,
        )

        /** Balises EXIF recopiées de l'original dans un rognage JPEG. */
        private val EXIF_TAGS = listOf(
            ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME, ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
            ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL,
        )
    }
}
