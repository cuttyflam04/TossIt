package app.tossit.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/*
 * Deux couleurs par thème. Contrastes vérifiés (WCAG AA) :
 * - clair : orange #CC4A00 sur blanc 4,6:1, blanc sur orange 4,6:1 ;
 * - sombre : violet #A78BFA sur noir 7,7:1, encre #1E0B47 sur violet 7,7:1.
 * L'orange vif #FF6A00 (2,9:1 sur blanc) est réservé au logo et aux aplats sans texte.
 */
val BrandOrange = Color(0xFFFF6A00)
private val Orange = Color(0xFFCC4A00)
private val Violet = Color(0xFFA78BFA)

private val LightColors = lightColorScheme(
    primary = Orange,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE4D3),
    onPrimaryContainer = Color(0xFF4A1A00),
    secondaryContainer = Color(0xFFFFE4D3),
    onSecondaryContainer = Color(0xFF4A1A00),
    background = Color.White,
    onBackground = Color.Black,
    surface = Color.White,
    onSurface = Color.Black,
    onSurfaceVariant = Color(0xFF5C5C5C), // 6,7:1 sur blanc
    outline = Color(0xFF8A8A8A),
    outlineVariant = Color(0xFFE2E2E2),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF7F7F7),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFF1F1F1),
    surfaceContainerHighest = Color(0xFFEAEAEA),
    error = Color(0xFFB3261E),
)

private val DarkColors = darkColorScheme(
    primary = Violet,
    onPrimary = Color(0xFF1E0B47),
    primaryContainer = Color(0xFF2E1D5C),
    onPrimaryContainer = Color(0xFFE9DDFF),
    secondaryContainer = Color(0xFF2E1D5C),
    onSecondaryContainer = Color(0xFFE9DDFF),
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    onSurfaceVariant = Color(0xFFB4B4B4), // 9,9:1 sur noir
    outline = Color(0xFF777777),
    outlineVariant = Color(0xFF2A2A2A),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF111111),
    surfaceContainer = Color.Black,
    surfaceContainerHigh = Color(0xFF1B1B1B),
    surfaceContainerHighest = Color(0xFF242424),
    error = Color(0xFFF2B8B5),
)

/** Mouvement : une courbe d'arrivée et une de départ, trois durées, partout dans l'app. */
object Motion {
    val Enter = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f) // décélération marquée
    val Exit = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f) // accélération marquée
    const val SHORT = 200
    const val MEDIUM = 300
    const val LONG = 500
}

@Composable
fun TossItTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
}
