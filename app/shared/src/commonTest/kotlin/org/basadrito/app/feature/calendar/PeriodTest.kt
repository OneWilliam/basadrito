package org.basadrito.app.feature.calendar

import kotlin.test.Test
import kotlin.test.assertEquals

class PeriodTest {
    @Test
    fun stepAcrossMonthAndYearBoundaries() {
        assertEquals("2024-02-29", shiftDay("2024-03-01", -1))
        assertEquals("2027-01-04", shiftDay("2026-12-28", 7))
        assertEquals("2026-12-28", shiftDay("2027-01-04", -7))
    }
}
