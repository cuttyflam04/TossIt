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

/**
 * Chargeur d'images de l'app : l'EXIF est ignoré, car la rotation des photos vient de MediaStore (ORIENTATION).
 * Certains appareils (Samsung) ne l'écrivent que dans MediaStore, et lire les deux la ferait tourner deux fois.
 * À installer dans onCreate, avant le premier affichage.
 */
fun installImageLoader(context: Context) {
    SingletonImageLoader.setSafe {
        ImageLoader.Builder(context).bitmapFactoryExifOrientationStrategy(ExifOrientationStrategy.IGNORE).build()
    }
}

/** Requête Coil pour un média : image d'une vidéo, ou photo tournée selon MediaStore. [sizePx] : décodage réduit. */
fun mediaRequest(context: Context, item: MediaItem, sizePx: Int? = null): ImageRequest =
    ImageRequest.Builder(context).data(item.uri).apply {
        sizePx?.let { size(it) }
        if (item.isVideo) {
            decoderFactory(VideoFrameDecoder.Factory())
        } else if (item.orientation != 0) {
            transformations(RotateTransformation(item.orientation))
        }
    }.build()

private class RotateTransformation(private val degrees: Int) : Transformation() {
    override val cacheKey = "rotate-$degrees"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap =
        Bitmap.createBitmap(input, 0, 0, input.width, input.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
}
