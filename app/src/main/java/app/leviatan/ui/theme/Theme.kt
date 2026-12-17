package app.leviatan.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.leviatan.data.ThemeMode

// Paleta propia: azul de ría profundo + coral.
val Abyss = Color(0xFF0B4F6C)
val Tide = Color(0xFF1C7FA6)
val Coral = Color(0xFFFF7A59)
val Foam = Color(0xFFF4F8FA)
val Night = Color(0xFF0A141C)
val NightSurface = Color(0xFF13212C)
val LiveGreen = Color(0xFF1DB954)

private val LightColors = lightColorScheme(
    primary = Abyss,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDE8F4),
    onPrimaryContainer = Color(0xFF00222F),
    secondary = Coral,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDBD1),
    onSecondaryContainer = Color(0xFF3A0B00),
    background = Foam,
    onBackground = Color(0xFF111C22),
    surface = Color.White,
    onSurface = Color(0xFF111C22),
    surfaceVariant = Color(0xFFE3ECF1),
    onSurfaceVariant = Color(0xFF45555E),
    surfaceContainer = Color(0xFFEDF3F6),
    outline = Color(0xFF8A9AA3),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7CCBEB),
    onPrimary = Color(0xFF003547),
    primaryContainer = Color(0xFF0E4D66),
    onPrimaryContainer = Color(0xFFCDE8F4),
    secondary = Color(0xFFFF9D82),
    onSecondary = Color(0xFF5C1A06),
    secondaryContainer = Color(0xFF7A2F18),
    onSecondaryContainer = Color(0xFFFFDBD1),
    background = Night,
    onBackground = Color(0xFFDDE7ED),
    surface = NightSurface,
    onSurface = Color(0xFFDDE7ED),
    surfaceVariant = Color(0xFF223441),
    onSurfaceVariant = Color(0xFFA9BAC4),
    surfaceContainer = Color(0xFF172732),
    outline = Color(0xFF5E717C),
)

@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun LeviatanTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        content = content,
    )
}

/** Blanco o negro, lo que mejor se lea sobre [background]. */
fun readableOn(background: Color): Color =
    if (background.luminance() > 0.45f) Color(0xFF111111) else Color.White
