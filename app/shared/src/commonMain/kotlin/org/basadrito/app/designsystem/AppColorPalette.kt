package org.basadrito.app.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

@ConsistentCopyVisibility
data class AppColorPalette
private constructor(
    val name: String,
    val label: String,
    val light: Color,
    val dark: Color,
    val hue: Int,
    val saturation: Int,
    val tint: Int,
) {
    val custom
        get() = name.startsWith("CUSTOM:")

    companion object {
        val DEFAULT =
            AppColorPalette(
                "DEFAULT",
                "Predeterminada",
                Color(0xFFAC1832),
                Color(0xFFFF807B),
                352,
                82,
                4,
            )
        val OCEAN =
            AppColorPalette("OCEAN", "Océano", Color(0xFF00647D), Color(0xFF67D5F0), 192, 85, 4)
        val FOREST =
            AppColorPalette("FOREST", "Bosque", Color(0xFF24694E), Color(0xFF7BDDAD), 156, 52, 4)
        val CORAL =
            AppColorPalette("CORAL", "Coral", Color(0xFFA14038), Color(0xFFFFAAA0), 5, 70, 4)
        val entries = listOf(DEFAULT, OCEAN, FOREST, CORAL)

        fun custom(hue: Int, saturation: Int, tint: Int): AppColorPalette {
            require(hue in 0..359 && saturation in 0..100 && tint in 0..12)
            fun shade(lightness: Int) =
                Color.hsl(hue.toFloat(), saturation / 100f, lightness / 100f)
            // Deja margen para el tinte de las superficies y el texto sobre el botón.
            val light = (45 downTo 0).first { shade(it).luminance() <= .118f }
            val dark = (65..100).first { shade(it).luminance() >= .45f }
            return AppColorPalette(
                "CUSTOM:$hue:$saturation:$tint",
                "Personalizada",
                shade(light),
                shade(dark),
                hue,
                saturation,
                tint,
            )
        }

        fun fromPreference(value: String?): AppColorPalette {
            entries
                .firstOrNull { it.name == value }
                ?.let {
                    return it
                }
            if (value == null || !value.startsWith("CUSTOM:")) return DEFAULT
            val parts = value.split(':')
            if (parts.size != 4) return DEFAULT
            return runCatching { custom(parts[1].toInt(), parts[2].toInt(), parts[3].toInt()) }
                .getOrDefault(DEFAULT)
        }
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
    val base = lerp(background, accent, tint / 100f)
    val panel = lerp(surface, accent, tint * .00875f)
    val raised = lerp(surface, accent, tint * .00875f + .045f)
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
        indigo = accent,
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
