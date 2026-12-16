package org.basadrito.app

import kotlin.test.*
import kotlin.time.Instant
import org.basadrito.app.designsystem.HomeNotice
import org.basadrito.app.designsystem.NotificationCenter
import org.basadrito.app.domain.academic.*
import org.basadrito.app.domain.courses.CourseSummary
import org.basadrito.app.feature.dashboard.*

class HomePresentationTest {
    @Test
    fun synchronizationWarningsAppearInTheSharedNoticeFeed() {
        val feed =
            AcademicFeed(
                tasksPartial = true,
                failedSections = setOf(AcademicSection.TASKS, AcademicSection.SCHEDULE),
            )
        val notices = homeNotices(feed, emptyList(), Instant.parse("2026-10-23T13:00:00Z"))
        assertEquals(
            setOf("sync:tasks-partial", "sync:academic:SCHEDULE"),
            notices.map { it.id }.toSet(),
        )
        assertTrue(notices.none { it.task })
        val center = NotificationCenter()
        center.publish("academic", notices)
        center.publish(
            "calendar",
            listOf(HomeNotice("sync:tasks-partial", "Aviso", "Detalle", false)),
        )
        assertEquals(2, center.unread)
        center.read = listOf("sync:tasks-partial")
        assertEquals(1, center.unread)
        center.publish("calendar", emptyList())
        center.publish("academic", emptyList())
        assertTrue(center.notices.isEmpty())
    }

    @Test
    fun institutionalWrappersAndElectiveCodesMatchWithoutSubstringJoins() {
        val course = CourseSummary(1, "26-II ESIS DISEÑO ASISTIDO POR COMPUTADOR-A F2", "")
        assertTrue(matchesAcademicCourse(course, "19.084E1 - DISEÑO ASISTIDO POR COMPUTADOR"))
        assertTrue(matchesAcademicCourse(course, "19.084E1 DISEÑO ASISTIDO POR COMPUTADOR (A)"))
        assertTrue(
            matchesAcademicCourse(
                CourseSummary(3, "26-II ESIS INGENIERÍA WEB Y APLICACIONES MÓVILES-A", ""),
                "19.08444 INGENIERÍA WEB Y APLICACIONES MÓVILES (A)",
            )
        )
        assertEquals("DISEÑO ASISTIDO POR COMPUTADOR", courseDisplayName(course.name))
        assertFalse(matchesAcademicCourse(course, "DISEÑO ASISTIDO"))
        assertFalse(
            matchesAcademicCourse(
                CourseSummary(2, "19.084E1 - Diseño", "19.084E1"),
                "19.084E2 - Diseño",
            )
        )
        assertTrue(
            matchesAcademicCourse(
                course.copy(shortName = "26.2.19.084E1A"),
                "19.084E1 DISEÑO ASISTIDO POR COMPUTADOR (A)",
            )
        )
        assertTrue(
            matchesAcademicCourse(
                CourseSummary(4, "26-II ESIS WEB-A F2", "26.2.19.08444A"),
                "19.08444 WEB (A)",
            )
        )
        assertFalse(
            matchesAcademicCourse(
                CourseSummary(4, "26-II ESIS WEB-A F2", "26.2.19.08444A"),
                "19.08445 WEB (A)",
            )
        )
    }

    @Test
    fun nextClassUsesInstitutionTimeAndRejectsAmbiguousCourses() {
        val now = Instant.parse("2026-10-23T13:00:00Z")
        val course = CourseSummary(1, "26-II ESIS DISEÑO-A", "")
        val row =
            AcademicClass(
                "19.084E1 - DISEÑO",
                "Aula",
                "Viernes",
                "09:00",
                "10:00",
                "2026-10-23T09:00:00",
                "2026-10-23T10:00:00",
            )
        assertEquals(row, nextClass(course, listOf(course), listOf(row), now))
        assertNull(nextClass(course, listOf(course, course.copy(id = 2)), listOf(row), now))
        assertNull(nextClass(course, listOf(course), listOf(row.copy(endIso = "invalid")), now))
    }

    @Test
    fun deadlineLabelsUseCivilDaysInsteadOfRollingTwentyFourHours() {
        val now = Instant.parse("2026-10-23T04:30:00Z").epochSeconds
        assertEquals(
            "Mañana",
            deadlineText(Instant.parse("2026-10-23T05:30:00Z").epochSeconds, now),
        )
        assertEquals("Vencida", deadlineText(now - 1, now))
        assertEquals("Sin fecha", deadlineText(null, now))
        assertEquals("Jueves 22 de octubre", institutionDateLabel("2026-10-22"))
    }

