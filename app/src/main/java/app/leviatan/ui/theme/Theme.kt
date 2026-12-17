package app.leviatan.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.leviatan.data.Palette
import app.leviatan.data.ThemeMode

val LiveGreen = Color(0xFF1DB954)

/** Colores originales de cada paleta, para las muestras de Ajustes. */
fun Palette.swatches(): List<Color> = when (this) {
    Palette.VAPORWAVE -> listOf(0xFF3A0CA3, 0xFF7209B7, 0xFFF72585, 0xFFFFB3D1)
    Palette.PINHEIRO -> listOf(0xFF0B2A24, 0xFF15574A, 0xFF2E9E7E, 0xFFB7E7CE)
    Palette.AZULES -> listOf(0xFFABD2FA, 0xFF7692FF, 0xFF1B2CC1, 0xFF3D518C, 0xFF091540)
    Palette.ROJOS -> listOf(0xFFFFF9F2, 0xFFFFCAD0, 0xFFF10222, 0xFF892325, 0xFF250202)
    Palette.BLANCO -> listOf(0xFFFFFFFF, 0xFFEEEEEE, 0xFF9E9E9E, 0xFF111111)
    Palette.NEGRO -> listOf(0xFF000000, 0xFF1C1C1C, 0xFF8A8A8A, 0xFFFFFFFF)
}.map { Color(it) }

private fun c(v: Long) = Color(v)

