package org.basadrito.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate
import kotlinx.coroutines.flow.flowOf
import org.basadrito.app.designsystem.BasadritoTheme
import org.basadrito.app.designsystem.ThemeMode
import org.basadrito.app.domain.calendar.CalendarEvent
import org.basadrito.app.domain.calendar.CalendarFeed
import org.basadrito.app.domain.calendar.CalendarMonth
import org.basadrito.app.domain.calendar.CalendarOrigin
import org.basadrito.app.domain.calendar.CalendarRepository
import org.basadrito.app.domain.calendar.institutionToday
import org.basadrito.app.feature.calendar.CalendarRoute
import org.basadrito.app.feature.calendar.CalendarViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MobileCalendarContrastTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun compactWeekUsesThemeColorsWithoutInheritingAmbientInk() {
        val date = institutionToday()
        val today = LocalDate.parse(date)
        val month = listOf(
            "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
            "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre",
        )[today.monthValue - 1]
        val weekday = listOf(
            "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo",
        )[today.dayOfWeek.value - 1]
        val repository =
            object : CalendarRepository {
                override fun observe(month: CalendarMonth) =
                    flowOf(
                        CalendarFeed(
                            events = listOf(
                                CalendarEvent(
                                    "test-calendar",
                                    "Clase de prueba",
                                    "",
                                    date,
                                    "08:40",
                                    CalendarOrigin.CLASS,
                                    endTime = "10:20",
                                )
                            ),
                        )
                    )

                override suspend fun refresh(month: CalendarMonth, refreshTasks: Boolean) = Unit
            }
        var mode by mutableStateOf(ThemeMode.DARK)
        var onSurface = Color.Unspecified
        var onSurfaceVariant = Color.Unspecified
        var onPrimary = Color.Unspecified
        compose.setContent {
            BasadritoTheme(mode) {
                val scheme = MaterialTheme.colorScheme
                SideEffect {
                    onSurface = scheme.onSurface
                    onSurfaceVariant = scheme.onSurfaceVariant
                    onPrimary = scheme.onPrimary
                }
                // Calendar overlays do not always have a themed Surface providing their ink.
                CompositionLocalProvider(LocalContentColor provides Color.Black) {
                    Box(Modifier.width(360.dp).fillMaxHeight()) {
                        CalendarRoute({ CalendarViewModel(repository) }, {})
                    }
                }
            }
        }

        for (theme in listOf(ThemeMode.DARK, ThemeMode.LIGHT)) {
            compose.runOnIdle { mode = theme }
            compose.waitForIdle()
            assertEquals("$theme month caption", onSurface, textColor("$month ${today.year}"))
            assertEquals("$theme agenda title", onSurface, textColor("$weekday ${today.dayOfMonth}"))
            assertEquals("$theme start time", onSurface, textColor("08:40"))
            assertEquals("$theme end time", onSurfaceVariant, textColor("10:20"))
            assertEquals("$theme selected day", onPrimary, textColor(date.takeLast(2)))
        }
    }

    private fun textColor(text: String): Color {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single().layoutInput.style.color
    }
}
