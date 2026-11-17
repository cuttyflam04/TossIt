package app.tossit.data

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore

data class MediaItem(
    val id: Long,
    val isVideo: Boolean,
    val name: String,
    val relativePath: String,
    val dateTaken: Long,
    val size: Long,
    val width: Int,
    val height: Int,
    val isFavorite: Boolean,
    val orientation: Int = 0, // rotation des photos selon MediaStore (0, 90, 180, 270), sens horaire
    val mimeType: String = "", // ex. image/jpeg ; décide du format de la version rognée
    val dateAdded: Long = 0, // arrivée sur le téléphone (ms) : album Récents
    val dateExpires: Long = 0, // corbeille : effacement automatique prévu (ms), 0 sinon
) {
    // Calculée plutôt que stockée : MediaItem reste constructible dans les tests JVM, où Uri n'existe pas.
    val uri: Uri
        get() = ContentUris.withAppendedId(
            if (isVideo) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            else MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL),
            id,
        )
}

/** Fichier brut et rotation EXIF ; [displayAspect] = largeur/hauteur telle qu'affichée. */
data class ImageGeometry(val rawWidth: Int, val rawHeight: Int, val rotation: Int) {
    val displayAspect: Float
        get() = if (rotation % 180 == 90) rawHeight.toFloat() / rawWidth else rawWidth.toFloat() / rawHeight
}

/** [cover] = le média le plus récent du dossier, montré en miniature. */
data class Folder(val relativePath: String, val name: String, val count: Int, val cover: MediaItem)