    @Test
    fun courseWeekRequiresCompleteMatchingBoundariesAndRespectsEnd() {
        val start = Instant.parse("2026-08-24T05:00:00Z").epochSeconds
        val end = start + 17 * 604800
        val course =
            CourseSummary(1, "A", "A", startsAtEpochSeconds = start, endsAtEpochSeconds = end)
        assertEquals(9 to 17, courseWeek(listOf(course), start + 8 * 604800))
        assertNull(courseWeek(listOf(course), end))
        assertNull(
            courseWeek(listOf(course, course.copy(id = 2, endsAtEpochSeconds = null)), start)
        )
    }

    @Test
    fun noticesDoNotInventSubmissionStatesOrAttendanceWarnings() {
        val now = Instant.parse("2026-10-23T13:00:00Z")
        val tasks =
            listOf(
                AcademicTask(
                    1,
                    1,
                    "Entrega",
                    now.epochSeconds + 3600,
                    null,
                    SubmissionState.NEW,
                    false,
                ),
                AcademicTask(
                    2,
                    1,
                    "Desconocida",
                    now.epochSeconds + 3600,
                    null,
                    SubmissionState.UNKNOWN,
                    null,
                ),
            )
        val notices =
            homeNotices(
                AcademicFeed(
                    AcademicSnapshot(
                        tasks = tasks,
                        attendance = listOf(CourseAttendance("A", 1, 10)),
                    )
                ),
                emptyList(),
                now,
            )
        assertEquals(
            setOf("sync:task-status", "task:1:${now.epochSeconds + 3600}"),
            notices.map { it.id }.toSet(),
        )
        assertTrue(notices.single { it.task }.detail.startsWith("Entrega"))
        assertTrue(notices.none { it.id.contains("attendance") })
    }

    @Test
    fun publishedTermCalendarAgreesWithAttendanceWeekAnchors() {
        val courses = listOf(CourseSummary(1, "26-II ESIS Curso-A", ""))
        fun at(date: String) = Instant.parse("${date}T12:00:00Z").epochSeconds
        assertEquals(2 to 19, academicWeek(courses, at("2026-09-03")))
        assertEquals(6 to 19, academicWeek(courses, at("2026-10-01")))
        assertEquals(9 to 19, academicWeek(courses, at("2026-10-23")))
        assertNull(academicWeek(courses, at("2027-01-01")))
        assertNull(
            academicWeek(courses + CourseSummary(2, "26-I ESIS Otro-A", ""), at("2026-10-23"))
        )
    }

    @Test
    fun examNoticesUseTheOfficialWindowsInTacna() {
        val courses = listOf(CourseSummary(1, "Curso", "26.2.19.08444A"))
        fun noticesAt(timestamp: String, enrolled: List<CourseSummary> = courses) =
            homeNotices(AcademicFeed(), enrolled, Instant.parse(timestamp)).filter { it.isExamNotice() }

        assertTrue(noticesAt("2026-12-14T04:59:59Z").isEmpty())
        val secondUnit = noticesAt("2026-12-14T05:00:00Z").single()
        assertEquals("Exámenes de segunda unidad", secondUnit.title)
        assertTrue(secondUnit.detail.startsWith("Semana 17 · 14/12 al 18/12"))
        assertFalse(secondUnit.task)
        assertEquals(secondUnit, noticesAt("2026-12-19T04:59:59Z").single())
        assertTrue(noticesAt("2026-12-19T05:00:00Z").isEmpty())

        val substitute = noticesAt("2026-12-21T05:00:00Z").single()
        assertEquals("Exámenes sustitutorios", substitute.title)
        assertTrue(substitute.detail.startsWith("Semana 18 · 21/12 al 24/12"))
        assertNotEquals(secondUnit.id, substitute.id)
        assertEquals(substitute, noticesAt("2026-12-25T04:59:59Z").single())
        assertTrue(noticesAt("2026-12-25T05:00:00Z").isEmpty())

        assertTrue(noticesAt("2026-12-21T12:00:00Z", emptyList()).isEmpty())
        val oldCourse = CourseSummary(2, "26-I ESIS Otro-A", "")
        assertTrue(noticesAt("2026-12-21T12:00:00Z", listOf(oldCourse)).isEmpty())
        assertTrue(noticesAt("2026-12-21T12:00:00Z", courses + oldCourse).isEmpty())
    }
}
