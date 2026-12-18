package org.basadrito.app.feature.tools

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.basadrito.app.domain.academic.CourseContentSection
import org.basadrito.app.domain.academic.CourseFile
import org.basadrito.app.domain.academic.CourseGradeDetail
import org.basadrito.app.domain.academic.CourseGradeUnit
import org.basadrito.app.domain.academic.CourseModule
import org.basadrito.app.domain.courses.CourseSummary
import org.basadrito.app.navigation.AppDestination

class ConsultantAcademicResultsTest {
    private val databases = CourseSummary(1, "Base de Datos II", "BD-II")
    private val networks = CourseSummary(2, "Redes II", "RED-II")

    @Test
    fun rendersActualRegisteredGradesAndKeepsMissingValuesExplicit() {
        val unit = CourseGradeUnit("Unidad 1", "14", "16", 40, "12", 30, "—", 30)
        val grades = listOf(
            CourseGradeDetail("Base de Datos II", "A", "4", "", listOf(unit), null),
            CourseGradeDetail("Redes II", "A", "3", "", emptyList(), "15"),
        )
        val result = assertNotNull(
            consultantGradeCards("¿Mis notas de BASE DE DATOS II?", listOf(databases, networks), Result.success(grades))
        )
        val card = result.cards.single()
        assertContains(card.source, "Intranet")
        assertContains(card.rows.first(), "sin nota")
        assertContains(card.rows.last(), "EC 16")
        assertContains(card.rows.last(), "EP sin nota")
        assertEquals(AppDestination.CourseDetail(1), card.destination)
    }

    @Test
    fun unavailableGradesNeverManufactureAResult() {
        val result = assertNotNull(consultantGradeCards("Mis calificaciones", listOf(databases), null))
        assertTrue(result.cards.isEmpty())
        assertContains(result.text, "Aún no")
        assertNull(consultantGradeCards("Simular las notas", listOf(databases), null))
    }

    @Test
    fun resolvesNamedCourseFileAndItsActualSection() = runTest {
        val pdf = CourseFile("Índices BTree.pdf", "application/pdf", 8)
        val other = CourseFile("Índices BTree.txt", "text/plain", 9)
        val requested = mutableListOf<Int>()
        val result = assertNotNull(
            resolveConsultantAcademicCards("PDF de índices de Base de Datos II", listOf(databases, networks), null) {
                requested += it
                Result.success(listOf(
                    CourseContentSection("Presentación", emptyList()),
                    CourseContentSection("Semana 3", listOf(CourseModule("Material", "", null, listOf(pdf, other)))),
                ))
            }
        )
        assertEquals(listOf(1), requested)
        val card = result.cards.single()
        assertEquals(pdf.name, card.title)
        assertEquals(AppDestination.CourseDetail(1, sectionIndex = 1), card.destination)
        assertEquals(pdf, card.attachment?.file)
    }

    @Test
    fun officialCorpusDocumentNeedsNoMoodleAccess() = runTest {
        val result = assertNotNull(
            resolveConsultantAcademicCards("PDF del reglamento de pregrado", emptyList(), null) {
                error("Moodle must not be queried for public corpus references")
            }
        )
        assertEquals("https://resoluciones.unjbg.edu.pe/storage/pdf/cu199352023.pdf", result.cards.single().documentUrl)
    }

    @Test
    fun asksForASpecificTitleInsteadOfListingArbitraryFiles() = runTest {
        val result = assertNotNull(resolveConsultantAcademicCards("Pásame un PDF", listOf(databases), null) {
            error("An underspecified question must not fetch Moodle contents")
        })
        assertTrue(result.cards.isEmpty())
        assertContains(result.text, "Dime el nombre")
    }
}
