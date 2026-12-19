package org.basadrito.app.notifications

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.basadrito.app.domain.academic.CourseGradeDetail
import org.basadrito.app.domain.academic.CourseGradeUnit

class GradePublicationTest {
    private fun unit(ec: String, ed: String, ep: String, epWeight: Int = 30) =
        publishedGradeUnits(listOf(
            CourseGradeDetail(
                "Investigación Operativa", "B", "4", "", listOf(
                    CourseGradeUnit("UNIDAD 2", "14", ec, 40, ed, 60 - epWeight, ep, epWeight),
                ), null,
            ),
        )).single()

    @Test
    fun partialPublicationDoesNotTreatUnitTotalAsCompletion() {
        val unit = unit("0", "-", "")
        assertEquals(mapOf("EC" to "0"), unit.grades)
        assertFalse(unit.complete)
        assertTrue(unit.message(setOf("EC")).endsWith("EC: 0"))
    }

    @Test
    fun fullUnitReportsOnlyNewComponentsAndKeepsStableSlotsWhenScoresChange() {
        val first = unit("12", "-", "-")
        val last = unit("13", "15", "16")
        assertTrue(last.complete)
        assertEquals(first.slotId("EC"), last.slotId("EC"))
        assertNotEquals(last.slotId("EC"), last.slotId("ED"))
        assertEquals(
            "Investigación Operativa (B): Todas las notas de UNIDAD 2 publicadas. ED: 15 · EP: 16",
            last.message(setOf("ED", "EP")),
        )
    }

    @Test
    fun malformedUnitCannotSeedHistoryButRecognizedBlankCan() {
        val malformed = CourseGradeDetail(
            "Curso", "A", "4", "", listOf(
                CourseGradeUnit("UNIDAD 1", "-", "-", 0, "-", 0, "-", 0),
            ), null,
        )
        assertTrue(publishedGradeUnits(listOf(malformed)).isEmpty())
        assertTrue(unit("-", "-", "-").grades.isEmpty())
    }

    @Test
    fun zeroWeightComponentIsNotRequired() {
        assertTrue(unit("15", "16", "-", epWeight = 0).complete)
    }
}
