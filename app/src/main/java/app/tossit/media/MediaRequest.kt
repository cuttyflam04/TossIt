package app.tossit.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import app.tossit.data.MediaItem
import android.net.Uri
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.key.Keyer
import coil3.request.Options
import coil3.size.Dimension
import coil3.bitmapFactoryExifOrientationStrategy
import coil3.decode.ExifOrientationStrategy
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.size.Size
import coil3.transform.Transformation
import coil3.video.VideoFrameDecoder

/** Taille de décodage du flou d'arrière-plan et des miniatures de grille. */
const val BLUR_SIZE_PX = 96
const val THUMB_SIZE_PX = 320 // case de grille : ~270 px à 4 colonnes sur un écran de 1080 px

/**
 * Chargeur d'images de l'app : l'EXIF est ignoré, car la rotation des photos vient de MediaStore (ORIENTATION).
 * Certains appareils (Samsung) ne l'écrivent que dans MediaStore, et lire les deux la ferait tourner deux fois.
 * À installer dans onCreate, avant le premier affichage.
 */
fun installImageLoader(context: Context) {
    SingletonImageLoader.setSafe {
        ImageLoader.Builder(context)
            .bitmapFactoryExifOrientationStrategy(ExifOrientationStrategy.IGNORE)
            .components {
                add(coil3.gif.AnimatedImageDecoder.Factory()) // GIF (et WebP) animés
                add(ThumbFetcher.Factory())
                add(ThumbKeyer())
            }
            .build()
    }
}

/** Miniature de grille : celle qu'Android a déjà préparée pour ce média (comme la Galerie Samsung). */
data class Thumb(val uri: Uri)

/**
 * Lit la miniature système (ContentResolver.loadThumbnail : mise en cache par Android, déjà tournée) au lieu de
 * décoder l'original, ce qui rendait les grilles lentes (une photo de 12 Mpx ou une vidéo par case).
 */
private class ThumbFetcher(private val data: Thumb, private val options: Options) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val w = (options.size.width as? Dimension.Pixels)?.px ?: THUMB_SIZE_PX
        val h = (options.size.height as? Dimension.Pixels)?.px ?: THUMB_SIZE_PX
        val bitmap = options.context.contentResolver.loadThumbnail(data.uri, android.util.Size(w, h), null)
        return ImageFetchResult(bitmap.asImage(), isSampled = true, dataSource = DataSource.DISK)
    }

    class Factory : Fetcher.Factory<Thumb> {
        override fun create(data: Thumb, options: Options, imageLoader: ImageLoader): Fetcher = ThumbFetcher(data, options)
    }
}

/** Clé de cache mémoire des miniatures : retrouvées instantanément en revenant sur une case. */
private class ThumbKeyer : Keyer<Thumb> {
    override fun key(data: Thumb, options: Options) = "thumb:${data.uri}"
}

/** Requête de miniature de grille (taille fixe : une seule entrée de cache par média). */
fun thumbRequest(context: Context, item: MediaItem): ImageRequest =
    ImageRequest.Builder(context).data(Thumb(item.uri)).size(THUMB_SIZE_PX).build()

/**
 * Requête Coil pour un média : image d'une vidéo, ou photo tournée selon MediaStore.
 * La taille est toujours fixée (par défaut : le plus grand côté de l'écran) : une requête pré-chargée et la même
 * requête affichée partagent ainsi leur entrée de cache, et l'image apparaît sans temps blanc.
 */
fun mediaRequest(context: Context, item: MediaItem, sizePx: Int = screenSizePx(context)): ImageRequest =
    ImageRequest.Builder(context).data(item.uri).size(sizePx).apply {
        if (item.isVideo) {
            decoderFactory(VideoFrameDecoder.Factory())
        } else if (item.orientation != 0) {
            transformations(RotateTransformation(item.orientation))
        }
    }.build()

/** Charge à l'avance l'image plein écran et le flou des [items], pour que le swipe suivant soit instantané. */
fun prefetch(context: Context, items: List<MediaItem>) {
    val loader = SingletonImageLoader.get(context)
    items.forEach {
        loader.enqueue(mediaRequest(context, it))
        loader.enqueue(mediaRequest(context, it, BLUR_SIZE_PX))
    }
}

private fun screenSizePx(context: Context): Int =
    context.resources.displayMetrics.let { maxOf(it.widthPixels, it.heightPixels) }

private class RotateTransformation(private val degrees: Int) : Transformation() {
    override val cacheKey = "rotate-$degrees"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap =
        Bitmap.createBitmap(input, 0, 0, input.width, input.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
}
