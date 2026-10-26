package app.tossit.export

import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Musique composée par l'app, différente pour chaque [seed] : style boîte à musique / lo-fi doux.
 * - Une tonalité majeure, un tempo calme (72-92 battements par minute), une grille de quatre accords en boucle.
 * - Nappe d'accords tenue, basse sur les temps 1 et 3, mélodie de boîte à musique sur la gamme pentatonique.
 * - Écho stéréo léger. Sans bibliothèque : de simples sinusoïdes, rendues par blocs (mémoire constante).
 * Les fondus d'entrée et de sortie sont appliqués ensuite, comme pour un morceau du téléphone.
 */
class MusicComposer(seed: Long, private val sampleRate: Int = 44_100) {
    private val random = Random(seed)
    private val root = 57 + random.nextInt(8) // tonique entre La 3 et Mi 4 (numéros MIDI)
    private val beatSec = 60.0 / (72 + random.nextInt(21))
    private val barFrames = (4 * beatSec * sampleRate).toLong()
    private val progression = PROGRESSIONS[random.nextInt(PROGRESSIONS.size)]
    private val melodySeed = random.nextLong()

    // Écho stéréo (3/8 de temps, un côté puis l'autre), avec sa mémoire entre les blocs.
    private val delay = FloatArray((0.375 * beatSec * sampleRate).toInt().coerceAtLeast(1))
    private var delayPos = 0
    private var frame = 0L

    /** Écrit [durationUs] de musique dans [out], en WAV PCM 16 bits stéréo (lisible par MediaExtractor). */
    fun writeWav(out: File, durationUs: Long) {
        val frames = durationUs * sampleRate / 1_000_000L
        DataOutputStream(FileOutputStream(out).buffered()).use { w ->
            fun le32(v: Int) { w.write(v and 0xFF); w.write(v shr 8 and 0xFF); w.write(v shr 16 and 0xFF); w.write(v shr 24 and 0xFF) }
            fun le16(v: Int) { w.write(v and 0xFF); w.write(v shr 8 and 0xFF) }
            val bytes = (frames * 4).toInt()
            w.writeBytes("RIFF"); le32(36 + bytes); w.writeBytes("WAVE")
            w.writeBytes("fmt "); le32(16); le16(1); le16(2); le32(sampleRate); le32(sampleRate * 4); le16(4); le16(16)
            w.writeBytes("data"); le32(bytes)
            var left = frames
            while (left > 0) {
                val n = minOf(left, 4096L).toInt()
                val block = render(n)
                for (s in block) le16(s.toInt())
                left -= n
            }
        }
    }

    /** Les [frames] trames stéréo suivantes (entrelacées gauche, droite). */
    fun render(frames: Int): ShortArray {
        val out = ShortArray(frames * 2)
        for (i in 0 until frames) {
            val f = frame + i
            val t = f.toDouble() / sampleRate
            val bar = (f / barFrames).toInt()
            val inBar = (f % barFrames).toDouble() / sampleRate
            val chordRoot = root + progression[bar % progression.size]
            val minor = (progression[bar % progression.size] % 12) in MINOR_DEGREES

            // Nappe : l'accord de la mesure, attaque lente.
            val third = if (minor) 3 else 4
            val padEnv = (inBar / 0.4).coerceAtMost(1.0) * 0.055
            var dry = padEnv * (tone(chordRoot, t) + tone(chordRoot + third, t) + tone(chordRoot + 7, t))

            // Basse : la fondamentale, deux octaves plus bas, sur les temps 1 et 3.
            val sinceHalf = inBar % (2 * beatSec)
            dry += 0.16 * exp(-sinceHalf * 2.2) * (tone(chordRoot - 24, t) + 0.25 * tone(chordRoot - 12, t))

            // Mélodie de boîte à musique : une note par croche, parfois un silence.
            val eighth = (t / (beatSec / 2)).toLong()
            val sinceNote = t - eighth * (beatSec / 2)
            val note = melodyNote(eighth, chordRoot)
            if (note != null) dry += 0.13 * exp(-sinceNote / 0.55) * (tone(note, t) + 0.3 * tone(note + 19, t))

            // Écho, un coup à gauche, un coup à droite ; saturation douce pour ne jamais écrêter.
            val echo = delay[delayPos]
            delay[delayPos] = (dry + echo * 0.38).toFloat()
            delayPos = (delayPos + 1) % delay.size
            val flip = (f / delay.size) % 2 == 0L
            val l = tanh((dry + echo * (if (flip) 0.32 else 0.18)) * 1.2) * 0.8
            val r = tanh((dry + echo * (if (flip) 0.18 else 0.32)) * 1.2) * 0.8
            out[2 * i] = (l * Short.MAX_VALUE).toInt().toShort()
            out[2 * i + 1] = (r * Short.MAX_VALUE).toInt().toShort()
        }
        frame += frames
        return out
    }

    /** Note de la croche [index] (null = silence), stable et sans mémoire : un hasard tiré de l'index. */
    private fun melodyNote(index: Long, chordRoot: Int): Int? {
        val r = Random(melodySeed xor (index * 0x9E3779B97F4A7C15uL.toLong()))
        if (index % 2 == 1L && r.nextFloat() < 0.55f) return null // contretemps souvent muets : respiration
        if (r.nextFloat() < 0.18f) return null
        val step = PENTATONIC[r.nextInt(PENTATONIC.size)] + if (r.nextBoolean()) 12 else 0
        return chordRoot + 12 + step
    }

    private fun tone(midi: Int, t: Double): Double = sin(OMEGA[midi.coerceIn(0, 127)] * t)

    private companion object {
        val PENTATONIC = intArrayOf(0, 2, 4, 7, 9)
        /** Pulsation (2π·fréquence) de chaque note MIDI, calculée une fois. */
        val OMEGA = DoubleArray(128) { 2 * PI * 440.0 * 2.0.pow((it - 69) / 12.0) }
        val MINOR_DEGREES = setOf(2, 4, 9) // ii, iii, vi
        val PROGRESSIONS = listOf(
            intArrayOf(0, 7, 9, 5), // I V vi IV
            intArrayOf(0, 5, 7, 5), // I IV V IV
            intArrayOf(9, 5, 0, 7), // vi IV I V
            intArrayOf(0, 9, 5, 7), // I vi IV V
        )
    }
}
