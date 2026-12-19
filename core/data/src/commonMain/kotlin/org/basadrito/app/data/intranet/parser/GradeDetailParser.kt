package org.basadrito.app.data.intranet.parser

import org.basadrito.app.data.intranet.dto.CourseGradeDetail
import org.basadrito.app.data.intranet.dto.PublishedCourseGradeRow
import org.basadrito.app.data.intranet.dto.UnitGradeDetail

object GradeDetailParser {

    fun parse(html: String): List<CourseGradeDetail> {
        val courses = mutableListOf<CourseGradeDetail>()

        val matches = COURSE_BLOCK.findAll(html).toList()
        for ((index, match) in matches.withIndex()) {
            val courseName = match.groupValues[1].cleanHtml()
            val startIndex = match.range.last + 1
            val nextCourse = matches.getOrNull(index + 1)?.range?.first ?: html.length
            val section = html.substring(startIndex, nextCourse)
            val syllabus = syllabusAttributes(section)

            val units = parseUnits(section)
            val publishedGrades = parsePublishedGrades(section)

            courses +=
                CourseGradeDetail(
                    courseName = courseName,
                    section = fieldIn(section, "Secci.n"),
                    credits = fieldIn(section, "Cr.ditos"),
                    formula = fieldIn(section, "F.rmula"),
                    units = units,
                    reportedFinalGrade = reportedFinalGrade(publishedGrades),
                    studentSectionId = syllabus?.first.orEmpty(),
                    syllabusTeacherId = syllabus?.second.orEmpty(),
                    publishedGrades = publishedGrades,
                )
        }
        return courses
    }

    private fun parsePublishedGrades(section: String): List<PublishedCourseGradeRow> {
        val cells = GRADE_CELL.findAll(section).toList()
        return cells.mapIndexedNotNull { index, cell ->
            val text = cell.groupValues[2].cleanHtml()
            val label = canonicalGradeLabel(text.substringBefore(':')) ?: return@mapIndexedNotNull null
            val inline = text.substringAfter(':', "").trim()
            val value = inline.ifEmpty {
                // Never borrow a value from the next row or the next course.
                val next = cells.getOrNull(index + 1) ?: return@mapIndexedNotNull null
                if (section.substring(cell.range.last + 1, next.range.first).isNotBlank())
                    return@mapIndexedNotNull null
                next.groupValues[2].cleanHtml()
            }
            if (value.isBlank() || canonicalGradeLabel(value.substringBefore(':')) != null)
                return@mapIndexedNotNull null
            // A unit-table column heading such as "Nota" cannot make another heading a grade.
            if (':' !in text && !BARE_GRADE.matches(value)) return@mapIndexedNotNull null
            PublishedCourseGradeRow(label, value)
        }.distinct()
    }

    private fun reportedFinalGrade(rows: List<PublishedCourseGradeRow>): String? {
        val official = rows.filter { it.label == "Nota Oficial" }
        val final = official.ifEmpty { rows.filter { it.label == "Nota Final" } }
        return final.map { it.value }.distinct().singleOrNull()
    }

    private fun canonicalGradeLabel(text: String): String? =
        when (text.replace('\u00A0', ' ').trim().replace(WHITESPACE, " ").lowercase()) {
            "nota no oficial" -> "Nota No Oficial"
            "nota oficial" -> "Nota Oficial"
            "nota final" -> "Nota Final"
            "nota" -> "Nota"
            else -> null
        }

    private val WHITESPACE = Regex("""\s+""")
    private val BARE_GRADE = Regex("""\d+(?:[.,]\d+)?|[-–—]""")

    // Match innermost table cells, including a value inside another <th colspan="...">.
    private val GRADE_CELL = Regex(
        """<(t[dh])\b[^>]*>((?:(?!</?t[dh]\b)[\s\S])*?)</\1\s*>""",
        RegexOption.IGNORE_CASE,
    )

    private fun parseUnits(section: String): List<UnitGradeDetail> {
        val units = mutableListOf<UnitGradeDetail>()

        for (block in section.split(UNIT_SPLIT)) {
            if (!block.contains("UNIDAD") && !block.contains("PARCIAL")) continue

            val rawName = UNIT_NAME.find(block)?.value?.trim() ?: continue
            val unitName = decodeHtmlEntities(rawName)

            val unitTotal =
                TOTAL_BOLD.find(block)?.groupValues?.get(1)
                    ?: TOTAL_CENTER.find(block)?.groupValues?.get(1)
                    ?: "-"

            val ec = componentGrade(block, "EC")
            val ed = componentGrade(block, "ED")
            val ep = componentGrade(block, "EP")

            units +=
                UnitGradeDetail(
                    unitName = unitName,
                    ec = ec?.grade ?: "-",
                    ecPercent = ec?.percent ?: 0,
                    ed = ed?.grade ?: "-",
                    edPercent = ed?.percent ?: 0,
                    ep = ep?.grade ?: "-",
                    epPercent = ep?.percent ?: 0,
                    unitTotal = unitTotal,
                )
        }
        return units
    }

    private fun componentGrade(block: String, code: String): ComponentGrade? {
        val regex =
            Regex(
                "&emsp;&emsp;$code</td>\\s*<td[^>]*data-value=\"(\\d+)\">\\s*(\\d+)\\s*%</td>[\\s\\S]*?<td[^>]*>([\\d.,\\-]+)"
            )
        val match = regex.find(block) ?: return null
        return ComponentGrade(
            percent = match.groupValues[2].toIntOrNull() ?: 0,
            grade = match.groupValues[3],
        )
    }

    private data class ComponentGrade(val percent: Int, val grade: String)

    private fun fieldIn(section: String, label: String): String =
        Regex("$label:\\s*</th>\\s*<td[^>]*>([\\s\\S]*?)</td>")
            .find(section)
            ?.groupValues
            ?.get(1)
            ?.cleanHtml() ?: ""

    private val COURSE_BLOCK = Regex("Curso:\\s*</th>\\s*<td[^>]*>\\s*<a>\\s*([\\s\\S]*?)\\s*</a>")

    private val UNIT_SPLIT =
        Regex(
            "(?=<tr class=\"grades\"[^>]*>\\s*<td[^>]*>\\s*(?:&emsp;)?(?:UNIDAD|\\d+[\u00B0&#x]*[0-9Bb]*;?\\s*PARCIAL))"
        )

    private val UNIT_NAME = Regex("UNIDAD\\s*\\d+|\\d+[\u00B0&#x]*[0-9Bb]*;?\\s*PARCIAL")

    private val TOTAL_BOLD = Regex("""font-weight:bold;">\s*([\d.,]+)\s*</td>""")
    private val TOTAL_CENTER = Regex("""text-align:center;">\s*([\d.,]+)\s*</td>""")
}
