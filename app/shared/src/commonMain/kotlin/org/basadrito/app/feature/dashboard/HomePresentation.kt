package org.basadrito.app.feature.dashboard

import kotlin.time.Instant
import org.basadrito.app.domain.academic.AcademicClass
import org.basadrito.app.domain.academic.academicClassInstant
import org.basadrito.app.domain.academic.academicCourseDisplayName
import org.basadrito.app.domain.academic.academicCourseNameKey
import org.basadrito.app.domain.academic.nextAcademicClass
import org.basadrito.app.domain.calendar.CalendarMonth
import org.basadrito.app.domain.calendar.institutionDate
import org.basadrito.app.domain.courses.CourseSummary

/** Provider wrappers identify a period/section, not the subject's display name. */
internal fun courseDisplayName(raw: String): String = academicCourseDisplayName(raw)

internal fun courseNameKey(raw: String): String = academicCourseNameKey(raw)

internal fun civilClassInstant(iso: String): Instant? = academicClassInstant(iso)

internal fun nextClass(
    course: CourseSummary,
    allCourses: List<CourseSummary>,
    rows: List<AcademicClass>?,
    now: Instant,
): AcademicClass? = nextAcademicClass(course, allCourses, rows, now)

internal fun deadlineText(due: Long?, now: Long): String {
    if (due == null) return "Sin fecha"
    val date = institutionDate(due)
    val today = institutionDate(now)
    val days =
        (Instant.parse("${date}T00:00:00Z").epochSeconds -
            Instant.parse("${today}T00:00:00Z").epochSeconds) / 86400
    return when {
        due < now -> "Vencida"
        days == 0L -> "Hoy"
        days == 1L -> "Mañana"
        else -> "$days días"
    }
}

internal fun institutionDateLabel(date: String): String {
    val month = CalendarMonth.containing(date)
    val day = date.takeLast(2).toInt()
    val weekday =
        listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")[
            (month.mondayOffset + day - 1) % 7]
    val name =
        listOf(
            "enero",
            "febrero",
            "marzo",
            "abril",
            "mayo",
            "junio",
            "julio",
            "agosto",
            "septiembre",
            "octubre",
            "noviembre",
            "diciembre",
        )[month.month - 1]
    return "$weekday $day de $name"
}
