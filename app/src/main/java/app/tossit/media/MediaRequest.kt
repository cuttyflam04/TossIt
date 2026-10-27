package app.tossit.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import app.tossit.data.MediaItem
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.bitmapFactoryExifOrientationStrategy
import coil3.decode.ExifOrientationStrategy
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.size.Size
import coil3.transform.Transformation
import coil3.video.VideoFrameDecoder

/** Taille de décodage du flou d'arrière-plan et des miniatures de grille. */
const val BLUR_SIZE_PX = 96
const val THUMB_SIZE_PX = 512

/**
 * Chargeur d'images de l'app : l'EXIF est ignoré, car la rotation des photos vient de MediaStore (ORIENTATION).
 * Certains appareils (Samsung) ne l'écrivent que dans MediaStore, et lire les deux la ferait tourner deux fois.
 * À installer dans onCreate, avant le premier affichage.
 */
fun installImageLoader(context: Context) {
    SingletonImageLoader.setSafe {
        ImageLoader.Builder(context)
            .bitmapFactoryExifOrientationStrategy(ExifOrientationStrategy.IGNORE)
            .components { add(coil3.gif.AnimatedImageDecoder.Factory()) } // GIF (et WebP) animés
            .build()
    }
}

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
