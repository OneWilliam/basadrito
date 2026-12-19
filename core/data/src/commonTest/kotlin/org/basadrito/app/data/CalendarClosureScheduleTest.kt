package org.basadrito.app.data

import kotlin.test.Test
import kotlin.test.assertEquals
import org.basadrito.app.data.repository.withoutRecurringClassesInClosure
import org.basadrito.app.domain.academic.AcademicClass
import org.basadrito.app.domain.calendar.CalendarMonth

class CalendarClosureScheduleTest {
    private fun row(
        date: String,
        course: String = "Curso ficticio",
        room: String = "ESIS-Aula 99",
        start: String = "08:40",
    ) = AcademicClass(course, room, "Lunes", start, "10:20", "${date}T$start:00", "${date}T10:20:00")

    @Test
    fun dropsOnlyTheRepeatedSlotInAdministrativeWeek() {
        val standard = row("2026-12-14")
        val substitutionWeekSlot = row("2026-12-21")
        val stale = row("2026-12-28")
        val differentTime = row("2026-12-28", start = "09:40")
        val oneOff = row("2026-12-29")
        val input = listOf(standard, substitutionWeekSlot, stale, differentTime, oneOff)
        assertEquals(
            listOf(standard, substitutionWeekSlot, differentTime, oneOff),
            withoutRecurringClassesInClosure(CalendarMonth(2026, 12), input),
        )
    }

    @Test
    fun keepsUnknownCampusTarataAndExplicitExamsEvenWhenRecurring() {
        val input =
            listOf("Aula 1", "Tarata · ESIS-LAB 01", "ESIS-LAB 02 · Exámenes").flatMap { room ->
                listOf(row("2026-12-14", room = room), row("2026-12-28", room = room))
            }
        assertEquals(input, withoutRecurringClassesInClosure(CalendarMonth(2026, 12), input))
        assertEquals(input, withoutRecurringClassesInClosure(CalendarMonth(2027, 1), input))
    }
}
