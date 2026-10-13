package app.tossit.media

/** Au-delà, remplir couperait trop de l'image (paysage sur écran portrait…) : elle reste entière. */
const val MAX_FILL_ZOOM = 1.6f

/**
 * Zoom de départ d'une image affichée en entier (Fit) dans une zone : celui qui supprime le vide autour,
 * s'il ne dépasse pas [MAX_FILL_ZOOM], sinon 1. Les rapports sont largeur / hauteur.
 */
fun fillZoom(imageAspect: Float, boxAspect: Float): Float {
    if (imageAspect <= 0f || boxAspect <= 0f) return 1f
    val fill = if (imageAspect > boxAspect) imageAspect / boxAspect else boxAspect / imageAspect
    return if (fill <= MAX_FILL_ZOOM) fill else 1f
}
