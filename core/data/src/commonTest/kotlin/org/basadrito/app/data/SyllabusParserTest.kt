package org.basadrito.app.data

import kotlin.test.Test
import kotlin.test.assertEquals
import org.basadrito.app.data.intranet.parser.GradeDetailParser
import org.basadrito.app.data.intranet.parser.IntranetHtmlParser

class SyllabusParserTest {
    @Test
    fun missingButtonNeverBorrowsTheNextCoursesSyllabus() {
        val html =
            """
            Curso:</th><td><a>Primer curso</a></td>
            Curso:</th><td><a>Segundo curso</a></td>
            <button data-syllabusTeacherId='teacher-2' data-studentSectionId='student-2'></button>
            """
                .trimIndent()

        val details = GradeDetailParser.parse(html)
        assertEquals(listOf("Primer curso", "Segundo curso"), details.map { it.courseName })
        assertEquals(listOf("", "student-2"), details.map { it.studentSectionId })
        assertEquals(listOf("", "teacher-2"), details.map { it.syllabusTeacherId })

        val grades = IntranetHtmlParser.parseGrades(html, "2026-II")
        assertEquals(listOf("", "student-2"), grades.map { it.studentSectionId })
        assertEquals(listOf("", "teacher-2"), grades.map { it.syllabusTeacherId })
    }

    @Test
    fun ambiguousButtonsDoNotSelectASyllabus() {
        val html =
            """
            Curso:</th><td><a>Curso</a></td>
            <button data-studentSectionId="one" data-syllabusTeacherId="a"></button>
            <button data-studentSectionId="two" data-syllabusTeacherId="b"></button>
            """
                .trimIndent()
        assertEquals("", GradeDetailParser.parse(html).single().studentSectionId)
        assertEquals("", IntranetHtmlParser.parseGrades(html, "2026-II").single().studentSectionId)
    }
}
