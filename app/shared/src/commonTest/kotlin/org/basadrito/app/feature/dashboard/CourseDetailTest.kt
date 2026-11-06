package org.basadrito.app.feature.dashboard

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.basadrito.app.domain.courses.CourseSummary

class CourseDetailTest {
    @Test
    fun periodComesFromCourseIdentityRatherThanCurrentDate() {
        assertEquals("2026-II", coursePeriod(CourseSummary(1, "Curso", "26.2.19.084E1A")))
        assertEquals("2025-I", coursePeriod(CourseSummary(2, "25-I ESIS Curso", "")))
        assertNull(coursePeriod(CourseSummary(3, "Curso", "SIN-PERIODO")))
    }
}
