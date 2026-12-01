package org.basadrito.app.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Colores semánticos de estado académico compartidos por las pantallas desktop. Cada función
 * conserva los valores vigentes; unificar tonos es una decisión de diseño aparte.
 */

/** Verde de "al día" usado por tarjetas y chips positivos. */
@Composable
fun positiveColor(): Color =
    if (LocalDarkAppearance.current) Color(0xFF7ADFB8) else Color(0xFF17795A)

/** Verde de logro/meta usado en Promedios. */
@Composable
fun successColor(): Color =
    if (LocalDarkAppearance.current) Color(0xFF63D6A1) else Color(0xFF1E7D53)

/** Tono de asistencia por porcentaje; null = sin datos. */
@Composable
fun attendanceTint(percentage: Double?): Color {
    val palette = LocalGlassPalette.current
    return when {
        percentage == null -> palette.track
        percentage >= 90 ->
            if (LocalDarkAppearance.current) Color(0xFF6FD8B0) else Color(0xFF2FA97C)
        percentage >= 80 -> palette.info
        else -> Color(0xFFF2A03F)
    }
}
