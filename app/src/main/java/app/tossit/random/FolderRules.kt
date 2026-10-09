package app.tossit.random

/**
 * Android n'accepte une photo que sous DCIM/ et Pictures/, une vidéo aussi sous Movies/
 * (« allowed directories are [DCIM, Pictures] » vu sur l'appareil). Sert à ne proposer que les dossiers possibles.
 */
fun folderAccepts(relativePath: String, isVideo: Boolean): Boolean {
    val root = relativePath.substringBefore('/')
    val allowed = if (isVideo) listOf("DCIM", "Movies", "Pictures") else listOf("DCIM", "Pictures")
    return allowed.any { it.equals(root, ignoreCase = true) }
}
