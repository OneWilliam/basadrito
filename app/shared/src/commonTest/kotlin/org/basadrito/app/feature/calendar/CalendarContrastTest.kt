package org.basadrito.app.feature.calendar

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CalendarContrastTest {
    @Test
    fun calendarLabelKeepsEnoughContrastOverRegularAndSelectedDays() {
        val accents = listOf(
            Color(0xFF3E72C9), Color(0xFF177A58), Color(0xFF9C5A0E),
            Color(0xFF6656D9), Color(0xFFC63F5C), Color(0xFF4C86E9),
            Color(0xFFF25D7D), Color(0xFF29C2D6), Color(0xFFF2A03F),
            Color(0xFF7B6CF0), Color(0xFF49C79A),
        )
        val days = listOf(
            Color(0xFF161114), Color(0xFF39171E),
            Color(0xFFFFFFFF), Color(0xFFFFE3E2),
        )
        for (day in days) {
            for (accent in accents) {
                val fill = accent.copy(alpha = .14f).compositeOver(day)
                val ink = calendarReadableTint(accent, fill)
                val inkLuma = ink.compositeOver(fill).luminance() + .05f
                val fillLuma = fill.luminance() + .05f
                assertTrue(maxOf(inkLuma, fillLuma) / minOf(inkLuma, fillLuma) >= 4.5f)
            }
        }
    }

    @Test
    fun keepsAccentsThatAlreadyPass() {
        val blue = Color(0xFF29C2D6)
        assertEquals(blue, calendarReadableTint(blue, Color(0xFF161114)))
    }
}
