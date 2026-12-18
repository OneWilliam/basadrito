package org.basadrito.app.navigation

import kotlin.test.*
import org.basadrito.app.domain.academic.*
import org.basadrito.app.domain.courses.CourseSummary

class SearchTest {
    private val courses = listOf(CourseSummary(4, "Programación", "INF"))
    private val snapshot =
        AcademicSnapshot(
            teachers = mapOf(4 to "María"),
            tasks =
                listOf(
                    AcademicTask(
                        7,
                        4,
                        "Práctica final",
                        1797184800,
                        null,
                        SubmissionState.NEW,
                        false,
                    )
                ),
        )

    @Test
    fun emptySearchShowsOnlyShortcutsAndOpensGeneralAverages() {
        val shortcuts = searchHits("", courses, snapshot, emptyMap())
        assertTrue(shortcuts.all { it.kind == "Ir a" })
        assertEquals(AppDestination.Averages, shortcuts.single { it.title == "Promedios" }.target)
        assertTrue(shortcuts.any { it.target == AppDestination.CampusMap })
    }

    @Test
    fun findsTeachersAndOpensTheMatchingTask() {
        assertEquals(
            AppDestination.CourseDetail(4),
            searchHits("maria", courses, snapshot, emptyMap()).single().target,
        )
        val task = searchHits("inf practica", courses, snapshot, emptyMap()).single()
        assertEquals(AppDestination.CourseDetail(4, 7), task.target)
        assertTrue("2026" in task.detail)
    }

    @Test
    fun resourcesOnlyUseTheActiveCourses() {
        val sections =
            mapOf(
                4 to
                    listOf(
                        CourseContentSection("Inicio", emptyList()),
                        CourseContentSection("Unidad 2", listOf(CourseModule("Guía", "PDF", null))),
                    )
            )
        assertEquals(
            AppDestination.CourseDetail(4, sectionIndex = 1),
            searchHits("guia", courses, snapshot, sections).single().target,
        )
        assertTrue(searchHits("guia", emptyList(), snapshot, sections).isEmpty())
    }
}
