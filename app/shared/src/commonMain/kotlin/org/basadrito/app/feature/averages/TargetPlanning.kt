package org.basadrito.app.feature.averages

import org.basadrito.app.domain.academic.CourseGradeDetail
import org.basadrito.app.domain.academic.CourseGradeUnit
import org.basadrito.app.feature.dashboard.gradeValue

/**
 * Cálculo puro del simulador de promedios. Ninguna función inventa notas: cuando el Intranet no
 * reporta un dato se devuelve `null` y la pantalla muestra un estado vacío.
 *
 * Fórmulas usadas por la UI:
 * - Unidad: (EC·%EC + ED·%ED + EP·%EP) / suma de porcentajes con nota presente.
 * - Curso de dos unidades: nota final = (Unidad 1 + Unidad 2) / 2.
 * - Nota requerida en la Unidad 2: meta·2 − Unidad 1.
 * - Evidencia faltante: se reparte el puntaje restante según el modo de esfuerzo.
 */

/** Meta de referencia del semestre; no es una regla institucional verificada. */
const val REFERENCE_GOAL: Double = 14.0

/** Nota mínima para aprobar un curso. */
const val PASSING_GOAL: Double = 10.5

enum class EffortMode(val label: String) {
    EQUILIBRADO("Equilibrado"),
    PRIORIZAR_PRODUCTO("Priorizar Producto"),
    PRIORIZAR_DESEMPENO("Priorizar Desempeño"),
}

enum class TargetTier(val label: String) {
    SEGURO("Seguro"),
    ALCANZABLE("Alcanzable"),
    EXIGENTE("Exigente"),
    MUY_EXIGENTE("Muy exigente"),
    SIN_DATOS("Sin datos"),
}

/** Resultado del cálculo de una unidad. `required` ya está acotado a 0..20. */
data class UnitRequirement(val required: Double?, val reachable: Boolean) {
    val available: Boolean
        get() = required != null
}

/** Fila de la tarjeta "Si cambias el reparto": una ED hipotética y el EP necesario. */
data class OtherTarget(val ed: Double, val ep: Double?)

/**
 * Promedio ponderado de valores sueltos (EC, ED, EP). Ignora las evidencias sin nota o sin
 * porcentaje; devuelve `null` cuando no queda ningún peso real.
 */
fun weightedScore(values: List<Double?>, percents: List<Int>): Double? {
    if (values.size != percents.size) return null
    var points = 0.0
    var weight = 0
    values.forEachIndexed { index, value ->
        val percent = percents[index]
        if (value != null && percent > 0) {
            points += value * percent
            weight += percent
        }
    }
    return if (weight > 0) points / weight else null
}

/**
 * Promedio de una unidad ponderado por los porcentajes de EC, ED y EP. Solo considera evidencias
 * con nota; si ninguna la tiene devuelve `null`.
 */
fun unitAverage(unit: CourseGradeUnit?): Double? {
    if (unit == null) return null
    return weightedScore(
        values = listOf(gradeValue(unit.ec), gradeValue(unit.ed), gradeValue(unit.ep)),
        percents = listOf(unit.ecPercent, unit.edPercent, unit.epPercent),
    )
}

/** Nota de la unidad: se prefiere el promedio ponderado y se recurre al total reportado. */
fun unitScore(unit: CourseGradeUnit?): Double? = unitAverage(unit) ?: gradeValue(unit?.total)

/** Promedio actual de un curso: media de sus unidades o, si no hay, la nota final. */
fun courseAverage(detail: CourseGradeDetail?): Double? {
    if (detail == null) return null
    val units = detail.units.mapNotNull(::unitScore)
    if (units.isNotEmpty()) return units.average()
    return gradeValue(detail.finalGrade)
}

/**
 * Nota que se necesita en la Unidad 2 para alcanzar [goal]. Con una sola unidad la meta se aplica
 * directamente a esa unidad.
 *
 * `required` se acota lógicamente a 0..20; `reachable` solo es falso cuando haría falta más de 20
 * (una meta ya superada requiere 0, no una nota negativa).
 */
fun requiredUnit2(currentU1: Double?, goal: Double?, hasTwoUnits: Boolean = true): UnitRequirement {
    if (goal == null || !goal.isFinite()) return UnitRequirement(null, false)
    if (!hasTwoUnits) return UnitRequirement(goal.coerceIn(0.0, 20.0), goal <= 20.0)
    if (currentU1 == null || !currentU1.isFinite()) return UnitRequirement(null, false)
    val raw = goal * 2.0 - currentU1
    return UnitRequirement(raw.coerceIn(0.0, 20.0), raw <= 20.0)
}

