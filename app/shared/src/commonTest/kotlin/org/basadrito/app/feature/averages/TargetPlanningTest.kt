package org.basadrito.app.feature.averages

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.basadrito.app.domain.academic.CourseGradeDetail
import org.basadrito.app.domain.academic.CourseGradeUnit
import org.basadrito.app.feature.dashboard.gradeValue

class TargetPlanningTest {

    private fun unit(
        ec: String = "-",
        ed: String = "-",
        ep: String = "-",
        ecPercent: Int = 30,
        edPercent: Int = 30,
        epPercent: Int = 40,
        name: String = "UNIDAD 1",
        total: String = "-",
    ) = CourseGradeUnit(name, total, ec, ecPercent, ed, edPercent, ep, epPercent)

    private fun totalUnit(total: String, name: String = "UNIDAD 1") =
        CourseGradeUnit(name, total, "-", 0, "-", 0, "-", 0)

    private fun detail(units: List<CourseGradeUnit>, final: String? = null) =
        CourseGradeDetail("Curso de prueba", "A", "4", "", units, final)

    // --- Entradas y promedios -------------------------------------------------

    @Test
    fun gradeValueAcceptsCommaDotAndMissing() {
        assertEquals(12.0, gradeValue("12"))
        assertEquals(12.5, gradeValue("12,5"))
        assertEquals(12.5, gradeValue(" 12.5 "))
        assertNull(gradeValue("-"))
        assertNull(gradeValue(""))
        assertNull(gradeValue(null))
    }

    @Test
    fun unitAverageWeightsPresentEvidence() {
        // 12·30 + 14·30 + 13·40 = 1300 / 100 = 13
        assertEquals(13.0, unitAverage(unit("12", "14", "13"))!!, 1e-9)
        // Solo se suma el porcentaje de la evidencia presente: 10·30 / 30 = 10
        assertEquals(10.0, unitAverage(unit(ed = "10"))!!, 1e-9)
        assertNull(unitAverage(unit()))
        assertNull(unitAverage(null))
    }

    @Test
    fun unitAverageIgnoresZeroPercentEvidence() {
        val value =
            unitAverage(
                unit(ec = "20", ed = "10", ep = "10", ecPercent = 0, edPercent = 50, epPercent = 50)
            )
        assertEquals(10.0, value!!, 1e-9)
    }

    @Test
    fun weightedScoreIgnoresMissingAndZeroPercent() {
        assertEquals(13.0, weightedScore(listOf(12.0, 14.0, 13.0), listOf(30, 30, 40))!!, 1e-9)
        assertEquals(10.0, weightedScore(listOf(null, 10.0, 5.0), listOf(30, 30, 0))!!, 1e-9)
        assertNull(weightedScore(emptyList(), emptyList()))
        assertNull(weightedScore(listOf(null, null), listOf(30, 40)))
        assertNull(weightedScore(listOf(null), listOf(30, 40)))
    }

    @Test
    fun unitScoreFallsBackToReportedTotal() {
        assertEquals(13.0, unitScore(unit("12", "14", "13"))!!, 1e-9)
        assertEquals(15.0, unitScore(totalUnit("15"))!!, 1e-9)
        assertNull(unitScore(null))
        assertNull(unitScore(totalUnit("-")))
    }

    @Test
    fun courseAverageUsesUnitsBeforeFinalGrade() {
        val grades =
            detail(listOf(totalUnit("12", "UNIDAD 1"), totalUnit("18", "UNIDAD 2")), final = "10")
        assertEquals(15.0, courseAverage(grades)!!, 1e-9)
        assertEquals(14.0, courseAverage(detail(emptyList(), final = "14"))!!, 1e-9)
        assertNull(courseAverage(null))
        assertNull(courseAverage(detail(emptyList())))
    }

    // --- Nota requerida en la unidad -----------------------------------------

    @Test
    fun requiredUnit2SolvesTheTwoUnitAverage() {
        // (13 + 8) / 2 = 10.5
        val requirement = requiredUnit2(13.0, 10.5, hasTwoUnits = true)
        assertEquals(8.0, requirement.required!!, 1e-9)
        assertTrue(requirement.reachable)
    }

    @Test
    fun requiredUnit2HandlesAlreadyMetAndImpossibleGoals() {
        val alreadyMet = requiredUnit2(13.0, 5.0, hasTwoUnits = true)
        assertEquals(0.0, alreadyMet.required!!, 1e-9)
        assertTrue(alreadyMet.reachable)

        val impossible = requiredUnit2(13.0, 18.0, hasTwoUnits = true)
        assertEquals(20.0, impossible.required!!, 1e-9)
        assertFalse(impossible.reachable)
    }

    @Test
    fun requiredUnit2UsesTheOnlyUnitWhenThereIsJustOne() {
        val requirement = requiredUnit2(null, 12.0, hasTwoUnits = false)
        assertEquals(12.0, requirement.required!!, 1e-9)
        assertTrue(requirement.reachable)
    }

    @Test
    fun requiredUnit2WithoutDataIsUnknown() {
        assertNull(requiredUnit2(null, 10.5).required)
        assertNull(requiredUnit2(13.0, null).required)
    }

    // --- Reparto entre evidencias --------------------------------------------

