package org.basadrito.app.data.repository

import org.basadrito.app.data.intranet.format.addDays
import org.basadrito.app.domain.academic.AcademicClass
import org.basadrito.app.domain.calendar.CalendarMonth

/**
 * General UNJBG calendar 2026-II (RCU 24588, p. 3): 28–31 December is
 * administrative closure, not another week of regular classes. Do not apply
 * that calendar to an unknown campus, to one-off entries, or to exams.
 */
internal fun withoutRecurringClassesInClosure(
    month: CalendarMonth,
    classes: List<AcademicClass>,
): List<AcademicClass> {
    if (month.key != "2026-12") return classes
    val regularSlots = classes.filter { it.isGeneralCampusClassroom() }.groupBy {
        it.startIso.take(10)
    }.mapValues { (_, slots) -> slots.map { it.regularSlot() }.toSet() }

    return classes.filterNot { event ->
        val day = event.startIso.take(10)
        day in "2026-12-28".."2026-12-31" &&
            event.isGeneralCampusClassroom() &&
            listOf(7, 14, 21).any { days ->
                // The same weekday, course, room and hours were already in the month.
                event.regularSlot() in regularSlots[addDays(day, -days)].orEmpty()
            }
    }
}

private val htmlTag = Regex("<[^>]*>")
private val whitespace = Regex("\\s+")
private val esisRoom = Regex("\\bESIS\\s*[-–]\\s*(?:AULA|LAB(?:ORATORIO)?)\\b", RegexOption.IGNORE_CASE)
private val explicitSpecialEvent = Regex(
    "\\b(?:ex[aá]men(?:es)?|evaluaci[oó]n(?:es)?|sustitutorios?|recuperaci[oó]n|reprogramaci[oó]n|tarata)\\b",
    RegexOption.IGNORE_CASE,
)

private fun AcademicClass.normalizedRoom(): String =
    detail.replace(htmlTag, " ").trim().replace(whitespace, " ")

private fun AcademicClass.isGeneralCampusClassroom(): Boolean =
    // ESIS-Aula / ESIS-Lab are identifiable Tacna classroom labels. We do not
    // guess the campus from a plain "Aula 1" or a Moodle course title.
    esisRoom.containsMatchIn(normalizedRoom()) &&
        !explicitSpecialEvent.containsMatchIn("$course ${normalizedRoom()}")

private data class RegularSlot(
    val course: String,
    val room: String,
    val start: String,
    val end: String,
)

private fun AcademicClass.regularSlot() = RegularSlot(
    course.replace(htmlTag, " ").trim().replace(whitespace, " ").lowercase(),
    normalizedRoom().lowercase(),
    startTime,
    endTime,
)
