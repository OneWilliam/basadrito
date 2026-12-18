package org.basadrito.app.feature.tools

internal data class InstitutionalAnswer(val text: String, val sourceTitle: String, val url: String)

internal fun normalizeConsultantQuestion(text: String): String =
    text
        .lowercase()
        .trim()
        .replace('á', 'a')
        .replace('é', 'e')
        .replace('í', 'i')
        .replace('ó', 'o')
        .replace('ú', 'u')
        .replace('ü', 'u')

internal fun institutionalAnswer(question: String): InstitutionalAnswer? {
    val words =
        Regex("[a-zñ]+").findAll(normalizeConsultantQuestion(question)).map { it.value }.toSet()
    fun startsWith(vararg prefixes: String) = words.any { word -> prefixes.any { word.startsWith(it) } }

    return when {
        startsWith("constancia", "certificado") ->
            InstitutionalAnswer(
                "En el portal de Trámites Documentarios de la UNJBG puedes iniciar sesión o " +
                    "registrarte. Comprueba el nombre del documento que te piden: una constancia de " +
                    "matrícula no es lo mismo que un certificado de estudios. Confirma con tu escuela " +
                    "la vía y los requisitos del documento antes de presentar la solicitud. " +
                    "Basadrito no emite estos documentos.",
                "Trámites Documentarios UNJBG",
                "https://tramites.unjbg.edu.pe/login",
            )

        startsWith("justific", "justifiqu") &&
            startsWith("falta", "inasisten", "ausen", "clase", "laboratorio", "examen", "evaluaci") ->
            InstitutionalAnswer(
                "Si faltaste a una clase, laboratorio o evaluación, indica a tu escuela cuál fue " +
                    "el caso y la fecha. Pide que te confirme el canal, el plazo y los documentos " +
                    "para justificarlo. No asumas que el procedimiento de una evaluación es el " +
                    "mismo que el de una clase.",
                "Reglamento académico de pregrado · UNJBG",
                "https://esde.unjbg.edu.pe/reglamento-de-estudiantes",
            )

        startsWith("matricul") ->
            InstitutionalAnswer(
                "La matrícula se realiza en el portal de la UNJBG. Antes de entrar, confirma el " +
                    "cronograma vigente de tu escuela y sede, y revisa si aplica matrícula regular, " +
                    "extemporánea o rectificación. Basadrito no confirma fechas de matrícula ni " +
                    "registra tu inscripción.",
                "Portal de Matrícula UNJBG",
                "https://matricula.unjbg.edu.pe/login",
            )

        else -> null
    }
}

internal fun consultantQuestionStaysLocal(question: String): Boolean =
    institutionalAnswer(question) != null ||
        Regex("""\b(notas?|calific[a-z]*|promedios?|creditos?|horarios?|aulas?|clases?|faltas?|asistencias?|inasistencias?|tareas?|pendientes?|pdfs?|archivos?|recursos?|silabos?|moodle|intranet|unjbg)\b""")
            .containsMatchIn(normalizeConsultantQuestion(question))


internal fun needsAcademicReasoning(question: String): Boolean {
    val text = normalizeConsultantQuestion(question)
    return listOf("plan de estudio", "organiza", "prioriz", "recomiend", "deberia estudiar",
        "ayudame a estudiar", "analiza", "explicame", "compara mis").any { it in text }
}
