package org.basadrito.app.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertTrue

class ThemeContrastTest {
    @Test
    fun darkTextRolesAndLightInputsRemainLegible() {
        val dark = DarkColorScheme
        for ((foreground, background) in
            listOf(
                dark.onBackground to dark.background,
                dark.onSurface to dark.surface,
                dark.onSurfaceVariant to dark.surface,
                dark.onPrimary to dark.primary,
                dark.onErrorContainer to dark.errorContainer,
                LoginColors.fieldText to LoginColors.fieldSurface,
                LoginColors.fieldHint to LoginColors.fieldSurface,
            )) {
            assertTrue(contrast(foreground, background) >= 4.5f)
        }
    }

    /** Los paneles glass se dibujan sobre la malla, así que el texto se mide contra la base. */
    @Test
    fun glassTextRolesStayLegibleOnBothThemes() {
        for (palette in listOf(DarkGlass, LightGlass)) {
            for (foreground in listOf(palette.strong, palette.muted, palette.faint)) {
                assertTrue(
                    contrast(foreground, palette.base) >= 4.5f,
                    "Texto glass ilegible: $foreground sobre ${palette.base}",
                )
            }
            // El acento se usa en formas e iconos (WCAG 1.4.11 pide 3:1); el blanco
            // sobre el coral del mockup no alcanza 4.5:1, así que no se usa para texto denso.
            assertTrue(
                contrast(palette.onAccent, palette.accent) >= 3f,
                "El acento no alcanza 3:1 con su contenido",
            )
        }
    }

    private fun contrast(a: Color, b: Color): Float =
        (maxOf(a.luminance(), b.luminance()) + .05f) / (minOf(a.luminance(), b.luminance()) + .05f)
}
