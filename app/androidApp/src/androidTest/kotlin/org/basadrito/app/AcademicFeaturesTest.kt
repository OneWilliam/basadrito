package org.basadrito.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import java.io.File
import kotlinx.coroutines.flow.*
import org.basadrito.app.designsystem.BasadritoTheme
import org.basadrito.app.designsystem.ThemeMode
import org.basadrito.app.domain.academic.*
import org.basadrito.app.domain.auth.*
import org.basadrito.app.domain.calendar.*
import org.basadrito.app.domain.courses.*
import org.basadrito.app.feature.auth.AuthUiState
import org.basadrito.app.feature.calendar.CalendarViewModel
import org.basadrito.app.feature.dashboard.DashboardViewModel
import org.basadrito.app.navigation.AppNavigation
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AcademicFeaturesTest {
    @get:Rule val compose = createComposeRule()
    private val items = MutableStateFlow(emptyList<PersonalItem>())
    private val personal = object : PersonalAgendaRepository {
        override fun observe() = items
        override suspend fun save(item: PersonalItem): Result<Unit> {
            val saved = item.copy(id = item.id.ifBlank { "fixture-id" })
            items.update { it.filterNot { row -> row.id == saved.id } + saved }
            return Result.success(Unit)
        }
        override suspend fun delete(id: String): Result<Unit> { items.update { it.filterNot { row -> row.id == id } }; return Result.success(Unit) }
    }
    private fun render(mode: ThemeMode = ThemeMode.SYSTEM, withNotices: Boolean = false) {
        val courses = object : CoursesRepository {
            override suspend fun getCourses() = Result.success(listOf(CourseSummary(1, "26-II ESIS Curso fixture-A F2", "26.2.19.01401A")))
        }
        val academic = object : AcademicRepository {
            override fun observe() = flowOf(AcademicFeed(AcademicSnapshot(credits = CreditProgress(4.0, 10.0),
                attendance = listOf(CourseAttendance("19.01401 Curso fixture (A)", 8, 10)),
                classes = listOf(AcademicClass("19.01401 Curso fixture (A)", "Aula fixture", "Lunes", "08:00", "10:00", "2026-10-19T08:00:00", "2026-10-19T10:00:00")),
                teachers = mapOf(1 to "Docente fixture"),
                tasks = if (withNotices) listOf(AcademicTask(7, 1, "Entrega fixture", kotlin.time.Clock.System.now().epochSeconds + 3600,
                    null, SubmissionState.NEW, false)) else null)))
            override suspend fun refresh(initial: Boolean) = Unit
        }
        val calendar = object : CalendarRepository {
            override fun observe(month: CalendarMonth) = items.map { own -> CalendarFeed(events = own.mapNotNull { item -> item.date?.let {
                CalendarEvent("personal:${item.id}", item.title, item.description, it, item.time, CalendarOrigin.PERSONAL_TASK, item.completed)
            } }, hasSchedule = true, hasTasks = true) }
            override suspend fun refresh(month: CalendarMonth, refreshTasks: Boolean) = Unit
        }
        compose.setContent { BasadritoTheme(mode) {
            AppNavigation(AuthUiState(access = PortalAccess(StudentIdentity("fixture", "Estudiante"), true, org.basadrito.app.domain.auth.AccountId("fixture-account"))), {}, {}, {}, {},
                { DashboardViewModel(courses, academic = academic, personal = personal) }, {},
                createCalendarViewModel = { CalendarViewModel(calendar, personal) })
        } }
    }
    @Test fun compactHomeExpandsAttendanceAndOpensNotifications() {
        render(ThemeMode.LIGHT)
        compose.onNodeWithText("4 / 10 créditos").assertIsDisplayed()
        val summary = compose.onNodeWithTag("home-summary").getUnclippedBoundsInRoot()
        assertTrue((summary.bottom - summary.top).value < 240)
        capture("home-compact-light.png")
        compose.onNodeWithContentDescription("Expandir dashboard").performClick()
        compose.onNodeWithText("Asistencias").assertIsDisplayed()
        compose.onNodeWithText("80 %").assertIsDisplayed()
        compose.onNodeWithText("Promedio ponderado").assertIsDisplayed()
        capture("home-expanded-light.png")
        compose.onNodeWithContentDescription("Contraer dashboard").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Notificaciones", useUnmergedTree = true).performClick()
        compose.onNodeWithText("No hay notificaciones disponibles.").assertIsDisplayed()
        capture("home-notifications-light.png")
        compose.onNodeWithContentDescription("Cerrar notificaciones").performClick()
        compose.onNodeWithText("Dashboard académico").assertIsDisplayed()
        compose.onNodeWithContentDescription("Cursos").performClick()
        compose.onNodeWithContentDescription("Lunes: con clase").assertIsSelected()
        compose.onNodeWithContentDescription("Martes: sin clase").assertIsNotSelected()
        compose.onNodeWithText("Aula fixture").assertIsDisplayed()
        compose.onNodeWithText("80 %").assertIsDisplayed()
        capture("courses-academic-light.png")
    }
    @Test fun notificationsFilterAndReadStateWorkAcrossReopening() {
        render(ThemeMode.DARK, withNotices = true)
        compose.onNodeWithContentDescription("Notificaciones", useUnmergedTree = true).performClick()
        compose.onNodeWithText("1 sin leer").assertIsDisplayed()
        compose.onNodeWithText("Marcar todas como leídas").performClick()
        compose.onNodeWithText("0 sin leer").assertIsDisplayed()
        capture("home-notifications-dark.png")
        compose.onNodeWithText("Avisos").performClick()
        compose.onNodeWithText("No hay notificaciones disponibles.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Cerrar notificaciones").performClick()
        compose.onNodeWithContentDescription("Notificaciones", useUnmergedTree = true).performClick()
        compose.onNodeWithText("0 sin leer").assertIsDisplayed()
    }
    @Test fun dashboardShowsCreditValuesAndPersonalTasksCanBeCreatedCompletedAndEditedFromCalendar() {
        render()
        compose.onNodeWithText("4 / 10 créditos").assertIsDisplayed()
        capture("feature-home-test.png")
        compose.onNodeWithText("Agregar tarea").performScrollTo().performClick()
        compose.onNodeWithText("Título").performTextInput("Tarea propia fixture")
        compose.onNodeWithText("Fecha (AAAA-MM-DD)").performTextInput(institutionToday())
        compose.onNodeWithText("Guardar").performClick()
        compose.onNodeWithText("Tarea propia fixture").performScrollTo().assertIsDisplayed()
        compose.onAllNodes(isToggleable()).onFirst().performClick()
        compose.runOnIdle { assertTrue(items.value.single().completed) }
        compose.onNodeWithContentDescription("Calendario").performClick()
        capture("feature-calendar-test.png")
        compose.onNodeWithText("Tarea propia fixture").performScrollTo().performClick()
        compose.onNodeWithText("Título").performTextReplacement("Tarea editada fixture")
        compose.onNodeWithText("Guardar").performClick()
        compose.onNodeWithText("Tarea editada fixture").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Inicio").performClick()
        compose.onNodeWithText("Tarea editada fixture").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertTrue(items.value.single().completed) }
    }
    private fun capture(name: String) {
        compose.waitForIdle()
        // The platform dialog window fades independently of Compose's test clock.
        if (name.contains("notifications")) android.os.SystemClock.sleep(350)
        File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, name).outputStream().use {
            val bitmap = if (name.contains("notifications")) InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
                else compose.onRoot().captureToImage().asAndroidBitmap()
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
