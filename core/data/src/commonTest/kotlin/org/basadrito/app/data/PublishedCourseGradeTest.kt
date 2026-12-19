package org.basadrito.app.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.basadrito.app.data.intranet.parser.GradeDetailParser
import org.basadrito.app.data.repository.toDomainCourseGrade
import org.basadrito.app.domain.academic.PublishedCourseGrade

class PublishedCourseGradeTest {
    @Test
    fun keepsTheNonOfficialRowNextToButSeparateFromTheTwoPartials() {
        val html =
            """
            <tr><th>Curso:</th><td><a>Curso sintético</a></td></tr>
            <tr class="grades"><td>1° PARCIAL</td><td style="font-weight:bold;">12,5</td></tr>
            <tr class="grades"><td>2° PARCIAL</td><td style="font-weight:bold;">15,25</td></tr>
            <tr>
              <th colspan="4"><b>Nota&nbsp;No&nbsp;Oficial:</b></th>
              <th colspan="2"><b>13,88</b></th>
            </tr>
            """.trimIndent()

        val detail = GradeDetailParser.parse(html).single().toDomainCourseGrade()
        assertEquals(listOf("12,5", "15,25"), detail.units.map { it.total })
        assertEquals(listOf(PublishedCourseGrade("Nota No Oficial", "13,88")), detail.publishedGrades)
        assertFalse(detail.publishedGrades.single().isFinal)
        assertNull(detail.finalGrade)
    }

    @Test
    fun keepsBothPublishedValuesAndOnlyTrustsTheExplicitOfficialOne() {
        val html =
            """
            <tr><th>Curso:</th><td><a>Curso sintético</a></td></tr>
            <tr><td>Nota No Oficial: <strong>12,75</strong></td></tr>
            <tr><th colspan="4">Nota Oficial:</th><td><span>14</span></td></tr>
            <tr><th>Curso:</th><td><a>Otro curso sintético</a></td></tr>
            <tr><th>Nota:</th><td>12</td></tr>
            """.trimIndent()

        val (first, second) = GradeDetailParser.parse(html).map { it.toDomainCourseGrade() }
        assertEquals(
            listOf(PublishedCourseGrade("Nota No Oficial", "12,75"), PublishedCourseGrade("Nota Oficial", "14")),
            first.publishedGrades,
        )
        assertEquals("14", first.finalGrade)
        assertTrue(first.publishedGrades.last().isFinal)
        assertEquals(listOf(PublishedCourseGrade("Nota", "12")), second.publishedGrades)
        assertNull(second.finalGrade)
    }

    @Test
    fun acceptsExplicitFinalAndDoesNotBorrowTheNextRowsValue() {
        val html =
            """
            <tr><th>Curso:</th><td><a>Curso sintético</a></td></tr>
            <tr><th>Nota</th><th>Estado</th></tr>
            <tr><th>Nota No Oficial:</th></tr>
            <tr><td>18</td></tr>
            <tr><th>Nota Final:</th><td>16,25</td></tr>
            """.trimIndent()

        val detail = GradeDetailParser.parse(html).single().toDomainCourseGrade()
        assertEquals(listOf(PublishedCourseGrade("Nota Final", "16,25")), detail.publishedGrades)
        assertEquals("16,25", detail.finalGrade)
    }
}
