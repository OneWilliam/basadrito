package org.basadrito.app.feature.dashboard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.basadrito.app.domain.academic.CourseContentSection
import org.basadrito.app.domain.academic.CourseGradeDetail
import org.basadrito.app.domain.courses.CourseSummary

/** Presentation state for the two independently loaded sources of a course. */
internal class CourseDetailData(
    private val model: DashboardViewModel,
    private val course: CourseSummary,
) {
    var grades by mutableStateOf<Result<List<CourseGradeDetail>>?>(null)
        private set

    var contents by mutableStateOf<Result<List<CourseContentSection>>?>(null)
        private set

    suspend fun loadGrades() {
        val period = coursePeriod(course)
        grades =
            if (period == null) Result.failure(IllegalStateException("Período no disponible"))
            else model.courseGrades(period)
    }

    suspend fun loadContents() {
        contents = model.courseContents(course.id)
    }
}