    @Test
    fun balancedEvidenceSplitsTheRemainingNeed() {
        // Meta U2 8.0; EC ya tiene 9. Restan 530 puntos entre ED 30 % y EP 40 %.
        val required = requiredEvidence(8.0, listOf(9.0, null, null), listOf(30, 30, 40))!!
        assertNull(required[0])
        assertEquals(530.0 / 70.0, required[1]!!, 1e-9)
        assertEquals(required[1], required[2])
        // El reparto reproduce la meta: (9·30 + 7.571…·30 + 7.571…·40) / 100 = 8
        val achieved = (9.0 * 30 + required[1]!! * 30 + required[2]!! * 40) / 100.0
        assertEquals(8.0, achieved, 1e-9)
    }

    @Test
    fun evidenceRepartoReturnsNullWhenItWouldExceedTwenty() {
        // 20·100 − 5·30 = 1850 puntos entre 20 % + 50 % → 26.4 en cada evidencia.
        assertNull(requiredEvidence(20.0, listOf(5.0, null, null), listOf(30, 20, 50)))
    }

    @Test
    fun productModeConcentratesTheNeedOnTheProduct() {
        val required =
            requiredEvidence(
                8.0,
                listOf(9.0, null, null),
                listOf(30, 30, 40),
                EffortMode.PRIORIZAR_PRODUCTO,
            )!!
        assertNull(required[0])
        assertEquals(0.0, required[1]!!, 1e-9)
        assertEquals(530.0 / 40.0, required[2]!!, 1e-9)
    }

    @Test
    fun performanceModeConcentratesTheNeedOnThePerformance() {
        val required =
            requiredEvidence(
                8.0,
                listOf(9.0, null, null),
                listOf(30, 30, 40),
                EffortMode.PRIORIZAR_DESEMPENO,
            )!!
        assertNull(required[0])
        assertEquals(530.0 / 30.0, required[1]!!, 1e-9)
        assertEquals(0.0, required[2]!!, 1e-9)
    }

    @Test
    fun evidenceWithoutMissingOrWithoutInputsIsHandled() {
        // Todas las evidencias ya registradas: no hay nada que exigir.
        val complete = requiredEvidence(8.0, listOf(9.0, 7.6, 7.6), listOf(30, 30, 40))!!
        assertTrue(complete.all { it == null })

        // Meta ya superada: las evidencias faltantes solo necesitan 0.
        val met = requiredEvidence(5.0, listOf(18.0, null, null), listOf(30, 30, 40))!!
        assertEquals(0.0, met[1]!!, 1e-9)
        assertEquals(0.0, met[2]!!, 1e-9)

        assertNull(requiredEvidence(null, listOf(null, null, null), listOf(30, 30, 40)))
        assertNull(requiredEvidence(8.0, emptyList(), emptyList()))
        assertNull(requiredEvidence(8.0, listOf(null), listOf(0)))
        assertNull(requiredEvidence(8.0, listOf(null, null), listOf(30)))
    }

    // --- "Si cambias el reparto" ---------------------------------------------

    @Test
    fun requiredOtherReproducesTheMockupCombinations() {
        val plan = requiredOther(currentU1 = 13.0, currentEC = 9.0, goal = 10.5)
        assertEquals(3, plan.size)
        assertEquals(6.0, plan[0].ed, 1e-9)
        assertEquals(8.75, plan[0].ep!!, 1e-9)
        assertEquals(10.0, plan[1].ed, 1e-9)
        assertEquals(5.75, plan[1].ep!!, 1e-9)
        assertEquals(14.0, plan[2].ed, 1e-9)
        assertEquals(2.75, plan[2].ep!!, 1e-9)
    }

    @Test
    fun requiredOtherWithoutECOrU1HasNoProductValue() {
        assertNull(requiredOther(null, 9.0, 10.5).first().ep)
        assertNull(requiredOther(13.0, null, 10.5).first().ep)
        assertNull(requiredOther(13.0, 9.0, null).first().ep)
        // Meta imposible: no se inventa un producto alcanzable.
        assertNull(requiredOther(13.0, 9.0, 18.0).first().ep)
    }

    @Test
    fun requiredOtherNeverAsksForNegativeOrAboveTwenty() {
        // Una meta ya superada exige 0 en Producto, no un valor negativo.
        val met = requiredOther(19.0, 18.0, 10.5).first()
        assertEquals(0.0, met.ep!!, 1e-9)
    }

    // --- Clasificación de metas ----------------------------------------------

    @Test
    fun targetTierFollowsTheRequiredGrade() {
        assertEquals(TargetTier.SEGURO, targetTier(UnitRequirement(8.0, true)))
        assertEquals(TargetTier.ALCANZABLE, targetTier(UnitRequirement(11.0, true)))
        assertEquals(TargetTier.EXIGENTE, targetTier(UnitRequirement(15.0, true)))
        assertEquals(TargetTier.MUY_EXIGENTE, targetTier(UnitRequirement(19.0, true)))
        assertEquals(TargetTier.MUY_EXIGENTE, targetTier(UnitRequirement(20.0, false)))
        assertEquals(TargetTier.SIN_DATOS, targetTier(UnitRequirement(null, false)))
    }
}
