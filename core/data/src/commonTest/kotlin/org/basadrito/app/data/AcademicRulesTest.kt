package org.basadrito.app.data

import kotlin.test.*
import org.basadrito.app.data.intranet.dto.*
import org.basadrito.app.data.intranet.parser.*
import org.basadrito.app.data.repository.calculateCredits
import org.basadrito.app.domain.academic.*
import org.basadrito.app.domain.calendar.*

class AcademicRulesTest {
    @Test
    fun repeatedAttemptsAndRepeatedPlanRowsDoNotDuplicateApprovedCredits() {
        val plan =
            listOf(
                MallaCourse(code = "A", credits = "3,5"),
                MallaCourse(code = "A", credits = "3,5"),
                MallaCourse(code = "B", credits = "4"),
            )
        val records =
            listOf(
                AcademicRecord(courseCode = "A", approved = false),
                AcademicRecord(courseCode = "A", approved = true),
                AcademicRecord(courseCode = "A", approved = true),
                AcademicRecord(courseCode = "B", approved = false),
            )
        assertEquals(CreditProgress(3.5, 7.5), calculateCredits(plan, records))
        assertEquals(
            CreditProgress(0.0, 7.5),
            calculateCredits(plan, listOf(AcademicRecord(courseCode = "A", approved = null))),
        )
        assertFailsWith<IllegalArgumentException> {
            calculateCredits(
                plan,
                listOf(
                    AcademicRecord(courseCode = "A", grade = "12", attempt = "1", approved = null)
                ),
            )
        }
        assertFailsWith<IllegalArgumentException> {
            calculateCredits(listOf(MallaCourse(code = "A", credits = "?")), records)
        }
    }

    @Test
    fun absentSubmissionOrAttendanceIsNotZeroOrCompleted() {
        assertNull(CourseAttendance("A", 0, 0).percentage)
        assertEquals(80.0, CourseAttendance("A", 8, 10).percentage)
        assertNull(AcademicTask(1, 1, "T", null, null, SubmissionState.UNKNOWN, null).pending)
        assertFalse(AcademicTask(1, 1, "T", null, null, SubmissionState.SUBMITTED, false).pending!!)
    }

    @Test
    fun selectedAttendancePeriodAndSingleCellCurriculumHeadingsAreRead() {
        assertEquals(
            "active",
            IntranetHtmlParser.parseSelectedAttendancePeriod(
                """<select id="select-term"><option value="old">Anterior</option><option selected value="active">Actual</option></select>"""
            ),
        )
        assertEquals(
            "",
            IntranetHtmlParser.parseSelectedAttendancePeriod(
                """<select id="select-term"><option value="old">Anterior</option><option value="new">Otro</option></select>"""
            ),
        )
        val plan =
            IntranetHtmlParser.parseMalla(
                """<table><tr><th colspan="8">CICLO I</th></tr><tr><td>19.084E1</td><td>Diseño</td><td>4</td><td>2</td><td>0</td><td>2</td></tr></table>"""
            )
        assertEquals(1, plan.single().cycle)
        assertEquals(
            CreditProgress(4.0, 4.0),
            calculateCredits(
                plan,
                listOf(AcademicRecord(course = "19.084E1 - Diseño", approved = true)),
            ),
        )
    }

    @Test
    fun curriculumHeadingsOutsideTablesAndElectiveSlotsAreNotDoubleCounted() {
        val html =
            """<h5>Ciclo 8</h5><table><tr><th>Código</th><th>Asignatura</th><th>Créditos</th></tr>
            <tr><td>19.08444</td><td>Curso</td><td>4</td><td>2</td><td>0</td><td>2</td></tr>
            <tr><td>19.084E1</td><td>Alternativa 1</td><td>4</td><td>2</td><td>0</td><td>2</td></tr>
            <tr><td>19.084E2</td><td>Alternativa 2</td><td>4</td><td>2</td><td>0</td><td>2</td></tr>
            <tr><td>19.08ELC01</td><td>Electivo 01</td><td>4</td><td>2</td><td>0</td><td>2</td></tr></table>"""
        val plan = IntranetHtmlParser.parseMalla(html)
        assertEquals(4, plan.size)
        assertTrue(plan.all { it.cycle == 8 })
        val records =
            listOf(
                AcademicRecord(courseCode = "19.084E1", approved = true),
                AcademicRecord(courseCode = "19.084E2", approved = true),
                AcademicRecord(courseCode = "19.08ELC01", approved = true),
            )
        assertEquals(CreditProgress(4.0, 8.0), calculateCredits(plan, records))
    }

    @Test
    fun civilDatesAndMonthsRespectLeapYearsAndInstitutionTimezone() {
        assertEquals(29, CalendarMonth(2024, 2).days)
        assertEquals(28, CalendarMonth(2026, 2).days)
        assertEquals(CalendarMonth(2027, 1), CalendarMonth(2026, 12).shift(1))
        assertEquals(3, CalendarMonth(2026, 10).mondayOffset)
        assertFalse(validCivilDate("2026-02-30"))
        assertEquals(
            "2026-10-21",
            institutionDate(kotlin.time.Instant.parse("2026-10-22T03:00:00Z").epochSeconds),
        )
        PersonalItem("", "Sin fecha", kind = PersonalKind.TASK).validate()
        assertFailsWith<IllegalArgumentException> {
            PersonalItem("", "Evento", kind = PersonalKind.EVENT).validate()
        }
    }

    @Test
    fun migratedProfileAndScheduleKeepPreviouslyAvailableFields() {
        val profile =
            IntranetHtmlParser.parseProfile(
                """<table><tr><th>Nombre:</th><td>Alumno</td></tr><tr><th>Código:</th><td>C01</td></tr><tr><th>Carrera:</th><td>Sistemas</td></tr><tr><th>Correo:</th><td>fixture@example.test</td></tr></table>"""
            )
        assertEquals("C01", profile.code)
        assertEquals("Sistemas", profile.career)
        assertEquals("fixture@example.test", profile.email)
        val schedule =
            IntranetJsonParser.parseSchedule(
                    """[{"title":"Curso","description":"<b>Aula 1</b>","start":"2026-10-22T08:00:00","end":"2026-10-22T10:00:00"}]"""
                )
                .single()
        assertEquals("Aula 1", schedule.detail)
        assertEquals("Jueves", schedule.day)
    }
}
