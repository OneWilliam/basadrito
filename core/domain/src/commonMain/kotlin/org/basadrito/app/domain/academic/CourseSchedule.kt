package org.basadrito.app.domain.academic

import kotlin.time.Instant
import org.basadrito.app.domain.courses.CourseSummary

private val periodWrapper = Regex("^\\d{2}-[IVX]+\\s+[A-Z]{2,8}\\s+")
private val leadingCourseCode = Regex("^\\d{2}\\.[0-9A-Z]{5,9}(?:\\s*[-–]\\s*|\\s+)")
private val parenthesizedSection = Regex("\\s*\\([A-Z]\\)$")
private val trailingSection = Regex("-[A-Z](?:\\s+F\\d+)?$")
private val nonNameCharacters = Regex("[^\\p{L}\\p{N}]")
private val courseCodePattern = Regex("\\b\\d{2}\\.[0-9A-Z]{5,9}\\b")
private val moodleShortCode =
    Regex("^\\d{2}\\.[12]\\.(\\d{2}\\.(?:\\d{5}|\\d{3}E\\d+|\\d{2}ELC\\d+))[A-Z]$")
private val explicitTimezone = Regex("(?:Z|[+-]\\d{2}:\\d{2})$")

fun academicCourseDisplayName(raw: String): String =
    raw.trim()
        .replace(periodWrapper, "")
        .replace(leadingCourseCode, "")
        .replace(parenthesizedSection, "")
        .replace(trailingSection, "")
        .trim()

fun academicCourseNameKey(raw: String): String =
    academicCourseDisplayName(raw)
        .lowercase()
        .replace('á', 'a')
        .replace('é', 'e')
        .replace('í', 'i')
        .replace('ó', 'o')
        .replace('ú', 'u')
        .replace('ü', 'u')
        .replace(nonNameCharacters, "")

/** A code mismatch always wins over a similar name. A caller must also check uniqueness. */
fun matchesAcademicCourse(course: CourseSummary, external: String): Boolean {
    val a =
        moodleShortCode.matchEntire(course.shortName.trim())?.groupValues?.get(1)
            ?: courseCodePattern.find(course.name)?.value
            ?: courseCodePattern.find(course.shortName)?.value
    val b = courseCodePattern.find(external)?.value
    if (a != null && b != null) return a == b
    return academicCourseNameKey(external).isNotEmpty() &&
        academicCourseNameKey(course.name) == academicCourseNameKey(external)
}

/** Returns a match only when the external name identifies one enrolled course and one row. */
fun <T> uniqueCourseMatch(
    course: CourseSummary,
    allCourses: List<CourseSummary>,
    rows: List<T>?,
    name: (T) -> String,
): T? =
    rows
        ?.filter { row ->
            matchesAcademicCourse(course, name(row)) &&
                allCourses.count { matchesAcademicCourse(it, name(row)) } == 1
        }
        ?.singleOrNull()

fun matchingCourseClasses(
    course: CourseSummary,
    allCourses: List<CourseSummary>,
    rows: List<AcademicClass>?,
): List<AcademicClass>? = rows?.filter { row ->
    matchesAcademicCourse(course, row.course) &&
        allCourses.count { matchesAcademicCourse(it, row.course) } == 1
}

fun academicClassInstant(iso: String): Instant? = runCatching {
    Instant.parse(if (explicitTimezone.containsMatchIn(iso)) iso else iso + "-05:00")
}
    .getOrNull()

fun nextAcademicClass(
    course: CourseSummary,
    allCourses: List<CourseSummary>,
    rows: List<AcademicClass>?,
    now: Instant,
): AcademicClass? =
    matchingCourseClasses(course, allCourses, rows)
        ?.filter {
            val start = academicClassInstant(it.startIso)
            val end = academicClassInstant(it.endIso)
            start != null && end != null && end > start && end > now
        }
        ?.minByOrNull { academicClassInstant(it.startIso)!!.epochSeconds }
