package org.basadrito.app.data.intranet

import org.basadrito.app.data.intranet.dto.CourseGradeDetail as IntranetCourseGradeDetail
import org.basadrito.app.domain.academic.CourseGradeDetail
import org.basadrito.app.domain.academic.CourseGradeUnit
import org.basadrito.app.domain.academic.PublishedCourseGrade

/** A selected institutional term must match exactly one option exposed by Intranet. */
internal suspend fun IntranetDataSource.readCourseGrades(period: String): List<CourseGradeDetail> {
    val periodOption =
        getPeriods().getOrThrow().singleOrNull {
            it.name.trim().equals(period, ignoreCase = true)
        } ?: error("No se pudo identificar el período del curso en Intranet.")
    return getGradeDetails(periodOption.id).getOrThrow().map(IntranetCourseGradeDetail::toDomainCourseGrade)
}

internal fun IntranetCourseGradeDetail.toDomainCourseGrade(): CourseGradeDetail =
    CourseGradeDetail(
        courseName = courseName,
        section = section,
        credits = credits,
        formula = formula,
        units = units.map {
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
        finalGrade = reportedFinalGrade,
        studentSectionId = studentSectionId,
        syllabusTeacherId = syllabusTeacherId,
        publishedGrades = publishedGrades.map { PublishedCourseGrade(it.label, it.value) },
    )
