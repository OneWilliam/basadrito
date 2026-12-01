package org.basadrito.app.feature.tools

import kotlin.time.Instant
import org.basadrito.app.designsystem.DeskIconKind
import org.basadrito.app.domain.academic.AcademicClass
import org.basadrito.app.domain.academic.AcademicFeed
import org.basadrito.app.domain.academic.AcademicTask
import org.basadrito.app.domain.academic.matchesAcademicCourse
import org.basadrito.app.domain.calendar.institutionDate
import org.basadrito.app.domain.courses.CourseSummary
import org.basadrito.app.feature.dashboard.civilClassInstant
import org.basadrito.app.feature.dashboard.courseDisplayName
import org.basadrito.app.feature.dashboard.deadlineText

/**
 * Derivaciones compartidas por las tres pantallas de Herramientas. Todo dato proviene de
 * [AcademicFeed] o de los cursos; cuando no existe se devuelve `null`/lista vacía y la UI muestra
 * el estado neutro.
 */
internal enum class PlaceKind(val label: String) {
    AULA("Aula"),
    LABORATORIO("Laboratorio"),
    BIBLIOTECA("Biblioteca"),
    SERVICIO("Servicio"),
    AUDITORIO("Auditorio"),
    AMBIENTE("Ambiente"),
}

internal data class CampusPlace(
    val name: String,
    val kind: PlaceKind,
    val course: String?,
    val nextClass: AcademicClass?,
    val classCount: Int,
)

internal fun placeKind(detail: String): PlaceKind {
    val text = detail.uppercase()
    return when {
        "LAB" in text -> PlaceKind.LABORATORIO
        "BIBLIO" in text -> PlaceKind.BIBLIOTECA
        "AUDIT" in text -> PlaceKind.AUDITORIO
        "CECOM" in text || "COMPUT" in text || "CÓMPUT" in text -> PlaceKind.SERVICIO
        "AULA" in text -> PlaceKind.AULA
        else -> PlaceKind.AMBIENTE
    }
}

/** Agrupa las aulas/laboratorios reales del horario y calcula su próxima clase. */
internal fun campusPlaces(
    courses: List<CourseSummary>,
    classes: List<AcademicClass>?,
    now: Instant,
): List<CampusPlace> {
    val rows = classes.orEmpty().filter { it.detail.isNotBlank() }
    if (rows.isEmpty()) return emptyList()
    return rows
        .groupBy { it.detail.trim() }
        .map { (name, group) ->
            val upcoming =
                group
                    .filter { row -> civilClassInstant(row.endIso)?.let { it > now } == true }
                    .minByOrNull { civilClassInstant(it.startIso)?.epochSeconds ?: Long.MAX_VALUE }
            val reference =
                upcoming
                    ?: group.minByOrNull {
                        civilClassInstant(it.startIso)?.epochSeconds ?: Long.MAX_VALUE
                    }
            CampusPlace(
                name = name,
                kind = placeKind(name),
                course =
                    reference?.let { row ->
                        courses
                            .singleOrNull { matchesAcademicCourse(it, row.course) }
                            ?.let { courseDisplayName(it.name) } ?: courseDisplayName(row.course)
                    },
                nextClass = upcoming,
                classCount = group.size,
            )
        }
        .sortedWith(
            compareBy<CampusPlace>(
                { it.nextClass == null },
                {
                    it.nextClass?.let { row -> civilClassInstant(row.startIso)?.epochSeconds }
                        ?: Long.MAX_VALUE
                },
                { it.name },
            )
        )
}

internal fun classesToday(classes: List<AcademicClass>?, now: Instant): Int {
    if (classes == null) return 0
    val today = institutionDate(now.epochSeconds)
    return classes.count { row ->
        civilClassInstant(row.startIso)?.let { institutionDate(it.epochSeconds) == today } == true
    }
}

internal fun classTimeLabel(row: AcademicClass): String = "${row.startTime} – ${row.endTime}"

/** "hoy", "mañana", "ayer" o el día de la semana en minúsculas. */
internal fun relativeDayLabel(row: AcademicClass, now: Instant): String {
    val start = civilClassInstant(row.startIso) ?: return row.day.lowercase()
    val date = institutionDate(start.epochSeconds)
    return when (dayGap(date, institutionDate(now.epochSeconds))) {
        0L -> "hoy"
        1L -> "mañana"
        -1L -> "ayer"
        else -> weekdayName(date)
    }
}

