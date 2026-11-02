package org.basadrito.app

import org.basadrito.app.feature.dashboard.*
import org.basadrito.app.domain.academic.*
import org.basadrito.app.domain.courses.CourseSummary
import kotlin.test.*
import kotlin.time.Instant

class HomePresentationTest {
    @Test fun institutionalWrappersAndElectiveCodesMatchWithoutSubstringJoins() {
        val course = CourseSummary(1, "26-II ESIS DISEÑO ASISTIDO POR COMPUTADOR-A F2", "")
        assertTrue(matchesCourse(course, "19.084E1 - DISEÑO ASISTIDO POR COMPUTADOR"))
        assertTrue(matchesCourse(course, "19.084E1 DISEÑO ASISTIDO POR COMPUTADOR (A)"))
        assertTrue(matchesCourse(CourseSummary(3, "26-II ESIS INGENIERÍA WEB Y APLICACIONES MÓVILES-A", ""),
            "19.08444 INGENIERÍA WEB Y APLICACIONES MÓVILES (A)"))
        assertEquals("DISEÑO ASISTIDO POR COMPUTADOR", courseDisplayName(course.name))
        assertFalse(matchesCourse(course, "DISEÑO ASISTIDO"))
        assertFalse(matchesCourse(CourseSummary(2, "19.084E1 - Diseño", "19.084E1"), "19.084E2 - Diseño"))
        assertTrue(matchesCourse(course.copy(shortName = "26.2.19.084E1A"), "19.084E1 DISEÑO ASISTIDO POR COMPUTADOR (A)"))
        assertTrue(matchesCourse(CourseSummary(4, "26-II ESIS WEB-A F2", "26.2.19.08444A"), "19.08444 WEB (A)"))
        assertFalse(matchesCourse(CourseSummary(4, "26-II ESIS WEB-A F2", "26.2.19.08444A"), "19.08445 WEB (A)"))
    }
    @Test fun nextClassUsesInstitutionTimeAndRejectsAmbiguousCourses() {
        val now = Instant.parse("2026-10-23T13:00:00Z")
        val course = CourseSummary(1, "26-II ESIS DISEÑO-A", "")
        val row = AcademicClass("19.084E1 - DISEÑO", "Aula", "Viernes", "09:00", "10:00", "2026-10-23T09:00:00", "2026-10-23T10:00:00")
        assertEquals(row, nextClass(course, listOf(course), listOf(row), now))
        assertNull(nextClass(course, listOf(course, course.copy(id = 2)), listOf(row), now))
        assertNull(nextClass(course, listOf(course), listOf(row.copy(endIso = "invalid")), now))
    }
    @Test fun deadlineLabelsUseCivilDaysInsteadOfRollingTwentyFourHours() {
        val now = Instant.parse("2026-10-23T04:30:00Z").epochSeconds
        assertEquals("Mañana", deadlineText(Instant.parse("2026-10-23T05:30:00Z").epochSeconds, now))
        assertEquals("Vencida", deadlineText(now - 1, now))
        assertEquals("Sin fecha", deadlineText(null, now))
        assertEquals("Jueves 22 de octubre", institutionDateLabel("2026-10-22"))
    }
    @Test fun courseWeekRequiresCompleteMatchingBoundariesAndRespectsEnd() {
        val start = Instant.parse("2026-08-24T05:00:00Z").epochSeconds
        val end = start + 17 * 604800
        val course = CourseSummary(1, "A", "A", startsAtEpochSeconds = start, endsAtEpochSeconds = end)
        assertEquals(9 to 17, courseWeek(listOf(course), start + 8 * 604800))
        assertNull(courseWeek(listOf(course), end))
        assertNull(courseWeek(listOf(course, course.copy(id = 2, endsAtEpochSeconds = null)), start))
    }
    @Test fun noticesDoNotInventSubmissionStatesOrAttendanceWarnings() {
        val now = Instant.parse("2026-10-23T13:00:00Z")
        val tasks = listOf(AcademicTask(1, 1, "Entrega", now.epochSeconds + 3600, null, SubmissionState.NEW, false),
            AcademicTask(2, 1, "Desconocida", now.epochSeconds + 3600, null, SubmissionState.UNKNOWN, null))
        val notices = homeNotices(AcademicFeed(AcademicSnapshot(tasks = tasks, attendance = listOf(CourseAttendance("A", 1, 10)))), emptyList(), now)
        assertEquals(1, notices.size)
        assertTrue(notices.single().detail.startsWith("Entrega"))
    }
    @Test fun publishedTermCalendarAgreesWithAttendanceWeekAnchors() {
        val courses = listOf(CourseSummary(1, "26-II ESIS Curso-A", ""))
        fun at(date: String) = Instant.parse("${date}T12:00:00Z").epochSeconds
        assertEquals(2 to 19, academicWeek(courses, at("2026-09-03")))
        assertEquals(6 to 19, academicWeek(courses, at("2026-10-01")))
        assertEquals(9 to 19, academicWeek(courses, at("2026-10-23")))
        assertNull(academicWeek(courses, at("2027-01-01")))
        assertNull(academicWeek(courses + CourseSummary(2, "26-I ESIS Otro-A", ""), at("2026-10-23")))
    }
}
