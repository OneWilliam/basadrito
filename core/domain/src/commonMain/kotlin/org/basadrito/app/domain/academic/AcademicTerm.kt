package org.basadrito.app.domain.academic

import kotlin.time.Instant

/**
 * Institutional civil dates, inclusive end. Weeks count calendar weeks from the start of classes.
 */
data class AcademicTerm(
    val id: String,
    val startsOn: String,
    val endsOn: String,
    val sourceUrl: String,
    val exams: List<AcademicExamWindow> = emptyList(),
) {
    private fun day(date: String) = Instant.parse("${date}T00:00:00Z").epochSeconds / 86400

    fun weekOn(date: String): Pair<Int, Int>? {
        val start = day(startsOn)
        val end = day(endsOn)
        require(end >= start)
        val current = day(date)
        if (current !in start..end) return null
        return ((current - start) / 7 + 1).toInt() to ((end - start) / 7 + 1).toInt()
    }
}

/** An exam period in the general calendar, not an individual exam appointment. */
data class AcademicExamWindow(
    val week: Int,
    val title: String,
    val startsOn: String,
    val endsOn: String,
)

/** Published institution calendar; other periods need their own verified entry. */
object InstitutionalAcademicCalendar {
    val terms =
        listOf(
            AcademicTerm(
                "2026-II",
                "2026-08-24",
                "2026-12-31",
                sourceUrl = "https://www.gob.pe/institucion/unjbg/normas-legales/8120088-24588-2026-un-jbg",
                exams =
                    listOf(
                        AcademicExamWindow(17, "Exámenes de segunda unidad", "2026-12-14", "2026-12-18"),
                        AcademicExamWindow(18, "Exámenes sustitutorios", "2026-12-21", "2026-12-24"),
                    ),
            )
        )
}
