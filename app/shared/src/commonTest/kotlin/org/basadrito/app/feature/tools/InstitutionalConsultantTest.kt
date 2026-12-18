package org.basadrito.app.feature.tools

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class InstitutionalConsultantTest {
    @Test
    fun opensOfficialEnrollmentPortalWithoutPromisingDates() {
        val answer = assertNotNull(institutionalAnswer("¿CUÁNDO SON LAS MATRÍCULAS en Tacna?"))
        assertEquals("https://matricula.unjbg.edu.pe/login", answer.url)
        assertContains(answer.text, "cronograma vigente")
        assertContains(answer.text, "no confirma fechas")
    }

    @Test
    fun enrollmentCertificateIsARequestNotEnrollment() {
        for (question in listOf("¿Cómo saco mi constancia de matrícula?", "Certificado de estudios")) {
            val answer = assertNotNull(institutionalAnswer(question))
            assertEquals("https://tramites.unjbg.edu.pe/login", answer.url)
            assertContains(answer.text, "Basadrito no emite")
        }
    }

    @Test
    fun distinguishesMissedClassFromMissedExamWithoutInventingADeadline() {
        for (question in listOf("¿Cómo justifico mi falta?", "Justificación de una evaluación", "¿Cómo se justifica una ausencia al laboratorio?")) {
            val answer = assertNotNull(institutionalAnswer(question))
            assertEquals("https://esde.unjbg.edu.pe/reglamento-de-estudiantes", answer.url)
            assertContains(answer.text, "confirme el canal, el plazo")
            assertContains(answer.text, "evaluación")
        }
    }

    @Test
    fun keepsPersonalAcademicQuestionsAndSubstringsOutOfInstitutionalRouting() {
        for (question in listOf("¿Cuántas faltas tengo?", "¿Cuál es mi promedio?", "¿Cuál es mi horario?", "¿Qué significa desmatriculación?", "Justifica la fórmula", "¿Cuál es el clima?")) {
            assertNull(institutionalAnswer(question), question)
        }
    }
}
