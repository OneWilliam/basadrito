package org.basadrito.app.feature.tools

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import org.basadrito.app.domain.academic.CourseContentSection
import org.basadrito.app.domain.academic.CourseFile
import org.basadrito.app.domain.academic.CourseGradeDetail
import org.basadrito.app.domain.academic.academicCourseDisplayName
import org.basadrito.app.domain.academic.uniqueCourseMatch
import org.basadrito.app.domain.courses.CourseSummary
import org.basadrito.app.navigation.AppDestination

internal data class ConsultantAcademicFile(val courseId: Int, val file: CourseFile)

internal data class ConsultantAcademicCard(
    val title: String,
    val source: String,
    val rows: List<String> = emptyList(),
    val destination: AppDestination? = null,
    val destinationLabel: String = "Abrir curso",
    val documentUrl: String? = null,
    val attachment: ConsultantAcademicFile? = null,
)

internal data class ConsultantAcademicResult(
    val text: String,
    val cards: List<ConsultantAcademicCard> = emptyList(),
)

private val consultantWords = Regex("[a-zñ0-9]+")

private fun words(raw: String): List<String> =
    consultantWords.findAll(normalizeConsultantQuestion(raw)).map { it.value }.toList()

private fun includesPhrase(value: List<String>, phrase: List<String>): Boolean =
    phrase.isNotEmpty() && value.windowed(phrase.size).any { it == phrase }

private fun courseMatches(course: CourseSummary, question: List<String>): Boolean =
    listOf(academicCourseDisplayName(course.name), course.name, course.shortName)
        .map(::words)
        .any { alias -> alias.joinToString("").length >= 3 && includesPhrase(question, alias) }

private fun visibleGrade(value: String?): String =
    value?.trim()?.takeUnless { it in setOf("", "-", "—") } ?: "sin nota"

internal fun isConsultantDocumentQuestion(question: String): Boolean =
    words(question).any { it in documentTerms }

private val documentTerms =
    setOf("pdf", "pdfs", "archivo", "archivos", "recurso", "recursos", "material", "materiales",
        "documento", "documentos", "diapositiva", "diapositivas", "lectura", "lecturas", "manual")

private val searchNoise =
    setOf("me", "mi", "mis", "en", "el", "la", "los", "las", "un", "una", "al", "y", "del",
        "de", "para", "por", "favor", "puedes", "podrias", "dame", "pasa", "pasame", "donde",
        "esta", "estan", "cual", "cuales", "quiero", "necesito", "busca", "encuentra", "abre",
        "enlace", "link", "adjunta", "adjuntame", "enviame", "comparte", "mandame", "explicame", "analiza", "muestra", "muestrame", "moodle", "curso", "cursos", "ver", "descarga")

/** Public references from the pinned corpus inventory. These are links, not a live index or
 * a conclusion about applicability. The 2026 base calendar can have campus amendments. */
private fun corpusDocument(question: List<String>): ConsultantAcademicResult? {
    val reference = when {
        "reglamento" in question && "pregrado" in question && "2018" !in question ->
            ConsultantAcademicCard(
                "Reglamento Académico de Estudios de Pregrado",
                "UNJBG · R.C.U. 19935-2023",
                listOf("Versión publicada para 2023-II. Confirma con tu escuela qué versión aplica a tu caso."),
                documentUrl = "https://resoluciones.unjbg.edu.pe/storage/pdf/cu199352023.pdf",
            )
        "calendario" in question && "2026" in question && "tarata" !in question ->
            ConsultantAcademicCard(
                "Calendario Académico 2026",
                "UNJBG · R.C.U. 24588-2026",
                listOf("Documento base. Revisa las modificaciones de tu escuela y sede."),
                documentUrl = "https://resoluciones.unjbg.edu.pe/storage/pdf/cu245882026.pdf",
            )
        else -> return null
    }
    return ConsultantAcademicResult("Encontré este documento oficial en el catálogo de Basadrito.", listOf(reference))
}

