package org.basadrito.app.data.intranet

import org.basadrito.app.domain.academic.CourseGradeDetail
import org.basadrito.app.domain.academic.CourseGradeUnit

/** A selected institutional term must match exactly one option exposed by Intranet. */
internal suspend fun IntranetDataSource.readCourseGrades(period: String): List<CourseGradeDetail> {
    val periodOption =
        getPeriods().getOrThrow().singleOrNull {
            it.name.trim().equals(period, ignoreCase = true)
        } ?: error("No se pudo identificar el período del curso en Intranet.")
    val grades = getGradeDetails(periodOption.id).getOrThrow()
    return grades.map { row ->
        CourseGradeDetail(
            row.courseName,
            row.section,
            row.credits,
            row.formula,
            row.units.map {
                CourseGradeUnit(
                    it.unitName,
                    it.unitTotal,
                    it.ec,
                    it.ecPercent,
                    it.ed,
                    it.edPercent,
                    it.ep,
                    it.epPercent,
                )
            },
            row.reportedFinalGrade,
            row.studentSectionId,
            row.syllabusTeacherId,
        )
    }
}
