package org.basadrito.app.feature.dashboard

import org.basadrito.app.domain.academic.CourseAttendance
import org.basadrito.app.domain.academic.CourseGradeDetail
import org.basadrito.app.domain.courses.CourseSummary

/**
 * Métricas derivadas del Intranet. Ninguna función inventa valores: cuando el dato no existe
 * devuelve `null` y la UI muestra un estado neutro.
 */

/** Acepta "14,82", "14.82" y "-" (sin dato). */
internal fun gradeValue(raw: String?): Double? {
    val text = raw?.trim()?.replace(',', '.') ?: return null
    if (text.isEmpty() || text == "-") return null
    return text.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
}

/** Keep the displayed digits and decimal separator from Intranet. */
internal fun gradeFromPortalText(raw: String?): String? =
    raw?.trim()?.takeIf { gradeValue(it)?.let { number -> number <= 20.0 } == true }

internal fun publishedCourseGrades(detail: CourseGradeDetail?): List<Pair<String, String>> {
    if (detail == null) return emptyList()
    return detail.publishedGrades.map {
        val display = it.value.trim().takeUnless { value -> value in setOf("", "-", "–", "—") } ?: "—"
        it.label to display
    }.ifEmpty { gradeFromPortalText(detail.finalGrade)?.let { listOf("Nota final" to it) }.orEmpty() }
}

/** The tab summary must not confuse published components or a provisional mark with a final grade. */
internal fun courseGradeOverviewLabel(detail: CourseGradeDetail?, loading: Boolean): String {
    if (loading) return "Cargando…"
    if (detail == null) return "Sin datos"

    gradeFromPortalText(detail.finalGrade)?.let { value ->
        val label = detail.publishedGrades.firstOrNull {
            it.isFinal && gradeFromPortalText(it.value) == value
        }?.label
        return when (label) {
            "Nota Oficial" -> "Oficial: $value"
            "Nota Final" -> "Final: $value"
            else -> value
        }
    }
    detail.publishedGrades.firstNotNullOfOrNull { mark ->
        if (mark.isFinal) null
        else gradeFromPortalText(mark.value)?.let { value ->
            if (mark.label.equals("Nota No Oficial", ignoreCase = true)) "No oficial: $value"
            else "Nota: $value"
        }
    }?.let { return it }
    val hasPartial = detail.units.any { unit ->
        gradeFromPortalText(unit.total) != null ||
            (unit.ecPercent > 0 && gradeFromPortalText(unit.ec) != null) ||
            (unit.edPercent > 0 && gradeFromPortalText(unit.ed) != null) ||
            (unit.epPercent > 0 && gradeFromPortalText(unit.ep) != null)
    }
    return if (hasPartial) "Hay parciales" else "Sin notas"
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
internal fun unitPerformance(
    grades: List<CourseGradeDetail>,
    limit: Int = 6,
): List<UnitPerformance> =
    grades
        .mapNotNull { detail ->
            val unit1 = gradeValue(detail.units.getOrNull(0)?.total)
            val unit2 = gradeValue(detail.units.getOrNull(1)?.total)
            // Solo entran cursos con al menos una nota: un curso sin notas no es un
            // hueco en la gráfica, es un curso que aún no tiene nada que mostrar.
            if (unit1 == null && unit2 == null) null
            else
                UnitPerformance(
                    course = courseDisplayName(detail.courseName),
                    u1 = unit1,
                    u2 = unit2,
                )
        }
        .take(limit)

data class AttendanceSummary(
    val course: String,
    val percentage: Double?,
    val attended: Int,
    val dictated: Int,
) {
    val absences: Int
        get() = (dictated - attended).coerceAtLeast(0)

    /** Solo hay porcentaje y faltas cuando Intranet reportó clases dictadas. */
    val hasRecords: Boolean
        get() = dictated > 0
}

/**
 * Filas de asistencia. Si Intranet no reporta registros, la tarjeta no se declara vacía: se listan
 * los cursos del período con porcentaje desconocido y cero faltas, que es lo que el alumno ve
 * mientras no hay clases dictadas.
 */
internal fun attendanceSummaries(
    rows: List<CourseAttendance>?,
    limit: Int = 3,
    courses: List<CourseSummary> = emptyList(),
): List<AttendanceSummary> {
    val current = rows.orEmpty()
    if (current.isNotEmpty()) {
        return current.take(limit).map { row ->
            AttendanceSummary(
                course = courseDisplayName(row.course),
                percentage = row.percentage,
                attended = row.attended,
                dictated = row.dictated,
            )
        }
    }
    return courses.take(limit).map { course ->
        AttendanceSummary(
            course = courseDisplayName(course.name),
            percentage = null,
            attended = 0,
            dictated = 0,
        )
    }
}

/** Asistencia global ponderada por clases dictadas; la media simple de cursos engaña. */
internal fun globalAttendance(rows: List<CourseAttendance>?): Double? {
    val dictated = rows.orEmpty().sumOf { it.dictated }
    val attended = rows.orEmpty().sumOf { it.attended }
    return if (dictated > 0 && attended in 0..dictated) attended * 100.0 / dictated else null
}
