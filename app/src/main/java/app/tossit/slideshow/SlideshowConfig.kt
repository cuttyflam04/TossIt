package app.tossit.slideshow

import app.tossit.data.MediaItem
import org.json.JSONObject
import kotlin.random.Random

enum class SlideSource { FOLDERS, FAVORITES }
enum class SlideType { PHOTOS, VIDEOS, BOTH }

sealed interface SlideLength {
    data class Count(val n: Int) : SlideLength
    data class Minutes(val m: Int) : SlideLength
    data object Loop : SlideLength
}

data class SlideshowConfig(
    val source: SlideSource = SlideSource.FOLDERS,
    val type: SlideType = SlideType.BOTH,
    val shuffle: Boolean = true,
    val photoSeconds: Int = 5,
    val videoMaxSeconds: Int? = null, // null = vidéo lue en entier
    val length: SlideLength = SlideLength.Loop,
    val transition: SlideTransition = SlideTransition.RANDOM,
    val slowMotion: Boolean = true, // Ken Burns sur les photos
)

/** Filtre par type, mélange ou trie par date, tronque pour Count. Minutes et Loop sont gérés par le lecteur. */
fun buildSequence(items: List<MediaItem>, cfg: SlideshowConfig, random: Random): List<MediaItem> {
    val filtered = items.filter {
        when (cfg.type) {
            SlideType.PHOTOS -> !it.isVideo
            SlideType.VIDEOS -> it.isVideo
            SlideType.BOTH -> true
        }
    }
    val ordered = if (cfg.shuffle) filtered.shuffled(random) else filtered.sortedBy { it.dateTaken }
    val length = cfg.length
    return if (length is SlideLength.Count) ordered.take(length.n) else ordered
}

/** Photos de l'aperçu de l'écran vitrine : photos seulement (léger), dans l'ordre choisi, [max] au plus. */
fun previewItems(items: List<MediaItem>, cfg: SlideshowConfig, random: Random, max: Int = 8): List<MediaItem> =
    if (cfg.type == SlideType.VIDEOS) emptyList()
    else buildSequence(items.filter { !it.isVideo }, cfg.copy(length = SlideLength.Loop), random).take(max)

fun SlideshowConfig.toJson(): String = JSONObject()
    .put("source", source.name)
    .put("type", type.name)
    .put("shuffle", shuffle)
    .put("photoSeconds", photoSeconds)
    .put("videoMaxSeconds", videoMaxSeconds ?: 0)
    .put(
        "length",
        when (length) {
            is SlideLength.Count -> "count:${length.n}"
            is SlideLength.Minutes -> "minutes:${length.m}"
            SlideLength.Loop -> "loop"
        },
    )
    .put("transition", transition.name)
    .put("slowMotion", slowMotion)
    .toString()

/** Réglages par défaut si le JSON est absent ou illisible. */
fun slideshowConfigFromJson(json: String?): SlideshowConfig {
    if (json == null) return SlideshowConfig()
    return try {
        val o = JSONObject(json)
        val (kind, value) = (o.getString("length").split(':') + "").let { it[0] to it[1] }
        SlideshowConfig(
            source = SlideSource.valueOf(o.getString("source")),
            type = SlideType.valueOf(o.getString("type")),
            shuffle = o.getBoolean("shuffle"),
            photoSeconds = o.getInt("photoSeconds"),
            videoMaxSeconds = o.getInt("videoMaxSeconds").takeIf { it > 0 },
            length = when (kind) {
                "count" -> SlideLength.Count(value.toInt())
                "minutes" -> SlideLength.Minutes(value.toInt())
                else -> SlideLength.Loop
            },
            // Avant la 1.2 : « fade » seul. « Aucune » choisie explicitement est gardée ; le fondu par défaut passe au nouveau défaut.
            transition = o.optString("transition").takeIf { it.isNotEmpty() }?.let(SlideTransition::valueOf)
                ?: if (o.optBoolean("fade", true)) SlideTransition.RANDOM else SlideTransition.NONE,
            slowMotion = o.optBoolean("slowMotion", true),
        )
    } catch (e: Exception) {
        SlideshowConfig()
    }
}
