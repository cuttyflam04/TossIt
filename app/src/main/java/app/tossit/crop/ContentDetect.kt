package app.tossit.crop

/**
 * Rognage intelligent (essai) : cherche l'image contenue dans une capture d'écran.
 *
 * L'image est découpée en [GRID] × [GRID] blocs. Un bloc est « riche » s'il contient beaucoup de couleurs
 * différentes (couleurs réduites à 4 bits par canal) : c'est le cas d'une photo, pas d'un texte ni d'un fond uni
 * d'interface. On garde le plus grand groupe de blocs riches qui se touchent, et on renvoie son cadre
 * [gauche, haut, droite, bas] en fractions. null si rien ne ressort, ou si tout l'écran est déjà une image.
 *
 * ponytail: heuristique sans apprentissage ; une interface très colorée (dégradés, émojis en masse) peut tromper.
 */
fun detectContentRect(pixels: IntArray, width: Int, height: Int): FloatArray? {
    val rich = BooleanArray(GRID * GRID)
    val seen = IntArray(4096) // marque de passage par couleur réduite, évite de vider un tableau à chaque bloc
    var stamp = 0
    for (row in 0 until GRID) for (col in 0 until GRID) {
        stamp++
        var distinct = 0
        for (y in row * height / GRID until (row + 1) * height / GRID) {
            for (x in col * width / GRID until (col + 1) * width / GRID) {
                val c = pixels[y * width + x]
                val q = ((c shr 12) and 0xF00) or ((c shr 8) and 0xF0) or ((c shr 4) and 0xF)
                if (seen[q] != stamp) {
                    seen[q] = stamp
                    distinct++
                }
            }
        }
        rich[row * GRID + col] = distinct >= RICH_COLORS
    }

    // Plus grand groupe de blocs riches (voisins en 8 directions), parcouru en largeur.
    val group = IntArray(GRID * GRID) { -1 }
    var best: IntArray? = null // [colMin, rowMin, colMax, rowMax, taille]
    for (start in rich.indices) {
        if (!rich[start] || group[start] >= 0) continue
        val queue = ArrayDeque<Int>().apply { add(start) }
        group[start] = start
        val box = intArrayOf(GRID, GRID, -1, -1, 0)
        while (queue.isNotEmpty()) {
            val i = queue.removeFirst()
            val r = i / GRID
            val c = i % GRID
            box[0] = minOf(box[0], c); box[1] = minOf(box[1], r); box[2] = maxOf(box[2], c); box[3] = maxOf(box[3], r); box[4]++
            for (dr in -1..1) for (dc in -1..1) {
                val nr = r + dr
                val nc = c + dc
                if (nr !in 0 until GRID || nc !in 0 until GRID) continue
                val n = nr * GRID + nc
                if (rich[n] && group[n] < 0) {
                    group[n] = start
                    queue.add(n)
                }
            }
        }
        if (best == null || box[4] > best[4]) best = box
    }
    val b = best ?: return null
    val cols = b[2] - b[0] + 1
    val rows = b[3] - b[1] + 1
    if (b[4] < MIN_BLOCKS) return null // trop petit : une icône, un émoji
    if (cols >= GRID * 9 / 10 && rows >= GRID * 9 / 10) return null // tout l'écran : rien à rogner
    return floatArrayOf(
        b[0].toFloat() / GRID, b[1].toFloat() / GRID,
        (b[2] + 1).toFloat() / GRID, (b[3] + 1).toFloat() / GRID,
    )
}

private const val GRID = 40
private const val RICH_COLORS = 12
private const val MIN_BLOCKS = 24
