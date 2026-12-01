package org.basadrito.app.feature.dashboard

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.basadrito.app.domain.academic.AcademicTask
import org.basadrito.app.domain.academic.CourseModule
import org.basadrito.app.domain.academic.SubmissionState
import org.basadrito.app.domain.courses.CourseSummary

class CourseDetailTest {
    @Test
    fun periodComesFromCourseIdentityRatherThanCurrentDate() {
        assertEquals("2026-II", coursePeriod(CourseSummary(1, "Curso", "26.2.19.084E1A")))
        assertEquals("2025-I", coursePeriod(CourseSummary(2, "25-I ESIS Curso", "")))
        assertNull(coursePeriod(CourseSummary(3, "Curso", "SIN-PERIODO")))
    }

    @Test
    fun assignmentModuleOpensItsTaskWhenTheNameMatches() {
        val task = task(id = 9, name = "  Ensayo: La educación (Parte 2) ")
        val module =
            CourseModule(
                name = "Ensayo: La educación (Parte 2)",
                type = "Tareas",
                url = "https://moodle.test/mod/assign/view.php?id=1",
            )

        assertEquals(task, taskForModule(module, listOf(task)))
    }

    @Test
    fun assignmentModulePrefersThePublishedInstance() {
        val byName = task(id = 4, name = "Tarea de la semana uno")
        val byInstance = task(id = 12, name = "Nombre distinto en el módulo")
        val module =
            CourseModule(
                name = "Nombre distinto en el módulo",
                type = "Tareas",
                url = null,
                instanceId = 12,
                modName = "assign",
            )

        assertEquals(byInstance, taskForModule(module, listOf(byName, byInstance)))
    }

    @Test
    fun nonAssignmentModulesKeepTheirLink() {
        val task = task(id = 9, name = "Lectura 1")
        val link = CourseModule("Lectura 1", "Enlaces", "https://moodle.test/mod/url/view.php?id=2")

        assertNull(taskForModule(link, listOf(task)))
    }

    @Test
    fun ambiguousOrMissingTasksAreNotGuessed() {
        val first = task(id = 1, name = "Tarea de investigación parte A")
        val second = task(id = 2, name = "Tarea de investigación parte B")
        val ambiguous =
            CourseModule(
                "Tarea de investigación",
                "Tareas",
                "https://moodle.test/mod/assign/view.php?id=3",
            )

        // Sin instancia publicada y con dos candidatas que contienen el nombre, no se elige.
        assertNull(taskForModule(ambiguous, listOf(first, second)))
        // Ninguna tarea publicada corresponde al módulo: se conserva el enlace.
        assertNull(taskForModule(ambiguous.copy(name = "Tarea 3"), listOf(first, second)))
    }

    @Test
    fun submittedTasksStillMatchTheirModule() {
        val submitted =
            task(
                id = 5,
                name = "Práctica calificada",
                submission = SubmissionState.SUBMITTED,
                graded = true,
            )
        val module = CourseModule("Práctica calificada", "Tarea", null)

        assertEquals(submitted, taskForModule(module, listOf(submitted)))
    }

    private fun task(
        id: Int,
        name: String,
        submission: SubmissionState = SubmissionState.NEW,
        graded: Boolean? = null,
    ) =
        AcademicTask(
            id = id,
            courseId = 7,
            name = name,
            dueAtEpochSeconds = null,
            opensAtEpochSeconds = null,
            submission = submission,
            graded = graded,
        )
}
