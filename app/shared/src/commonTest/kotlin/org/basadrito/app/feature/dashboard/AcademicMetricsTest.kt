package org.basadrito.app.feature.dashboard

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.basadrito.app.designsystem.decimalText
import org.basadrito.app.designsystem.wholeText
import org.basadrito.app.domain.academic.CourseAttendance
import org.basadrito.app.domain.academic.CourseGradeDetail
import org.basadrito.app.domain.academic.CourseGradeUnit
import org.basadrito.app.domain.academic.PublishedCourseGrade

class AcademicMetricsTest {
    private fun unit(name: String, total: String) =
        CourseGradeUnit(name, total, "-", 0, "-", 0, "-", 0)

    private fun course(
        name: String,
        credits: String,
        final: String?,
        units: List<CourseGradeUnit> = emptyList(),
    ) = CourseGradeDetail(name, "A", credits, "", units, final)

    @Test
    fun gradeValuesAcceptCommaAndRejectMissingData() {
        assertEquals(14.82, gradeValue("14,82"))
        assertEquals(14.82, gradeValue(" 14.82 "))
        assertNull(gradeValue("-"))
        assertNull(gradeValue(""))
        assertNull(gradeValue(null))
        assertNull(gradeValue("no disponible"))
    }

    @Test
    fun tabDistinguishesPartialGradesFromAFinalAndNeverComputesOne() {
        val totals = listOf(unit("PARCIAL 1", "12,5"), unit("PARCIAL 2", "15"))
        val partial = course("Curso de prueba", "4", null, totals)
        assertEquals("Hay parciales", courseGradeOverviewLabel(partial, loading = false))
        assertEquals("Hay parciales", courseGradeOverviewLabel(partial.copy(finalGrade = "-"), loading = false))
        assertEquals("16,25", courseGradeOverviewLabel(partial.copy(finalGrade = " 16,25 "), loading = false))
    }

    @Test
    fun tabCountsPublishedComponentIncludingZeroEvenBeforeUnitTotal() {
        val detail = course(
            "Curso de prueba", "4", null,
            listOf(unit("PARCIAL 1", "-").copy(ec = "0", ecPercent = 30)),
        )
        assertEquals("Hay parciales", courseGradeOverviewLabel(detail, loading = false))
    }

    @Test
    fun tabDistinguishesBlankResultsFromLoadingOrUnavailable() {
        val row = unit("UNIDAD 1", "-").copy(ec = "0", ed = "N/A", edPercent = 40)
        val detail = course("Curso de prueba", "4", "N/A", listOf(row))
        assertEquals("Sin notas", courseGradeOverviewLabel(detail, loading = false))
        assertEquals("Cargando…", courseGradeOverviewLabel(null, loading = true))
        assertEquals("Sin datos", courseGradeOverviewLabel(null, loading = false))
    }

    @Test
    fun displayedMarksKeepThePortalLabelAndDigitsWithoutMakingNonOfficialAFinal() {
        val row = course("Curso ficticio", "4", null).copy(
            publishedGrades = listOf(
                PublishedCourseGrade("Nota No Oficial", " 13,75 "),
                PublishedCourseGrade("Nota", "-"),
                PublishedCourseGrade("Nota Final", "Pendiente"),
            ),
        )
        assertEquals(
            listOf("Nota No Oficial" to "13,75", "Nota" to "—", "Nota Final" to "Pendiente"),
            publishedCourseGrades(row),
        )
        assertEquals("No oficial: 13,75", courseGradeOverviewLabel(row, loading = false))
        assertNull(weightedAverage(listOf(row)).value)
    }

    @Test
    fun officialMarkHasPriorityButDoesNotHideNonOfficialMark() {
        val row = course("Curso ficticio", "4", "14").copy(
            publishedGrades = listOf(
                PublishedCourseGrade("Nota No Oficial", "13"),
                PublishedCourseGrade("Nota Oficial", "14"),
            ),
        )
        assertEquals("Oficial: 14", courseGradeOverviewLabel(row, loading = false))
        assertEquals(listOf("13", "14"), publishedCourseGrades(row).map { it.second })
    }

    @Test
    fun weightedAverageUsesCreditsAndOnlyReportedGrades() {
        val grades =
            listOf(
                course("Álgebra", "4", "16"),
                course("Física", "2", "10"),
                course("Química", "5", null),
            )
        val average = weightedAverage(grades)
        assertEquals(14.0, average.value)
        assertEquals(2, average.gradedCourses)
        assertEquals(3, average.totalCourses)
    }

    @Test
    fun weightedAverageWithoutGradesIsNull() {
        val average = weightedAverage(listOf(course("Álgebra", "4", null)))
        assertNull(average.value)
        assertEquals(0, average.gradedCourses)
        assertEquals(1, average.totalCourses)
    }

    @Test
    fun weightedAverageIgnoresInvalidCredits() {
        assertNull(weightedAverage(listOf(course("Álgebra", "-", "15"))).value)
        assertNull(weightedAverage(listOf(course("Álgebra", "0", "15"))).value)
    }

    @Test
    fun unitPerformanceKeepsFirstTwoUnitsPerCourse() {
        val grades =
            listOf(
                course(
                    "Álgebra",
                    "4",
                    "15",
                    listOf(unit("UNIDAD 1", "12,5"), unit("UNIDAD 2", "17")),
                ),
                course("Física", "2", "10", listOf(unit("PARCIAL 1", "8"))),
                course("Química", "5", null),
            )
        val rows = unitPerformance(grades)
        // Solo entran cursos con al menos una nota: "Química" no tiene ninguna
        // unidad calificada, así que no es un hueco en la gráfica.
        assertEquals(2, rows.size)
        assertEquals(12.5, rows[0].u1)
        assertEquals(17.0, rows[0].u2)
        assertEquals(8.0, rows[1].u1)
        assertNull(rows[1].u2)
        assertTrue(rows.none { it.course.contains("Química", ignoreCase = true) })
    }

    @Test
    fun attendanceSummariesReflectAbsences() {
        val rows = attendanceSummaries(listOf(CourseAttendance("2026-II BASE DE DATOS", 7, 10)))
        assertEquals(1, rows.size)
        assertEquals(3, rows[0].absences)
        assertEquals(70.0, rows[0].percentage)
        assertNull(attendanceSummaries(null).firstOrNull())
        // Una fila sin clases dictadas no inventa porcentaje.
        assertNull(attendanceSummaries(listOf(CourseAttendance("Curso", 0, 0))).single().percentage)
    }

    @Test
    fun decimalTextKeepsCommaAndRounds() {
        assertEquals("65,45", decimalText(65.4545))
        assertEquals("14,8", decimalText(14.7999))
        assertEquals("70", decimalText(70.0, 0))
        assertEquals("144", wholeText(144.0))
        assertEquals("144,5", wholeText(144.5))
    }

    @Test
    fun shortCourseLabelUsesTheMeaningfulWord() {
        assertEquals("Álgebra", shortCourseLabel("Álgebra Lineal"))
        assertTrue(shortCourseLabel("").isNotBlank())
    }
}
