package org.basadrito.app.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Tokens de Figma (nodo 932:2453). El acento de producto es violeta #6d4aff.
private val LightColorScheme =
    lightColorScheme(
        primary = Color(0xFF6D4AFF),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE9E5FF),
        onPrimaryContainer = Color(0xFF2A1B5E),
        secondary = Color(0xFF667085),
        onSecondary = Color.White,
        background = Color(0xFFF7F9FC),
        onBackground = Color(0xFF111827),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF111827),
        surfaceVariant = Color(0xFFE9E5FF),
        onSurfaceVariant = Color(0xFF667085),
        outline = Color(0xFFE0E0E4),
        outlineVariant = Color(0xFFE8ECF2),
        error = Color(0xFFD92D20),
        onError = Color.White,
        errorContainer = Color(0xFFFEE4E2),
        onErrorContainer = Color(0xFF7A271A),
    )

// Colección Colores / Light and Dark. Las pantallas consumen roles, no hex directos.
// Tokens de Figma (nodo 1064:2420): fondo #060b14, tarjeta #10111a, borde #28364a.
val DarkColorScheme =
    darkColorScheme(
        primary = Color(0xFF6D4AFF),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFF201B38),
        onPrimaryContainer = Color(0xFFB8A5FF),
        background = Color(0xFF05060F),
        onBackground = Color(0xFFF7F9FC),
        surface = Color(0xFF10111A),
        onSurface = Color(0xFFF7F9FC),
        surfaceContainer = Color(0xFF14151F),
        surfaceVariant = Color(0xFF201B38),
        onSurfaceVariant = Color(0xFF9AA9BF),
        outline = Color(0xFF28364A),
        outlineVariant = Color(0xFF2B2D3A),
        error = Color(0xFFFF6B5E),
        onError = Color(0xFF3A0B06),
        errorContainer = Color(0xFF4A1D18),
        onErrorContainer = Color(0xFFFFDAD4),
    )

val LocalDarkAppearance = staticCompositionLocalOf { false }
internal val LocalAppColorPalette = staticCompositionLocalOf { AppColorPalette.DEFAULT }

/** Special roles for the light inputs shown in the dark login diseño. */
object LoginColors {
    val fieldText = Color(0xFF141416)
    val fieldSurface = Color(0xFFF7F3F2)
    val fieldHint = Color(0xFF746B69)
}

@Composable
fun BasadritoTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    onDarkChanged: (Boolean) -> Unit = {},
    appearance: AppearancePreferences? = null,
    content: @Composable () -> Unit,
) {
    val dark =
        when (mode) {
            ThemeMode.SYSTEM -> isSystemInDarkTheme()
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
        }
    val palette = appearance?.colorPalette?.collectAsState()?.value ?: AppColorPalette.DEFAULT
    SideEffect { onDarkChanged(dark) }
    val glass = remember(dark, palette) { palette.glass(dark) }
    val scheme =
        remember(dark, palette) {
            val default = if (dark) DarkColorScheme else LightColorScheme
            if (palette == AppColorPalette.DEFAULT) default else default.withPalette(glass)
        }
    CompositionLocalProvider(
        LocalDarkAppearance provides dark,
        LocalAppColorPalette provides palette,
        LocalAppearancePreferences provides appearance,
        LocalGlassPalette provides glass,
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = basadritoTypography(),
            content = content,
        )
    }
}