/**
 * Reparte la nota requerida de la unidad entre las evidencias que aún no tienen nota.
 *
 * - EQUILIBRADO: todas las evidencias faltantes exigen el mismo valor.
 * - PRIORIZAR_PRODUCTO: el EP concentra todo el puntaje restante (las demás exigen 0).
 * - PRIORIZAR_DESEMPENO: el ED concentra todo el puntaje restante (las demás exigen 0).
 *
 * Devuelve una lista alineada con [currentValues] (null en las evidencias ya registradas) o `null`
 * cuando el reparto exigiría más de 20 en alguna evidencia.
 */
fun requiredEvidence(
    requiredUnit: Double?,
    currentValues: List<Double?>,
    percents: List<Int>,
    mode: EffortMode = EffortMode.EQUILIBRADO,
): List<Double?>? {
    if (requiredUnit == null || !requiredUnit.isFinite() || requiredUnit < 0.0) return null
    if (currentValues.size != percents.size || percents.isEmpty()) return null
    if (percents.any { it < 0 }) return null
    val totalPercent = percents.sum()
    if (totalPercent <= 0) return null

    var knownPoints = 0.0
    val missing = mutableListOf<Int>()
    currentValues.forEachIndexed { index, value ->
        val percent = percents[index]
        when {
            percent == 0 -> Unit
            value == null -> missing += index
            else -> knownPoints += value * percent
        }
    }

    val result = MutableList<Double?>(currentValues.size) { null }
    if (missing.isEmpty()) return result

    val need = requiredUnit * totalPercent - knownPoints
    if (need <= 1e-9) {
        missing.forEach { result[it] = 0.0 }
        return result
    }

    when (mode) {
        EffortMode.EQUILIBRADO -> {
            val value = need / missing.sumOf { percents[it] }
            if (value > 20.0 + 1e-9) return null
            missing.forEach { result[it] = value.coerceAtLeast(0.0) }
        }
        EffortMode.PRIORIZAR_PRODUCTO,
        EffortMode.PRIORIZAR_DESEMPENO -> {
            val preferred = if (mode == EffortMode.PRIORIZAR_PRODUCTO) 2 else 1
            val priority = if (missing.contains(preferred)) preferred else missing.last()
            val value = need / percents[priority]
            if (value > 20.0 + 1e-9) return null
            result[priority] = value.coerceAtLeast(0.0)
            missing.filter { it != priority }.forEach { result[it] = 0.0 }
        }
    }
    return result
}

/**
 * Tarjeta "Si cambias el reparto": con la EC de la Unidad 2 fija, calcula el EP necesario para cada
 * ED hipotética.
 */
fun requiredOther(
    currentU1: Double?,
    currentEC: Double?,
    goal: Double?,
    ecPercent: Int = 30,
    edPercent: Int = 30,
    epPercent: Int = 40,
    edOptions: List<Double> = listOf(6.0, 10.0, 14.0),
): List<OtherTarget> {
    val requirement = requiredUnit2(currentU1, goal, hasTwoUnits = true)
    val totalPercent = ecPercent + edPercent + epPercent
    return edOptions.map { ed ->
        val ep =
            if (
                !requirement.reachable ||
                    requirement.required == null ||
                    currentEC == null ||
                    totalPercent <= 0 ||
                    epPercent <= 0
            )
                null
            else {
                val points =
                    requirement.required * totalPercent - currentEC * ecPercent - ed * edPercent
                (points / epPercent).coerceAtLeast(0.0).takeIf { it <= 20.0 }
            }
        OtherTarget(ed, ep)
    }
}

/**
 * Clasificación de una meta según la nota requerida. Los umbrales siguen el diseño: 8 → Seguro, 11
 * → Alcanzable, 15 → Exigente, 19 → Muy exigente.
 */
fun targetTier(requirement: UnitRequirement): TargetTier =
    when {
        requirement.required == null -> TargetTier.SIN_DATOS
        !requirement.reachable -> TargetTier.MUY_EXIGENTE
        requirement.required <= 10.0 -> TargetTier.SEGURO
        requirement.required <= 14.0 -> TargetTier.ALCANZABLE
        requirement.required <= 17.0 -> TargetTier.EXIGENTE
        else -> TargetTier.MUY_EXIGENTE
    }
