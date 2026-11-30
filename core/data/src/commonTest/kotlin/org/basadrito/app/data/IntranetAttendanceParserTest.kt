package org.basadrito.app.data

import kotlin.test.Test
import kotlin.test.assertEquals
import org.basadrito.app.data.intranet.parser.IntranetHtmlParser

class IntranetAttendanceParserTest {
    private val page =
        """
        <select id="period" class="form-control select-term" name="periodo">
            <option value="2dad78aa-d023-45d2-34f9-08df4b35ff3f">2027-I</option>
            <option value="2631302b-a957-40be-f815-08ded7aabc07" selected>2026-II</option>
            <option value="ea7a2c44-362e-4da3-ad80-08de29dac7dd">2026-I</option>
            <option value="3b9a6a10-0000-0000-0000-000000000000">2025-NIVELACION</option>
        </select>
    """

    @Test
    fun everyOptionIsReturnedWithItsIdentifierAndLabel() {
        assertEquals(
            listOf(
                "2dad78aa-d023-45d2-34f9-08df4b35ff3f" to "2027-I",
                "2631302b-a957-40be-f815-08ded7aabc07" to "2026-II",
                "ea7a2c44-362e-4da3-ad80-08de29dac7dd" to "2026-I",
                "3b9a6a10-0000-0000-0000-000000000000" to "2025-NIVELACION",
            ),
            IntranetHtmlParser.parseAttendancePeriods(page).map { it.id to it.name },
        )
        assertEquals(
            "2631302b-a957-40be-f815-08ded7aabc07",
            IntranetHtmlParser.parseSelectedAttendancePeriod(page),
        )
    }

    @Test
    fun pageWithoutPeriodSelectorReturnsNoPeriods() {
        assertEquals(emptyList(), IntranetHtmlParser.parseAttendancePeriods("<table></table>"))
    }
}
