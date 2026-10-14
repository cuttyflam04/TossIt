package app.tossit.slideshow

import kotlin.random.Random

/** Transitions du diaporama. [durationMs] : durée du passage d'une diapo à la suivante. */
enum class SlideTransition(val durationMs: Int) {
    RANDOM(0),
    TOSS(600), // la photo est jetée, inclinée, à gauche ou à droite au hasard, et dévoile la suivante
    TABLE(700), // la suivante tombe sur la précédente, comme un tirage sur une table
    CUBE(750),
    FLIP(650),
    PAGE(850), // page de livre qui tourne autour de sa reliure
    DIVE(750), // plongée dans la photo, la suivante émerge du flou
    IRIS(700),
    FLASH(450),
    CROSSFADE(700),
    FADE(700), // par le noir
    NONE(0),
    ;

    companion object {
        /** Celles que « Au hasard » tire : les signatures et les spectaculaires. */
        val LIVELY = listOf(TOSS, TABLE, CUBE, FLIP, PAGE, DIVE, IRIS, FLASH)
    }
}

/** Une transition vivante au hasard, jamais deux fois la même d'affilée. */
fun pickTransition(previous: SlideTransition?, random: Random): SlideTransition =
    SlideTransition.LIVELY.filter { it != previous }.random(random)

/** Mouvement lent (Ken Burns) d'une diapo : zoom de [fromScale] à [toScale], glissement de ([panX], [panY]) en fraction de taille. */
data class KenBurns(val fromScale: Float, val toScale: Float, val panX: Float, val panY: Float)

/** Tiré de [tick] : stable pour une même diapo (pas de saut à la recomposition), varié d'une diapo à l'autre. */
fun kenBurns(tick: Int): KenBurns {
    val r = Random(tick * 7919 + 17)
    return KenBurns(1f, 1.08f + r.nextFloat() * 0.06f, (r.nextFloat() - 0.5f) * 0.08f, (r.nextFloat() - 0.5f) * 0.08f)
}
