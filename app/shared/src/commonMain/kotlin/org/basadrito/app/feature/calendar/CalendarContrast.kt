package org.basadrito.app.feature.calendar

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/** Preserve the source hue when possible and make small event text readable on its actual fill. */
internal fun calendarReadableTint(tint: Color, background: Color): Color {
    val base = background.luminance() + .05f
    val neutral = if (1.05f / base >= base / .05f) Color.White else Color.Black
    for (step in 0..10) {
        val ink = if (step == 0) tint else lerp(tint, neutral, step / 10f)
        val text = ink.compositeOver(background).luminance() + .05f
        if (maxOf(text, base) / minOf(text, base) >= 4.5f) return ink
    }
    return neutral
}
