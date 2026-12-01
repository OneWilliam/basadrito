package org.basadrito.app.domain.academic

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import org.basadrito.app.domain.courses.CourseSummary

class CourseScheduleTest {
    @Test
    fun nextWeekIsUsedWhenThisWeeksClassHasFinished() {
        val course = CourseSummary(1, "26-II ESIS DISEÑO-A", "26.2.19.084E1A")
        val past =
            AcademicClass(
                "19.084E1 - DISEÑO",
                "Aula",
                "Viernes",
                "08:00",
                "10:00",
                "2026-10-23T08:00:00",
                "2026-10-23T10:00:00",
            )
        val future = past.copy(startIso = "2026-10-30T08:00:00", endIso = "2026-10-30T10:00:00")
        val now = Instant.parse("2026-10-23T17:00:00Z")
        assertTrue(matchesAcademicCourse(course, past.course))
        assertEquals(
            listOf(past, future),
            matchingCourseClasses(course, listOf(course), listOf(past, future)),
        )
        assertEquals(future, nextAcademicClass(course, listOf(course), listOf(past, future), now))
        assertNull(
            nextAcademicClass(course, listOf(course, course.copy(id = 2)), listOf(future), now)
        )
        assertNull(
            nextAcademicClass(
                course,
                listOf(course),
                listOf(future.copy(endIso = future.startIso)),
                now,
            )
        )
    }
}