private fun scheme(palette: Palette, dark: Boolean): ColorScheme = when (palette) {
    Palette.VAPORWAVE -> if (dark) darkColorScheme(
        primary = c(0xFFF72585), onPrimary = Color.White,
        primaryContainer = c(0xFF5A0A92), onPrimaryContainer = c(0xFFFFD9E8),
        secondary = c(0xFFFFB3D1), onSecondary = c(0xFF3A0CA3),
        secondaryContainer = c(0xFF3A0CA3), onSecondaryContainer = c(0xFFFFB3D1),
        background = c(0xFF0F0420), onBackground = c(0xFFF3E8FF),
        surface = c(0xFF1A0A33), onSurface = c(0xFFF3E8FF),
        surfaceVariant = c(0xFF2C1252), onSurfaceVariant = c(0xFFCDB5E8),
        surfaceContainer = c(0xFF1F0C3D), outline = c(0xFF7A5C9E),
    ) else lightColorScheme(
        primary = c(0xFF7209B7), onPrimary = Color.White,
        primaryContainer = c(0xFFFFB3D1), onPrimaryContainer = c(0xFF3A0CA3),
        secondary = c(0xFFF72585), onSecondary = Color.White,
        secondaryContainer = c(0xFFFFD6E7), onSecondaryContainer = c(0xFF5C0030),
        background = c(0xFFFFF5FA), onBackground = c(0xFF1E0B33),
        surface = Color.White, onSurface = c(0xFF1E0B33),
        surfaceVariant = c(0xFFF3E3F0), onSurfaceVariant = c(0xFF5B4566),
        surfaceContainer = c(0xFFFBEAF3), outline = c(0xFF9C85A8),
    )

    Palette.PINHEIRO -> if (dark) darkColorScheme(
        primary = c(0xFFB7E7CE), onPrimary = c(0xFF0B2A24),
        primaryContainer = c(0xFF15574A), onPrimaryContainer = c(0xFFB7E7CE),
        secondary = c(0xFF2E9E7E), onSecondary = Color.White,
        secondaryContainer = c(0xFF15574A), onSecondaryContainer = c(0xFFB7E7CE),
        background = c(0xFF071C18), onBackground = c(0xFFE0F3E9),
        surface = c(0xFF0B2A24), onSurface = c(0xFFE0F3E9),
        surfaceVariant = c(0xFF143D34), onSurfaceVariant = c(0xFFA6CFBD),
        surfaceContainer = c(0xFF0E322B), outline = c(0xFF4F8A78),
    ) else lightColorScheme(
        primary = c(0xFF15574A), onPrimary = Color.White,
        primaryContainer = c(0xFFB7E7CE), onPrimaryContainer = c(0xFF0B2A24),
        secondary = c(0xFF2E9E7E), onSecondary = Color.White,
        secondaryContainer = c(0xFFD3F1E2), onSecondaryContainer = c(0xFF0B2A24),
        background = c(0xFFF2FAF6), onBackground = c(0xFF0B2A24),
        surface = Color.White, onSurface = c(0xFF0B2A24),
        surfaceVariant = c(0xFFDDF1E6), onSurfaceVariant = c(0xFF3C5F55),
        surfaceContainer = c(0xFFE8F6EE), outline = c(0xFF7FA597),
    )

    Palette.AZULES -> if (dark) darkColorScheme(
        primary = c(0xFF7692FF), onPrimary = c(0xFF091540),
        primaryContainer = c(0xFF1B2CC1), onPrimaryContainer = c(0xFFABD2FA),
        secondary = c(0xFFABD2FA), onSecondary = c(0xFF091540),
        secondaryContainer = c(0xFF3D518C), onSecondaryContainer = c(0xFFABD2FA),
        background = c(0xFF060E2C), onBackground = c(0xFFE3EEFD),
        surface = c(0xFF091540), onSurface = c(0xFFE3EEFD),
        surfaceVariant = c(0xFF1A2A5E), onSurfaceVariant = c(0xFFA9BCE6),
        surfaceContainer = c(0xFF0D1B4D), outline = c(0xFF3D518C),
    ) else lightColorScheme(
        primary = c(0xFF1B2CC1), onPrimary = Color.White,
        primaryContainer = c(0xFFABD2FA), onPrimaryContainer = c(0xFF091540),
        secondary = c(0xFF7692FF), onSecondary = c(0xFF091540),
        secondaryContainer = c(0xFFD5E6FC), onSecondaryContainer = c(0xFF091540),
        background = c(0xFFF3F8FF), onBackground = c(0xFF091540),
        surface = Color.White, onSurface = c(0xFF091540),
        surfaceVariant = c(0xFFDCE9FB), onSurfaceVariant = c(0xFF3D518C),
        surfaceContainer = c(0xFFE8F1FD), outline = c(0xFF7D8DB8),
    )

    Palette.ROJOS -> if (dark) darkColorScheme(
        primary = c(0xFFFF4D62), onPrimary = c(0xFF250202),
        primaryContainer = c(0xFF892325), onPrimaryContainer = c(0xFFFFCAD0),
        secondary = c(0xFFFFCAD0), onSecondary = c(0xFF250202),
        secondaryContainer = c(0xFF892325), onSecondaryContainer = c(0xFFFFF9F2),
        background = c(0xFF1A0101), onBackground = c(0xFFFFF9F2),
        surface = c(0xFF250202), onSurface = c(0xFFFFF9F2),
        surfaceVariant = c(0xFF431010), onSurfaceVariant = c(0xFFE8B4B8),
        surfaceContainer = c(0xFF2E0606), outline = c(0xFF8F4A4C),
    ) else lightColorScheme(
        primary = c(0xFFF10222), onPrimary = Color.White,
        primaryContainer = c(0xFFFFCAD0), onPrimaryContainer = c(0xFF250202),
        secondary = c(0xFF892325), onSecondary = Color.White,
        secondaryContainer = c(0xFFFFE3E6), onSecondaryContainer = c(0xFF250202),
        background = c(0xFFFFF9F2), onBackground = c(0xFF250202),
        surface = Color.White, onSurface = c(0xFF250202),
        surfaceVariant = c(0xFFFBE6E2), onSurfaceVariant = c(0xFF6B3436),
        surfaceContainer = c(0xFFFFF0EB), outline = c(0xFFB88486),
    )

    Palette.BLANCO -> lightColorScheme(
        primary = c(0xFF111111), onPrimary = Color.White,
        primaryContainer = c(0xFFEEEEEE), onPrimaryContainer = c(0xFF111111),
        secondary = c(0xFF111111), onSecondary = Color.White,
        secondaryContainer = c(0xFFE0E0E0), onSecondaryContainer = c(0xFF111111),
        background = Color.White, onBackground = c(0xFF111111),
        surface = Color.White, onSurface = c(0xFF111111),
        surfaceVariant = c(0xFFF2F2F2), onSurfaceVariant = c(0xFF555555),
        surfaceContainer = c(0xFFF5F5F5), outline = c(0xFF9E9E9E),
    )

    Palette.NEGRO -> darkColorScheme(
        primary = Color.White, onPrimary = Color.Black,
        primaryContainer = c(0xFF1C1C1C), onPrimaryContainer = Color.White,
        secondary = Color.White, onSecondary = Color.Black,
        secondaryContainer = c(0xFF2A2A2A), onSecondaryContainer = Color.White,
        background = Color.Black, onBackground = Color.White,
        surface = c(0xFF0A0A0A), onSurface = Color.White,
        surfaceVariant = c(0xFF1C1C1C), onSurfaceVariant = c(0xFFAAAAAA),
        surfaceContainer = c(0xFF121212), outline = c(0xFF5A5A5A),
    )
}

/** Blanco y Negro son fijos; las demás paletas siguen el modo elegido. */
@Composable
fun isDark(palette: Palette, mode: ThemeMode): Boolean = when (palette) {
    Palette.BLANCO -> false
    Palette.NEGRO -> true
    else -> when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
}

@Composable
fun LeviatanTheme(palette: Palette, dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme(palette, dark), content = content)
}

/** Blanco o negro, lo que mejor se lea sobre [background]. */
fun readableOn(background: Color): Color =
    if (background.luminance() > 0.45f) Color(0xFF111111) else Color.White
