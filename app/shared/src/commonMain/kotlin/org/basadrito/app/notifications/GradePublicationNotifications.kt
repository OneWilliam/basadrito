package org.basadrito.app.notifications

import org.basadrito.app.domain.academic.CourseGradeDetail

interface GradePublicationNotifications {
    fun publishGradeSnapshot(accountId: String, period: String, grades: List<CourseGradeDetail>)
}

data class PublishedGradeUnit(
    val course: String,
    val section: String,
    val unit: String,
    val grades: Map<String, String>,
    val complete: Boolean,
) {
    // Length-prefix each identity part so punctuation in a course name cannot alias another unit.
    fun slotId(component: String): String =
        listOf(course, section, unit, component).joinToString("") { "${it.length}:$it" }

    fun message(newComponents: Set<String>): String {
        val details = grades.filterKeys { it in newComponents }
            .entries.joinToString(" · ") { (component, value) -> "$component: $value" }
        val name = if (section.isBlank()) course else "$course ($section)"
        val status = if (complete) "Todas las notas de $unit publicadas" else "Notas nuevas en $unit"
        return "$name: $status. $details"
    }
}

fun publishedGradeUnits(courses: List<CourseGradeDetail>): List<PublishedGradeUnit> =
    courses.flatMap { course ->
        course.units.mapNotNull { unit ->
            val components = listOf(
                Triple("EC", unit.ec, unit.ecPercent),
                Triple("ED", unit.ed, unit.edPercent),
                Triple("EP", unit.ep, unit.epPercent),
            ).filter { it.third > 0 }
            // A named unit without recognizable component rows is not a verified blank.
            if (components.isEmpty()) return@mapNotNull null
            val published = components.mapNotNull { (code, raw, _) ->
                val value = raw.trim()
                val numeric = value.replace(',', '.').toDoubleOrNull()
                if (numeric != null && numeric in 0.0..20.0) code to value else null
            }.toMap()
            PublishedGradeUnit(
                course = course.courseName.trim(),
                section = course.section.trim(),
                unit = unit.name.trim(),
                grades = published,
                complete = components.sumOf { it.third } == 100 && published.size == components.size,
            )
        }
    }.filter { it.course.isNotBlank() && it.unit.isNotBlank() }
