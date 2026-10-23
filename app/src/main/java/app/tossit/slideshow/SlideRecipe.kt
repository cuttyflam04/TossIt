package app.tossit.slideshow

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import kotlin.math.abs

/**
 * Recette d'une transition : réglages d'une couche (diapo sortante ou entrante) à un instant du passage.
 * Fonction pure, partagée par l'écran (graphicsLayer de Compose) et l'export vidéo (RenderNode) : une seule
 * définition des transitions, donc une vidéo identique à ce que montre l'aperçu.
 *
 * Unités indépendantes de l'écran : déplacements en fraction de la taille, flou en fraction de la largeur,
 * rayon d'iris en fraction de la demi-diagonale, élévation en dp, ombre = opacité d'un voile noir.
 */
data class Layer(
    val alpha: Float = 1f,
    val translationX: Float = 0f,
    val translationY: Float = 0f,
    val scale: Float = 1f,
    val rotationX: Float = 0f,
    val rotationY: Float = 0f,
    val rotationZ: Float = 0f,
    val originX: Float = 0.5f,
    val originY: Float = 0.5f,
    val blur: Float = 0f,
    val iris: Float? = null,
    val elevation: Float = 0f,
    val shade: Float = 0f,
)

/** Courbe d'avancement propre à chaque transition (appliquée à la progression linéaire 0 → 1). */
fun SlideTransition.ease(x: Float): Float = if (this == SlideTransition.TABLE) BOUNCE.transform(x) else STANDARD.transform(x)

/** Transitions où la diapo sortante passe au-dessus : elle s'en va et dévoile la suivante. */
val SlideTransition.outgoingOnTop get() = this == SlideTransition.TOSS || this == SlideTransition.DIVE || this == SlideTransition.PAGE

/** Éclair blanc du Flash, par-dessus tout, selon la progression (avancée) [p]. */
fun flashAlpha(t: SlideTransition, p: Float): Float =
    if (t != SlideTransition.FLASH) 0f else if (p < 0.35f) p / 0.35f else (1f - (p - 0.35f) / 0.65f).coerceIn(0f, 1f)

/**
 * Couche à la progression avancée [p] (0 → 1, peut dépasser 1 avec le rebond de « Sur la table »).
 * [dir] : sens de navigation (+1 suivant, -1 précédent). [side] : côté (±1) tiré au hasard pour « Lancer ».
 * [tick] : numéro de la diapo entrante (inclinaison stable d'un tirage « Sur la table »).
 */
fun layerFor(t: SlideTransition, p: Float, outgoing: Boolean, dir: Float = 1f, side: Float = 1f, tick: Int = 0): Layer =
    if (outgoing) outgoingLayer(t, p, dir, side) else incomingLayer(t, p, dir, tick)

private fun outgoingLayer(t: SlideTransition, p: Float, dir: Float, side: Float): Layer = when (t) {
    SlideTransition.NONE -> Layer(alpha = 0f)
    SlideTransition.FADE -> Layer(alpha = (1f - 2f * p).coerceAtLeast(0f))
    SlideTransition.CROSSFADE, SlideTransition.IRIS, SlideTransition.RANDOM -> Layer() // l'entrante la recouvre
    SlideTransition.FLASH -> Layer(alpha = if (p < 0.35f) 1f else 0f)
    SlideTransition.TOSS -> Layer(translationX = side * 1.3f * p * p, translationY = -0.12f * p, rotationZ = side * 28f * p)
    SlideTransition.TABLE -> Layer(scale = 1f - 0.05f * p)
    SlideTransition.CUBE -> Layer(originX = if (dir > 0) 1f else 0f, translationX = -dir * p, rotationY = dir * 90f * p)
    SlideTransition.FLIP -> Layer(rotationY = dir * 180f * p, alpha = if (p < 0.5f) 1f else 0f)
    SlideTransition.PAGE -> Layer( // tourne autour de la reliure, s'assombrit, disparaît une fois sur la tranche
        originX = if (dir > 0) 0f else 1f,
        rotationY = -dir * 180f * p,
        alpha = if (p < 0.5f) 1f else 0f,
        shade = (1.2f * p).coerceAtMost(0.6f),
    )
    SlideTransition.DIVE -> Layer(scale = 1f + 1.2f * p, alpha = 1f - p, blur = BLUR * p)
}

private fun incomingLayer(t: SlideTransition, p: Float, dir: Float, tick: Int): Layer = when (t) {
    SlideTransition.NONE, SlideTransition.RANDOM -> Layer()
    SlideTransition.FADE -> Layer(alpha = (2f * p - 1f).coerceAtLeast(0f))
    SlideTransition.CROSSFADE -> Layer(alpha = p.coerceIn(0f, 1f))
    SlideTransition.FLASH -> Layer(alpha = if (p < 0.35f) 0f else 1f)
    SlideTransition.TOSS -> Layer(scale = 0.94f + 0.06f * p) // attendait dessous
    SlideTransition.TABLE -> Layer( // tombe d'en haut, légèrement de biais, et se pose
        translationY = -(1f - p),
        rotationZ = tableTilt(tick) * (1f - p.coerceIn(0f, 1f)),
        elevation = 24f * (1f - p).coerceAtLeast(0f),
    )
    SlideTransition.CUBE -> Layer(originX = if (dir > 0) 0f else 1f, translationX = dir * (1f - p), rotationY = -dir * 90f * (1f - p))
    SlideTransition.FLIP -> Layer(rotationY = -dir * 180f * (1f - p), alpha = if (p < 0.5f) 0f else 1f)
    SlideTransition.PAGE -> Layer(shade = 0.4f * (1f - p)) // la page suivante attend dessous, dans l'ombre
    SlideTransition.DIVE -> Layer(scale = 1.3f - 0.3f * p, alpha = p.coerceIn(0f, 1f), blur = BLUR * (1f - p).coerceAtLeast(0f))
    SlideTransition.IRIS -> Layer(iris = p.coerceIn(0f, 1f))
}

/** Inclinaison (degrés, -7 à +7) d'un tirage « Sur la table », stable pour une diapo. */
fun tableTilt(tick: Int): Float = (abs(tick * 7919) % 15 - 7).toFloat()

private const val BLUR = 40f / 1080f // 40 px sur un écran de 1080 de large
private val STANDARD: Easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f) // FastOutSlowIn
private val BOUNCE = Easing { x -> // atterrissage : dépasse un peu, puis revient
    val c = 1.70158f * 1.2f
    1f + (c + 1f) * (x - 1f) * (x - 1f) * (x - 1f) + c * (x - 1f) * (x - 1f)
}
