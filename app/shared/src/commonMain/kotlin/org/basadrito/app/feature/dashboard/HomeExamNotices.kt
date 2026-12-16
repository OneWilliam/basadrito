package org.basadrito.app.feature.dashboard

import kotlin.time.Instant
import org.basadrito.app.designsystem.HomeNotice
import org.basadrito.app.domain.academic.InstitutionalAcademicCalendar
import org.basadrito.app.domain.calendar.institutionDate
import org.basadrito.app.domain.courses.CourseSummary

private const val EXAM_NOTICE_PREFIX = "exam:"

internal fun HomeNotice.isExamNotice(): Boolean = id.startsWith(EXAM_NOTICE_PREFIX)

internal fun examNotices(courses: List<CourseSummary>, now: Instant): List<HomeNotice> {
    val period = courses.map(::coursePeriod).distinct().singleOrNull() ?: return emptyList()
    val term =
        InstitutionalAcademicCalendar.terms.singleOrNull { it.id == period } ?: return emptyList()
    val date = institutionDate(now.epochSeconds)
    return term.exams.filter { date in it.startsOn..it.endsOn }.map { exam ->
        HomeNotice(
            id = "$EXAM_NOTICE_PREFIX$period:${exam.week}",
            title = exam.title,
            detail =
                "Semana ${exam.week} · ${shortExamDate(exam.startsOn)} al ${shortExamDate(exam.endsOn)}" +
                    " · Calendario general UNJBG. Confirma el horario con tu curso.",
            task = false,
        )
    }
}

private fun shortExamDate(date: String): String = "${date.takeLast(2)}/${date.substring(5, 7)}"
