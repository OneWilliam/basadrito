package org.basadrito.app.data

import kotlin.test.Test
import kotlin.test.assertEquals
import org.basadrito.app.data.intranet.parser.GradeDetailParser

class GradeDetailParserTest {
    @Test
    fun preservesDecimalScoresAndMissingComponents() {
        val html =
            """
            Curso:</th><td><a>Curso de prueba</a></td>
            <tr class="grades"><td>UNIDAD 1</td><td style="font-weight:bold;">14,25</td></tr>
            <tr><td>&emsp;&emsp;EC</td><td data-value="40">40 %</td><td>12,5</td></tr>
            <tr><td>&emsp;&emsp;ED</td><td data-value="30">30 %</td><td>15.75</td></tr>
            <tr><td>&emsp;&emsp;EP</td><td data-value="30">30 %</td><td>-</td></tr>
            """
                .trimIndent()
        val unit = GradeDetailParser.parse(html).single().units.single()
        assertEquals("14,25", unit.unitTotal)
        assertEquals("12,5", unit.ec)
        assertEquals("15.75", unit.ed)
        assertEquals("-", unit.ep)
        assertEquals(40, unit.ecPercent)
    }
}
