package org.basadrito.app.notifications

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import org.basadrito.app.domain.academic.AcademicTerm
import org.basadrito.app.domain.calendar.institutionDate

class GradePublicationPeriodTest {
    @Test
    fun aCrossoverDoesNotKeepPollingThePreviousTerm() {
        val terms = listOf(
            AcademicTerm("2026-II", "2026-08-24", "2026-12-31", "fixture"),
            AcademicTerm("2027-I", "2027-04-01", "2027-07-31", "fixture"),
        )
        assertEquals("2026-II", gradeNotificationPeriod("2026-12-31", terms))
        assertNull(gradeNotificationPeriod("2027-01-01", terms))
        assertEquals("2027-I", gradeNotificationPeriod("2027-04-01", terms))
    }

    @Test
    fun overlappingTermsPauseRatherThanPickingArbitrarily() {
        val terms = listOf(
            AcademicTerm("A", "2026-08-24", "2026-12-31", "fixture"),
            AcademicTerm("B", "2026-12-01", "2027-02-01", "fixture"),
        )
        assertNull(gradeNotificationPeriod("2026-12-19", terms))
    }

    @Test
    fun publishedTermEndsAtMidnightInTacna() {
        val before = institutionDate(Instant.parse("2027-01-01T04:59:59Z").epochSeconds)
        val after = institutionDate(Instant.parse("2027-01-01T05:00:00Z").epochSeconds)
        assertEquals("2026-II", gradeNotificationPeriod(before))
        assertNull(gradeNotificationPeriod(after))
    }
}
