package app.tossit.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Jeu d'icônes de TossIt, dessiné ici sur une grille de 24 : trait de 2, extrémités arrondies.
 * Sans dépendance (material-icons n'est pas dans la liste autorisée). Teintées par Icon(tint).
 */
object TossItIcons {
    val Shuffle = stroke("shuffle", "M3 6h3c4.5 0 5.5 12 10 12h5", "M3 18h3c4.5 0 5.5-12 10-12h5", "M18 3l3 3-3 3", "M18 15l3 3-3 3")
    val Heart = stroke("heart", HEART)
    val HeartFilled = filled("heart_filled", HEART)
    val Play = filled("play", "M7 4.8v14.4c0 .8.9 1.3 1.6.8l11-7.2c.6-.4.6-1.2 0-1.6l-11-7.2C7.9 3.5 7 4 7 4.8z")
    val Settings = stroke("settings", "M4 6h9", "M17 6h3", "M15 4v4", "M4 12h3", "M11 12h9", "M9 10v4", "M4 18h11", "M19 18h1", "M17 16v4")
    val Folder = stroke("folder", "M3 7.5A2.5 2.5 0 0 1 5.5 5H9l2 2.5h7.5A2.5 2.5 0 0 1 21 10v7.5a2.5 2.5 0 0 1-2.5 2.5h-13A2.5 2.5 0 0 1 3 17.5z")
    val Grid = stroke("grid", "M4 4h6v6H4z", "M14 4h6v6h-6z", "M4 14h6v6H4z", "M14 14h6v6h-6z")
    val Single = stroke("single", "M6.5 4h11A2.5 2.5 0 0 1 20 6.5v11a2.5 2.5 0 0 1-2.5 2.5h-11A2.5 2.5 0 0 1 4 17.5v-11A2.5 2.5 0 0 1 6.5 4z")
    val Share = stroke("share", "M12 3v12", "M7 8l5-5 5 5", "M5 13v5.5A2.5 2.5 0 0 0 7.5 21h9a2.5 2.5 0 0 0 2.5-2.5V13")
    val Crop = stroke("crop", "M6 2v14a2 2 0 0 0 2 2h14", "M2 6h14a2 2 0 0 1 2 2v14")
    val Info = stroke("info", "M21 12a9 9 0 1 1-18 0a9 9 0 1 1 18 0z", "M12 11v6", "M12 7.5v.5")
    val Check = stroke("check", "M5 12.5l4.5 4.5L19 7.5")
    val Plus = stroke("plus", "M12 5v14", "M5 12h14")
    val Close = stroke("close", "M6 6l12 12", "M18 6L6 18")
    val Back = stroke("back", "M20 12H5", "M11 6l-6 6 6 6")
    val Previous = stroke("previous", "M18 6.5v11L9.5 12z", "M6 6v12")
    val Next = stroke("next", "M6 6.5v11l8.5-5.5z", "M18 6v12")
    val Pause = stroke("pause", "M8 5v14", "M16 5v14")
    val Pin = stroke("pin", "M9 3.5h6l-1 6.5 3.5 3.5h-11L10 10z", "M12 13.5V21")
    val Photo = stroke("photo", "M6.5 4h11A2.5 2.5 0 0 1 20 6.5v11a2.5 2.5 0 0 1-2.5 2.5h-11A2.5 2.5 0 0 1 4 17.5v-11A2.5 2.5 0 0 1 6.5 4z", "M4.5 17l5-5.5 4 4 2.5-2.5 3.5 3.5", "M15.5 8.5h.01")
    val Video = stroke("video", "M5.5 6h8A2.5 2.5 0 0 1 16 8.5v7a2.5 2.5 0 0 1-2.5 2.5h-8A2.5 2.5 0 0 1 3 15.5v-7A2.5 2.5 0 0 1 5.5 6z", "M16 10.5l5-3v9l-5-3")
    val All = stroke("all", "M8 3.5h10A2.5 2.5 0 0 1 20.5 6v10", "M6 7h10A2.5 2.5 0 0 1 18.5 9.5v9A2.5 2.5 0 0 1 16 21H6a2.5 2.5 0 0 1-2.5-2.5v-9A2.5 2.5 0 0 1 6 7z")
    val SoundOn = stroke("sound_on", "M4 9.5h3.5L12 5.5v13l-4.5-4H4z", "M15.5 9a4 4 0 0 1 0 6", "M18 6.5a7.5 7.5 0 0 1 0 11")
    val SoundOff = stroke("sound_off", "M4 9.5h3.5L12 5.5v13l-4.5-4H4z", "M16 9.5l5 5", "M21 9.5l-5 5")
    val Search = stroke("search", "M17.5 10.5a7 7 0 1 1-14 0a7 7 0 1 1 14 0z", "M15.5 15.5L21 21")
    val Trash =stroke("trash", "M4 7h16", "M10 11v6", "M14 11v6", "M6 7l1 12.5A1.5 1.5 0 0 0 8.5 21h7a1.5 1.5 0 0 0 1.5-1.5L18 7", "M9 7V4.5A1.5 1.5 0 0 1 10.5 3h3A1.5 1.5 0 0 1 15 4.5V7")
    val Eye =stroke("eye", "M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z", "M15 12a3 3 0 1 1-6 0a3 3 0 1 1 6 0z")
    val Hidden = stroke("hidden", "M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z", "M15 12a3 3 0 1 1-6 0a3 3 0 1 1 6 0z", "M4 4l16 16")
    val Reset =stroke("reset", "M4 12a8 8 0 1 0 2.4-5.7", "M4 4v4.5h4.5")
    val Lock =stroke("lock", "M6.5 11h11a1.5 1.5 0 0 1 1.5 1.5v6a1.5 1.5 0 0 1-1.5 1.5h-11A1.5 1.5 0 0 1 5 18.5v-6A1.5 1.5 0 0 1 6.5 11z", "M8 11V8a4 4 0 0 1 8 0v3")
    val Warning =stroke("warning", "M12 4l9 16H3z", "M12 10v4", "M12 17v.5")
}

private const val HEART =
    "M12 20s-7.5-4.6-9.2-9.4C1.6 7.3 3.6 4 6.9 4c2.2 0 3.6 1.3 5.1 3.2C13.5 5.3 14.9 4 17.1 4c3.3 0 5.3 3.3 4.1 6.6C19.5 15.4 12 20 12 20z"

private fun build(name: String, filled: Boolean, paths: Array<out String>): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach {
            addPath(
                pathData = addPathNodes(it),
                fill = if (filled) SolidColor(Color.Black) else null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

private fun stroke(name: String, vararg paths: String) = build(name, filled = false, paths)
private fun filled(name: String, vararg paths: String) = build(name, filled = true, paths)