internal fun consultantGradeCards(
    question: String,
    courses: List<CourseSummary>,
    grades: Result<List<CourseGradeDetail>>?,
): ConsultantAcademicResult? {
    val query = words(question)
    if (isConsultantDocumentQuestion(question) ||
        query.none { it in setOf("nota", "notas", "calificacion", "calificaciones", "promedio", "promedios") } ||
        query.any { it in setOf("simular", "simulador", "necesito", "cuanto", "aprobar") }
    ) return null

    val loaded = grades?.getOrNull()
        ?: return ConsultantAcademicResult(
            if (grades == null) "Aún no se cargan tus notas de Intranet. Vuelve a preguntar cuando termine la sincronización."
            else "No se pudieron consultar tus calificaciones en Intranet.",
        )
    val namedCourses = courses.filter { courseMatches(it, query) }
    val requested = namedCourses.ifEmpty { courses }
    val cards = requested.mapNotNull { course ->
        val grade = uniqueCourseMatch(course, courses, loaded) { it.courseName } ?: return@mapNotNull null
        ConsultantAcademicCard(
            title = academicCourseDisplayName(course.name),
            source = listOf("Intranet UNJBG", grade.section).filter { it.isNotBlank() }.joinToString(" · "),
            rows = buildList {
                add("Promedio final: ${visibleGrade(grade.finalGrade)}")
                grade.units.forEach { unit ->
                    val name = unit.name.ifBlank { "Unidad" }
                    add("$name: ${visibleGrade(unit.total)} · EC ${visibleGrade(unit.ec)} · ED ${visibleGrade(unit.ed)} · EP ${visibleGrade(unit.ep)}")
                }
            },
            destination = AppDestination.CourseDetail(course.id),
            destinationLabel = "Ver curso",
        )
    }
    if (cards.isEmpty()) return ConsultantAcademicResult("No encontré calificaciones vinculadas al curso o período seleccionado.")
    val displayed = cards.take(6)
    val heading = if (namedCourses.isEmpty()) "Estas son las notas disponibles de tus cursos en Intranet."
    else "Estas son las notas disponibles de los cursos solicitados."
    val overflow = if (cards.size > displayed.size) {
        listOf(ConsultantAcademicCard("Más cursos", "Intranet UNJBG", destination = AppDestination.Averages,
            destinationLabel = "Ver todos los promedios"))
    } else emptyList()
    return ConsultantAcademicResult(heading, displayed + overflow)
}

internal suspend fun resolveConsultantAcademicCards(
    question: String,
    courses: List<CourseSummary>,
    grades: Result<List<CourseGradeDetail>>?,
    loadCourseContents: suspend (Int) -> Result<List<CourseContentSection>>,
): ConsultantAcademicResult? {
    consultantGradeCards(question, courses, grades)?.let { return it }
    if (!isConsultantDocumentQuestion(question)) return null
    val query = words(question)
    corpusDocument(query)?.let { return it }

    val matches = courses.filter { courseMatches(it, query) }
    val anchors = matches
        .flatMap { words(academicCourseDisplayName(it.name)) + words(it.shortName) }
        .toSet()
    val terms = query.filter {
        (it.length > 2 || it.any(Char::isDigit)) &&
            it !in searchNoise && it !in documentTerms && it !in anchors
    }
    if (courses.isEmpty()) return ConsultantAcademicResult("Aún no hay cursos de Moodle disponibles para buscar materiales.")
    if (terms.isEmpty() && matches.isEmpty()) {
        return ConsultantAcademicResult("Dime el nombre del curso o del archivo. Por ejemplo: «PDF de la semana 3 de Base de Datos II».")
    }

    val targetCourses = matches.ifEmpty { courses }.take(8)
    val onlyPdf = "pdf" in query || "pdfs" in query
    val results = mutableListOf<ConsultantAcademicCard>()
    var incomplete = matches.ifEmpty { courses }.size > targetCourses.size
    val finished = withTimeoutOrNull(12_000L) {
        for (course in targetCourses) {
            if (results.size >= 5) break
            val sections = try {
                loadCourseContents(course.id).getOrNull()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
            if (sections == null) {
                incomplete = true
                continue
            }
            for ((index, section) in sections.withIndex()) {
                if (results.size >= 5) break
                for (module in section.modules) {
                    if (results.size >= 5) break
                    val destination = AppDestination.CourseDetail(course.id, sectionIndex = index)
                    val courseName = academicCourseDisplayName(course.name)
                    val searchable = words("$courseName ${course.shortName} ${section.name} ${module.name}")
                    val origin = listOf("Moodle", courseName, section.name).filter { it.isNotBlank() }.joinToString(" · ")
                    if (!onlyPdf && module.files.isEmpty() && terms.all(searchable::contains)) {
                        results += ConsultantAcademicCard(module.name, origin, destination = destination, destinationLabel = "Ver en el curso")
                    }
                    for (file in module.files) {
                        if (results.size >= 5) break
                        val pdf = file.mimeType.equals("application/pdf", ignoreCase = true) || file.name.endsWith(".pdf", ignoreCase = true)
                        if (onlyPdf && !pdf) continue
                        val haystack = searchable + words(file.name)
                        if (!terms.all(haystack::contains)) continue
                        val result = ConsultantAcademicCard(
                            file.name, origin, listOf(if (pdf) "Archivo PDF" else "Archivo del curso"),
                            destination, "Ver en el curso", attachment = ConsultantAcademicFile(course.id, file),
                        )
                        if (result !in results) results += result
                    }
                }
            }
        }
        true
    }
    val partial = incomplete || finished != true
    val text = when {
        results.isNotEmpty() && partial -> "Encontré estos materiales. La búsqueda no pudo revisar todos los cursos."
        results.isNotEmpty() -> "Encontré estos materiales por nombre en Moodle."
        partial -> "No pude completar la búsqueda. Comprueba la conexión o indica el nombre del curso."
        else -> "No encontré materiales con ese nombre. Prueba con el nombre que aparece en Moodle."
    }
    return ConsultantAcademicResult(text, results)
}
