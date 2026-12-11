package org.basadrito.app.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

enum class AppColorPalette(val label: String, val light: Color, val dark: Color) {
    DEFAULT("Predeterminada", Color(0xFF6D4AFF), Color(0xFF6D4AFF)),
    OCEAN("Océano", Color(0xFF00647D), Color(0xFF67D5F0)),
    FOREST("Bosque", Color(0xFF24694E), Color(0xFF7BDDAD)),
    CORAL("Coral", Color(0xFFA14038), Color(0xFFFFAAA0));

    companion object {
        fun fromPreference(value: String?): AppColorPalette =
            entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}

internal fun AppColorPalette.glass(darkMode: Boolean): GlassPalette {
    val defaults = if (darkMode) DarkGlass else LightGlass
    if (this == AppColorPalette.DEFAULT) return defaults

    val accent = if (darkMode) dark else light
    val background = if (darkMode) Color(0xFF080D13) else Color(0xFFF8FBFD)
    val surface = if (darkMode) Color(0xFF101821) else Color.White
    val ink = if (darkMode) Color.White else Color(0xFF101923)
    val neutral = if (darkMode) Color(0xFFB8C7D1) else Color(0xFF465A68)
    val base = lerp(background, accent, 0.04f)
    val panel = lerp(surface, accent, 0.035f)
    val raised = lerp(surface, accent, 0.08f)
    val line = lerp(panel, if (darkMode) Color(0xFFA2B4C5) else Color(0xFF6C8392), 0.25f)
    val soft = lerp(panel, accent, if (darkMode) 0.18f else 0.12f)
    return defaults.copy(
        base = base,
        panel = panel,
        panelBorder = line,
        pill = raised,
        card = panel,
        cardBorder = line,
        strong = lerp(ink, accent, 0.04f),
        muted = lerp(neutral, accent, 0.06f),
        faint = lerp(neutral, accent, 0.10f),
        accent = accent,
        accentSoft = soft,
        info = accent,
        indigo = light,
        track = line,
        meshWarm = lerp(base, accent, if (darkMode) 0.28f else 0.20f),
        meshRed = lerp(base, accent, if (darkMode) 0.15f else 0.11f),
        meshDeep = base,
        onAccent = if (darkMode) background else Color.White,
        glow = accent.copy(alpha = defaults.glow.alpha),
        cardTop = raised,
        cardBottom = panel,
        cardBorderTop = line,
        cardBorderBottom = line,
        pillTop = raised,
        pillBottom = panel,
    )
}

internal fun ColorScheme.withPalette(colors: GlassPalette): ColorScheme =
    copy(
        primary = colors.accent,
        onPrimary = colors.onAccent,
        primaryContainer = colors.accentSoft,
        onPrimaryContainer = colors.strong,
        secondary = colors.muted,
        onSecondary = colors.panel,
        secondaryContainer = colors.accentSoft,
        onSecondaryContainer = colors.strong,
        tertiary = colors.info,
        onTertiary = colors.onAccent,
        tertiaryContainer = colors.accentSoft,
        onTertiaryContainer = colors.strong,
        background = colors.base,
        onBackground = colors.strong,
        surface = colors.panel,
        onSurface = colors.strong,
        surfaceVariant = colors.accentSoft,
        onSurfaceVariant = colors.muted,
        surfaceTint = colors.accent,
        surfaceBright = colors.cardTop,
        surfaceDim = colors.base,
        surfaceContainerLowest = colors.base,
        surfaceContainerLow = colors.cardBottom,
        surfaceContainer = colors.card,
        surfaceContainerHigh = colors.cardTop,
        surfaceContainerHighest = colors.accentSoft,
        outline = colors.panelBorder,
        outlineVariant = colors.cardBorder,
        inverseSurface = colors.strong,
        inverseOnSurface = colors.panel,
        inversePrimary = colors.indigo,
    )
