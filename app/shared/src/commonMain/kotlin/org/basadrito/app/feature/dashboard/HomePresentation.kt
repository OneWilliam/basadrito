package org.basadrito.app.feature.dashboard

import org.basadrito.app.domain.academic.AcademicClass
import org.basadrito.app.domain.courses.CourseSummary
import org.basadrito.app.domain.calendar.CalendarMonth
import org.basadrito.app.domain.calendar.institutionDate
import kotlin.time.Instant

private val periodWrapper = Regex("^\\d{2}-[IVX]+\\s+[A-Z]{2,8}\\s+")
private val leadingCourseCode = Regex("^\\d{2}\\.[0-9A-Z]{5,9}(?:\\s*[-–]\\s*|\\s+)")
private val parenthesizedSection = Regex("\\s*\\([A-Z]\\)$")
private val trailingSection = Regex("-[A-Z](?:\\s+F\\d+)?$")
private val nonNameCharacters = Regex("[^\\p{L}\\p{N}]")
private val explicitTimezone = Regex("(?:Z|[+-]\\d{2}:\\d{2})$")

/** Provider wrappers identify a period/section, not the subject's display name. */
internal fun courseDisplayName(raw: String): String = raw.trim()
    .replace(periodWrapper, "")
    .replace(leadingCourseCode, "")
    .replace(parenthesizedSection, "")
    .replace(trailingSection, "").trim()

internal fun courseNameKey(raw: String): String = courseDisplayName(raw).lowercase()
    .replace('á', 'a').replace('é', 'e').replace('í', 'i').replace('ó', 'o').replace('ú', 'u').replace('ü', 'u')
    .replace(nonNameCharacters, "")

internal fun civilClassInstant(iso: String): Instant? = runCatching {
    Instant.parse(if (explicitTimezone.containsMatchIn(iso)) iso else iso + "-05:00")
}.getOrNull()

internal fun nextClass(course: CourseSummary, allCourses: List<CourseSummary>, rows: List<AcademicClass>?, now: Instant): AcademicClass? =
    rows?.filter { row -> matchesCourse(course, row.course) && allCourses.count { matchesCourse(it, row.course) } == 1 &&
        civilClassInstant(row.endIso)?.let { it > now } == true }
        ?.minByOrNull { civilClassInstant(it.startIso)?.epochSeconds ?: Long.MAX_VALUE }

internal fun deadlineText(due: Long?, now: Long): String {
    if (due == null) return "Sin fecha"
    val date = institutionDate(due)
    val today = institutionDate(now)
    val days = (Instant.parse("${date}T00:00:00Z").epochSeconds - Instant.parse("${today}T00:00:00Z").epochSeconds) / 86400
    return when { due < now -> "Vencida"; days == 0L -> "Hoy"; days == 1L -> "Mañana"; else -> "$days días" }
}

internal fun institutionDateLabel(date: String): String {
    val month = CalendarMonth.containing(date)
    val day = date.takeLast(2).toInt()
    val weekday = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")[(month.mondayOffset + day - 1) % 7]
    val name = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")[month.month - 1]
    return "$weekday $day de $name"
}