internal fun nextEnrolledClass(
    courses: List<CourseSummary>,
    classes: List<AcademicClass>?,
    now: Instant,
): Pair<CourseSummary, AcademicClass>? =
    courses
        .mapNotNull { course ->
            classes.orEmpty().let { rows ->
                org.basadrito.app.domain.academic
                    .nextAcademicClass(course, courses, rows, now)
                    ?.let { course to it }
            }
        }
        .minByOrNull { (_, row) -> civilClassInstant(row.startIso)?.epochSeconds ?: Long.MAX_VALUE }

internal fun pendingTasks(feed: AcademicFeed): List<AcademicTask>? =
    feed.snapshot.tasks
        ?.filter { it.pending == true }
        ?.sortedBy { it.dueAtEpochSeconds ?: Long.MAX_VALUE }

internal enum class RecentKind {
    CLASS,
    TASK,
}

internal data class RecentEntry(
    val key: String,
    val title: String,
    val detail: String,
    val date: String,
    val kind: RecentKind,
    val courseId: Int?,
) {
    val icon: DeskIconKind
        get() = if (kind == RecentKind.CLASS) DeskIconKind.CLOCK else DeskIconKind.FILE_TEXT
}

/** Actividad ya ocurrida: clases y tareas con fecha hasta hoy, lo más reciente primero. */
internal fun recentEntries(
    feed: AcademicFeed,
    courses: List<CourseSummary>,
    now: Instant,
    limit: Int = 4,
): List<RecentEntry> {
    val today = institutionDate(now.epochSeconds)
    val classEntries =
        feed.snapshot.classes.orEmpty().mapNotNull { row ->
            val start = civilClassInstant(row.startIso) ?: return@mapNotNull null
            val date = institutionDate(start.epochSeconds)
            if (date > today) return@mapNotNull null
            RecentEntry(
                key = "class:${row.course}:${row.startIso}",
                title = courseDisplayName(row.course).ifBlank { "Clase" },
                detail =
                    listOf(row.detail, classTimeLabel(row))
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                date = date,
                kind = RecentKind.CLASS,
                courseId = courses.singleOrNull { matchesAcademicCourse(it, row.course) }?.id,
            )
        }
    val taskEntries =
        feed.snapshot.tasks.orEmpty().mapNotNull { task ->
            val due = task.dueAtEpochSeconds ?: return@mapNotNull null
            val date = institutionDate(due)
            if (date > today) return@mapNotNull null
            RecentEntry(
                key = "task:${task.id}",
                title = task.name,
                detail =
                    courses
                        .firstOrNull { it.id == task.courseId }
                        ?.let { courseDisplayName(it.name) } ?: "Aula virtual",
                date = date,
                kind = RecentKind.TASK,
                courseId = task.courseId.takeIf { id -> courses.any { it.id == id } },
            )
        }
    return (classEntries + taskEntries)
        .distinctBy { "${it.title}|${it.detail}|${it.date}" }
        .sortedWith(compareByDescending<RecentEntry> { it.date }.thenBy { it.title })
        .take(limit)
}

internal fun relativeDateLabel(date: String, today: String): String =
    when (dayGap(date, today)) {
        0L -> "Hoy"
        1L -> "Ayer"
        else -> {
            val cleaned = date.takeLast(2).trimStart('0').ifBlank { "0" }
            "$cleaned ${monthShort(date.substring(5, 7).toInt())}"
        }
    }

private fun dayGap(date: String, today: String): Long {
    val a =
        runCatching { Instant.parse("${date}T00:00:00Z").epochSeconds }.getOrNull()
            ?: return Long.MIN_VALUE
    val b =
        runCatching { Instant.parse("${today}T00:00:00Z").epochSeconds }.getOrNull()
            ?: return Long.MIN_VALUE
    return (b - a) / 86_400
}

private val weekdayNames =
    listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")

private fun weekdayName(date: String): String {
    val epoch =
        runCatching { Instant.parse("${date}T00:00:00Z").epochSeconds }.getOrNull() ?: return ""
    val index = (((epoch / 86_400 + 3) % 7 + 7) % 7).toInt()
    return weekdayNames[index]
}

private fun monthShort(month: Int): String =
    listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
        .getOrElse(month - 1) { "—" }

/** Etiqueta breve de vencimiento reutilizada por el consultor local. */
internal fun taskDueLabel(task: AcademicTask, now: Instant): String =
    deadlineText(task.dueAtEpochSeconds, now.epochSeconds)
