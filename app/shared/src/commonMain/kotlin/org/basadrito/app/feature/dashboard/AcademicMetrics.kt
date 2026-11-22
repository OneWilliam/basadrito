package org.basadrito.app.feature.dashboard

import org.basadrito.app.domain.academic.CourseAttendance
import org.basadrito.app.domain.academic.CourseGradeDetail
import kotlin.math.roundToInt

/**
 * Métricas derivadas del Intranet. Ninguna función inventa valores: cuando el dato
 * no existe devuelve `null` y la UI muestra un estado neutro.
 */

/** Acepta "14,82", "14.82" y "-" (sin dato). */
internal fun gradeValue(raw: String?): Double? {
    val text = raw?.trim()?.replace(',', '.') ?: return null
    if (text.isEmpty() || text == "-") return null
    return text.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
}

internal fun decimalText(value: Double, decimals: Int = 2): String {
    val factor = when {
        decimals <= 0 -> 1
        decimals == 1 -> 10
        else -> 100
    }
    val scaled = (value * factor).roundToInt()
    val whole = scaled / factor
    val rest = kotlin.math.abs(scaled % factor)
    if (rest == 0) return whole.toString()
    val digits = rest.toString().padStart(decimals.coerceAtLeast(1), '0').trimEnd('0')
    return "$whole,$digits"
}

/** Créditos sin decimales cuando son enteros; el diseño muestra "144 / 220". */
internal fun wholeText(value: Double): String = when {
    value % 1.0 == 0.0 -> value.toLong().toString()
    else -> decimalText(value, 1).trimEnd('0').trimEnd(',')
}

data class WeightedAverage(val value: Double?, val gradedCourses: Int, val totalCourses: Int)

/** Promedio ponderado por créditos, solo con cursos que reportan nota final. */
internal fun weightedAverage(grades: List<CourseGradeDetail>): WeightedAverage {
    var weighted = 0.0
    var weight = 0.0
    var graded = 0
    grades.forEach { detail ->
        val value = gradeValue(detail.finalGrade) ?: return@forEach
        val credits = gradeValue(detail.credits)?.takeIf { it > 0.0 } ?: return@forEach
        weighted += value * credits
        weight += credits
        graded++
    }
    return WeightedAverage(
        value = if (weight > 0.0) weighted / weight else null,
        gradedCourses = graded,
        totalCourses = grades.size,
    )
}

data class UnitPerformance(val course: String, val u1: Double?, val u2: Double?)

/** Primeras dos unidades de cada curso, en el orden reportado por Intranet. */
internal fun unitPerformance(grades: List<CourseGradeDetail>, limit: Int = 6): List<UnitPerformance> =
    grades.take(limit).map { detail ->
        UnitPerformance(
            course = courseDisplayName(detail.courseName),
            u1 = gradeValue(detail.units.getOrNull(0)?.total),
            u2 = gradeValue(detail.units.getOrNull(1)?.total),
        )
    }

data class AttendanceSummary(
    val course: String,
    val percentage: Double?,
    val attended: Int,
    val dictated: Int,
) {
    val absences: Int get() = (dictated - attended).coerceAtLeast(0)
}

internal fun attendanceSummaries(rows: List<CourseAttendance>?, limit: Int = 3): List<AttendanceSummary> =
    rows.orEmpty().take(limit).map { row ->
        AttendanceSummary(
            course = courseDisplayName(row.course),
            percentage = row.percentage,
            attended = row.attended,
            dictated = row.dictated,
        )
    }

/** Asistencia global ponderada por clases dictadas; la media simple de cursos engaña. */
internal fun globalAttendance(rows: List<CourseAttendance>?): Double? {
    val dictated = rows.orEmpty().sumOf { it.dictated }
    val attended = rows.orEmpty().sumOf { it.attended }
    return if (dictated > 0 && attended in 0..dictated) attended * 100.0 / dictated else null
}
