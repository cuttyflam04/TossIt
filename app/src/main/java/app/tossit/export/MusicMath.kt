package app.tossit.export

/** Entrée en fondu de la musique. */
const val FADE_IN_US = 500_000L

/** Sortie en fondu, sur la fin de la vidéo. */
const val FADE_OUT_US = 2_000_000L

/** Volume (0 → 1) de la musique à l'instant [us] d'une vidéo de [durationUs] : fondu d'entrée, puis de sortie. */
fun musicGain(us: Long, durationUs: Long): Float {
    val fadeIn = (us.toFloat() / FADE_IN_US).coerceIn(0f, 1f)
    val fadeOut = ((durationUs - us).toFloat() / FADE_OUT_US).coerceIn(0f, 1f)
    return minOf(fadeIn, fadeOut)
}

/**
 * Échantillons PCM 16 bits entrelacés de [channels] canaux → au plus 2 canaux (l'encodeur AAC n'en prend pas plus),
 * avec le volume [gain] appliqué. Au-delà de 2 canaux, on garde l'avant gauche et l'avant droit.
 */
fun mixFrame(input: ShortArray, channels: Int, gain: Float): ShortArray {
    val outChannels = minOf(channels, 2)
    val frames = input.size / channels
    val out = ShortArray(frames * outChannels)
    for (f in 0 until frames) {
        for (c in 0 until outChannels) {
            out[f * outChannels + c] = (input[f * channels + c] * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }
    return out
}
