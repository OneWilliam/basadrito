package org.basadrito.app.feature.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import org.basadrito.app.designsystem.*
import org.basadrito.app.domain.academic.*
import org.basadrito.app.domain.calendar.institutionDate
import org.basadrito.app.domain.courses.CourseSummary

internal val ApprovedGreen = Color(0xFF1E9C69)
internal val CautionAmber = Color(0xFFE39232)
private const val PASSING_AVERAGE = 10.5
private const val MAX_GRADE = 20.0

/**
 * Detalle de curso de escritorio (diseños 04.2 Notas, Asistencia y Aula virtual). Todo valor
 * proviene de Intranet/Moodle; los datos ausentes se muestran como estados vacíos explícitos en
 * lugar de inventar desgloses que el dominio no expone.
 */
@Composable
internal fun CourseDetailDesktop(
    course: CourseSummary,
    courses: List<CourseSummary>,
    academic: AcademicSnapshot,
    onBack: () -> Unit,
    tasksPartial: Boolean = false,
    grades: Result<List<CourseGradeDetail>>? = null,
    contents: Result<List<CourseContentSection>>? = null,
    canDownload: Boolean = false,
    savedFiles: List<DownloadedCourseFile> = emptyList(),
    onOpenSaved: (DownloadedCourseFile) -> Unit = {},
    onContentOpenFailure: (Throwable) -> Unit = {},
    onSyllabus: (CourseGradeDetail) -> Unit = {},
    onFile: (CourseFile) -> Unit = {},
    onSimulate: (Int) -> Unit = {},
    onOpenTask: (AcademicTask) -> Unit = {},
    // La pestaña y el scroll viven fuera para sobrevivir a la pantalla de tarea.
    tab: Int = 0,
    onTabChange: (Int) -> Unit = {},
    scroll: ScrollState = rememberScrollState(),
    downloadingFile: String? = null,
    attendancePeriods: List<AttendancePeriod> = emptyList(),
    selectedPeriodId: String = "",
    onSelectPeriod: (String) -> Unit = {},
) {
    val palette = LocalGlassPalette.current
    var simulateAbsence by rememberSaveable(course.id) { mutableStateOf(false) }
    val nowInstant = remember(course.id) { Clock.System.now() }
    val now = nowInstant.epochSeconds

    val activePeriod =
        remember(attendancePeriods, selectedPeriodId) {
            attendancePeriods.firstOrNull { it.id == selectedPeriodId }
                ?: attendancePeriods.latestWithData()
        }
    val attendance =
        remember(course, courses, activePeriod, academic.attendance) {
            uniqueCourseMatch(course, courses, activePeriod?.entries ?: academic.attendance) {
                it.course
            }
        }
    val classes =
        remember(course, courses, academic.classes) {
            matchingCourseClasses(course, courses, academic.classes).orEmpty()
        }
    val next =
        remember(course, courses, academic.classes, nowInstant) {
            nextClass(course, courses, academic.classes, nowInstant)
        }
    val grade =
        remember(course, courses, grades) {
            uniqueCourseMatch(course, courses, grades?.getOrNull()) { it.courseName }
        }
    val units =
        remember(grade) {
            grade?.units.orEmpty().map { unit ->
                UnitView(
                    name = unit.name,
                    total = gradeValue(unit.total),
                    ec = gradeValue(unit.ec),
                    ed = gradeValue(unit.ed),
                    ep = gradeValue(unit.ep),
                    ecPercent = unit.ecPercent,
                    edPercent = unit.edPercent,
                    epPercent = unit.epPercent,
                )
            }
        }
    val average =
        remember(units, grade) {
            gradeValue(grade?.finalGrade)
                ?: units.mapNotNull { it.total }.takeIf { it.isNotEmpty() }?.average()
        }
    val gap = remember(units) { epTarget(units) }

    val tasks =
        remember(course.id, academic.tasks) { academic.tasks?.filter { it.courseId == course.id } }
    val pendingKnown = tasks != null && !tasksPartial && tasks.none { it.pending == null }
    val pending =
        remember(tasks, pendingKnown) {
            if (!pendingKnown) emptyList()
            else
                tasks
                    .orEmpty()
                    .filter { it.pending == true }
                    .sortedBy { it.dueAtEpochSeconds ?: Long.MAX_VALUE }
        }
    val pendingCount = if (pendingKnown) pending.size else null
    val week = remember(courses, now) { academicWeek(courses, now) }

    val teacher = academic.teachers?.get(course.id)?.takeIf { it.isNotBlank() }
    val classroom = (next?.detail ?: classes.firstOrNull()?.detail)?.takeIf { it.isNotBlank() }
    // Intranet reutiliza `detail` para aula, sección o docente: solo se etiqueta como aula si lo
    // parece.
    val room = classroom?.takeIf {
        it.startsWith("aula", ignoreCase = true) || it.startsWith("lab", ignoreCase = true)
    }
    val schedule = next?.takeIf { it.startTime.isNotBlank() || it.endTime.isNotBlank() }
    val syllabusReady =
        grade != null && grade.studentSectionId.isNotBlank() && grade.syllabusTeacherId.isNotBlank()

    val chips = buildList {
        grade
            ?.section
            ?.takeIf { it.isNotBlank() }
            ?.let { section ->
                add(
                    if (section.startsWith("Sección", ignoreCase = true)) section
                    else "Sección $section"
                )
            }
        grade
            ?.credits
            ?.takeIf { it.isNotBlank() }
            ?.let { credits ->
                add(
                    if (credits.contains("crédit", ignoreCase = true)) credits
                    else "$credits créditos"
                )
            }
        room?.let { add(it) }
    }
    val subtitle =
        listOfNotNull(
                teacher,
                classroom?.takeUnless { it == teacher || it == room },
                schedule?.let { "${it.day} ${it.startTime} – ${it.endTime}".trim() },
            )
            .joinToString(" · ")

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().then(if (tab == 2) Modifier else Modifier.verticalScroll(scroll)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 1280.dp).fillMaxWidth().padding(bottom = 24.dp)) {
                CourseHeaderBlock(course, subtitle, chips, onBack)
                Spacer(Modifier.height(18.dp))
                CourseOverview(
                    tab,
                    onTabChange,
                    pendingCount,
                    attendance?.percentage,
                    courseGradeOverviewLabel(grade, loading = grades == null),
                    syllabusReady && canDownload,
                ) {
                    grade?.let(onSyllabus)
                }

                Spacer(Modifier.height(18.dp))
                when (tab) {
                    0 ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(
                                Modifier.weight(840f),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                GradesPanel(
                                    grades,
                                    grade,
                                    units,
                                    gap,
                                    onSimulate = { onSimulate(course.id) },
                                )
                            }
                            Column(
                                Modifier.weight(419f),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                AverageCard(average, units)
                                UnitEvolutionCard(units)
                                NextAssessmentCard(
                                    pending.firstOrNull(),
                                    pendingKnown,
                                    tasksPartial,
                                    now,
                                )
                            }
                        }
                    1 ->
                        Column(
                            Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            if (attendancePeriods.size > 1) {
                                AttendancePeriodSelector(
                                    attendancePeriods,
                                    activePeriod?.id.orEmpty(),
                                    onSelectPeriod,
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(
                                    Modifier.weight(840f),
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    ) {
                                        OfficialAttendanceCard(attendance, Modifier.weight(1f))
                                        RemainingAbsencesCard(attendance, Modifier.weight(1f))
                                    }
                                    AbsenceSimulationCard(
                                        attendance,
                                        next,
                                        simulateAbsence,
                                        onToggle = { simulateAbsence = it },
                                    )
                                    NextClassCard(course, next)
                                }
                                Column(
                                    Modifier.weight(419f),
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    AttendanceMetricsCard(attendance, week)
                                    AttendanceWarningCard(attendance)
                                }
                            }
                        }
                    else ->
                        VirtualClassroom(
                            course = course,
                            contents = contents,
                            tasks = tasks,
                            tasksPartial = tasksPartial,
                            canDownload = canDownload,
                            onOpenTask = onOpenTask,
                            onContentOpenFailure = onContentOpenFailure,
                            onFile = onFile,
                            now = now,
                            savedFiles = savedFiles,
                            onOpenSaved = onOpenSaved,
                            downloadingFile = downloadingFile,
                            fixedIndex = true,
                        )
                }


            }
        }
    }
}

/* ---------------------------------------------------------------- cabecera */

@Composable
private fun CourseHeaderBlock(
    course: CourseSummary,
    subtitle: String,
    chips: List<String>,
    onBack: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    Column(Modifier.fillMaxWidth()) {
        if (!LocalShellBackAvailable.current) {
            DesktopOutlinePill(
                "Mis cursos",
                onClick = onBack,
                leading = {
                    DeskIcon(DeskIconKind.ARROW_LEFT, Modifier.size(14.dp), color = palette.strong)
                },
            )
            Spacer(Modifier.height(10.dp))
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CourseGlyph(course, 44.dp)
            Text(
                courseDisplayName(course.name),
                modifier = Modifier.weight(1f),
                color = palette.strong,
                fontSize = 26.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            CoursePeople(course.id)
        }
        if (subtitle.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                subtitle,
                color = palette.muted,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (chips.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                chips.forEach { DesktopPill(it, height = 28.dp) }
            }
        }
    }
}

@Composable
private fun HeaderDivider() {
    val palette = LocalGlassPalette.current
    Box(
        Modifier.padding(horizontal = 4.dp).width(1.dp).height(44.dp).background(palette.cardBorder)
    )
}

/* ------------------------------------------------------------------ notas */

private data class UnitView(
    val name: String,
    val total: Double?,
    val ec: Double?,
    val ed: Double?,
    val ep: Double?,
    val ecPercent: Int,
    val edPercent: Int,
    val epPercent: Int,
) {
    val closed: Boolean
        get() = ec != null && ed != null && ep != null

    val partial: Boolean
        get() = !closed && (ec != null || ed != null || ep != null)

    val hasEvidence: Boolean
        get() = ec != null || ed != null || ep != null
}

private data class EpTarget(val unit: String, val value: Double)

/** Nota mínima del EP que falta para alcanzar 10.5, solo con dos unidades y datos completos. */
private fun epTarget(units: List<UnitView>): EpTarget? {
    if (units.size != 2) return null
    val last = units.last()
    if (!units.first().closed) return null
    if (last.ep != null || last.epPercent <= 0) return null
    val ec = last.ec ?: return null
    val ed = last.ed ?: return null
    val first = units.first().total ?: return null
    val accumulated = first + ec * last.ecPercent / 100.0 + ed * last.edPercent / 100.0
    val required = (PASSING_AVERAGE * units.size - accumulated) / (last.epPercent / 100.0)
    return if (required.isFinite()) EpTarget(last.name.ifBlank { "última unidad" }, required)
    else null
}

@Composable
private fun GradesPanel(
    grades: Result<List<CourseGradeDetail>>?,
    grade: CourseGradeDetail?,
    units: List<UnitView>,
    gap: EpTarget?,
    onSimulate: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    DesktopPanel(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DesktopSectionTitle("Calificaciones")
            Spacer(Modifier.weight(1f))
            grade
                ?.formula
                ?.takeIf { it.isNotBlank() }
                ?.let {
                    DesktopBadge("Fórmula: $it", color = palette.muted)
                }
        }
        Spacer(Modifier.height(14.dp))
        when {
            grades == null -> LoadingRows(2)
            grades.isFailure ->
                DesktopEmpty("No se pudieron consultar las calificaciones de este curso.")
            grade == null -> DesktopEmpty("Intranet no publica calificaciones para este curso.")
            units.isEmpty() -> DesktopEmpty("No hay parciales publicados para este curso.")
            else -> {
                units.forEachIndexed { index, unit ->
                    if (index > 0) DesktopDivider(Modifier.padding(vertical = 16.dp))
                    UnitHeader(unit)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        EvidenceCard("EC", unit.ecPercent, unit.ec, Modifier.weight(1f))
                        EvidenceCard("ED", unit.edPercent, unit.ed, Modifier.weight(1f))
                        EvidenceCard("EP", unit.epPercent, unit.ep, Modifier.weight(1f))
                    }
                }
            }
        }
        if (grade != null) {
            publishedCourseGrades(grade).forEach { (label, value) ->
                DesktopDivider(Modifier.padding(vertical = 12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, color = palette.muted, fontSize = 13.sp)
                    Text(value, color = palette.strong, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(16.dp))
            GapBand(gap, onSimulate)
        }
    }
}

@Composable
private fun UnitHeader(unit: UnitView) {
    val palette = LocalGlassPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            unit.name,
            color = palette.strong,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(8.dp))
        when {
            unit.closed -> DesktopBadge("Cerrada", color = ApprovedGreen)
            unit.partial -> DesktopBadge("En curso · parcial", color = CautionAmber)
            unit.hasEvidence -> DesktopBadge("En curso", color = palette.info)
            else -> DesktopBadge("Sin evidencias", color = palette.faint)
        }
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                unit.total?.let { decimalText(it, 1) } ?: "—",
                color = palette.strong,
                fontSize = 22.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                if (unit.partial && unit.total != null) " parcial / 20" else " / 20",
                color = palette.faint,
                fontSize = 11.sp,
                modifier = Modifier.padding(bottom = 3.dp),
            )
        }
    }
}

@Composable
private fun EvidenceCard(label: String, percent: Int, value: Double?, modifier: Modifier) {
    val palette = LocalGlassPalette.current
    DesktopCard(modifier, radius = 14.dp, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = palette.strong, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            if (percent > 0) {
                Spacer(Modifier.width(4.dp))
                Text("$percent %", color = palette.faint, fontSize = 10.sp)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            value?.let { decimalText(it, 1) } ?: "—",
            color = if (value == null) palette.faint else palette.strong,
            fontSize = 24.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun GapBand(gap: EpTarget?, onSimulate: () -> Unit) {
    val palette = LocalGlassPalette.current
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ApprovedGreen.copy(alpha = 0.12f))
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            when {
                gap == null ->
                    Text(
                        "Para aprobar necesitas un promedio de 10.5 o más. Aún faltan datos de las dos unidades " +
                            "para estimar cuánto necesitas en el EP.",
                        color = palette.muted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                gap.value <= 0.0 ->
                    Text(
                        "Con las notas registradas ya alcanzas el promedio 10.5.",
                        color = palette.muted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                gap.value > MAX_GRADE ->
                    Text(
                        "Con el EP no se alcanza el promedio 10.5: haría falta más de 20 en la ${gap.unit}.",
                        color = palette.muted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                else -> {
                    Text(
                        "Para aprobar (promedio 10.5 o más) necesitas en el EP de la ${gap.unit}",
                        color = palette.muted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                    Text(
                        "al menos ${decimalText(gap.value, 1)}",
                        color = palette.strong,
                        fontSize = 20.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        DesktopSolidPill(
            "Simular",
            onClick = onSimulate,
            leading = {
                DeskIcon(DeskIconKind.CALCULATOR, Modifier.size(15.dp), color = palette.base)
            },
        )
    }
}

@Composable
private fun AverageCard(average: Double?, units: List<UnitView>) {
    val palette = LocalGlassPalette.current
    val state =
        when {
            units.isNotEmpty() && average == null -> "Sin promedio publicado"
            units.isNotEmpty() && units.all { it.closed } -> "Cerrado"
            units.isNotEmpty() -> "En curso · ${units.last().name}"
            average != null -> "Calificación final"
            else -> "Sin notas"
        }
    DesktopAccentCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Promedio del curso",
                color = Color.White.copy(alpha = 0.82f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.weight(1f))
            DesktopBadge(state, color = Color.White, background = Color.White.copy(alpha = 0.18f))
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                average?.let { decimalText(it, 1) } ?: "—",
                color = Color.White,
                fontSize = 44.sp,
                lineHeight = 50.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "/ 20",
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 6.dp, bottom = 8.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().height(14.dp)) {
            DesktopProgress(
                fraction = ((average ?: 0.0) / MAX_GRADE).toFloat().coerceIn(0f, 1f),
                color = Color.White,
                modifier = Modifier.align(Alignment.CenterStart),
                height = 8.dp,
                track = Color.White.copy(alpha = 0.28f),
            )
            Box(
                Modifier.align(Alignment.CenterStart)
                    .offset(x = maxWidth * 0.525f - 1.dp)
                    .width(2.dp)
                    .height(14.dp)
                    .background(Color.White.copy(alpha = 0.85f))
            )
        }
        Spacer(Modifier.height(5.dp))
        Text("Aprueba desde 10.5", color = Color.White.copy(alpha = 0.78f), fontSize = 10.sp)
        if (average == null) {
            Spacer(Modifier.height(6.dp))
            Text(
                "Intranet no publica el promedio de este curso.",
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 10.sp,
                lineHeight = 14.sp,
            )
        }
    }
}

@Composable
private fun UnitEvolutionCard(units: List<UnitView>) {
    val palette = LocalGlassPalette.current
    val values = units.mapNotNull { it.total }
    val delta = if (values.size >= 2) values[1] - values[0] else null
    DesktopCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DesktopSectionTitle("Evolución por unidad")
            Spacer(Modifier.weight(1f))
            delta?.let {
                val label = if (it > 0) "+${decimalText(it, 1)}" else decimalText(it, 1)
                Text(
                    "$label vs. ${units.first().name}",
                    color = if (it >= 0) ApprovedGreen else palette.warning,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        if (units.isEmpty()) {
            DesktopEmpty("Sin notas por unidad para mostrar.")
        } else {
            units.forEachIndexed { index, unit ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        unit.name,
                        color = palette.muted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        modifier = Modifier.width(66.dp),
                    )
                    DesktopProgress(
                        fraction = ((unit.total ?: 0.0) / MAX_GRADE).toFloat().coerceIn(0f, 1f),
                        color =
                            when (index.mod(3)) {
                                0 -> palette.accent
                                1 -> CautionAmber
                                else -> palette.info
                            },
                        modifier = Modifier.weight(1f),
                        height = 8.dp,
                    )
                    Text(
                        unit.total?.let { decimalText(it, 1) } ?: "—",
                        color = palette.strong,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(34.dp),
                    )
                }
                if (index < units.lastIndex) Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun NextAssessmentCard(
    task: AcademicTask?,
    pendingKnown: Boolean,
    tasksPartial: Boolean,
    now: Long,
) {
    val palette = LocalGlassPalette.current
    DesktopCard(Modifier.fillMaxWidth()) {
        if (task == null) {
            DesktopLabel("Próxima evaluación")
            Spacer(Modifier.height(6.dp))
            DesktopEmpty(
                when {
                    !pendingKnown && tasksPartial ->
                        "No se pudieron confirmar las tareas del curso."
                    !pendingKnown -> "El estado de las entregas no está disponible."
                    else -> "No hay evaluaciones pendientes con fecha."
                }
            )
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconTile(DeskIconKind.CALENDAR, CautionAmber, 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    DesktopLabel("Próxima evaluación")
                    Text(
                        task.name,
                        color = palette.strong,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        task.dueAtEpochSeconds?.let { dueDateLine(it) } ?: "Sin fecha de entrega",
                        color = palette.faint,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                task.dueAtEpochSeconds?.let { due ->
                    DesktopBadge(
                        deadlineChip(due, now),
                        color = if (due < now) palette.warning else CautionAmber,
                    )
                }
            }
        }
    }
}

/* -------------------------------------------------------------- asistencia */

@Composable
private fun AttendancePeriodSelector(
    periods: List<AttendancePeriod>,
    selectedId: String,
    onSelect: (String) -> Unit,
) {
    val palette = LocalGlassPalette.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Período académico",
            color = palette.faint,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            periods.forEach { period ->
                Box(
                    Modifier.semantics(mergeDescendants = true) {
                        role = Role.Tab
                        selected = period.id == selectedId
                    }
                ) {
                    DesktopPill(
                        period.label.ifBlank { "Período" },
                        selected = period.id == selectedId,
                        height = 34.dp,
                        onClick = { onSelect(period.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun OfficialAttendanceCard(attendance: CourseAttendance?, modifier: Modifier) {
    val palette = LocalGlassPalette.current
    val percentage = attendance?.percentage
    DesktopCard(modifier, padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Asistencia oficial",
                color = palette.strong,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            percentage?.let { DesktopBadge(attendanceState(it), color = attendanceColor(it)) }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                percentage?.let { academicNumber(it) } ?: "—",
                color = palette.strong,
                fontSize = 40.sp,
                lineHeight = 44.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                " %",
                color = palette.muted,
                fontSize = 14.sp,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        DesktopProgress(
            fraction = ((percentage ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f),
            color = percentage?.let { attendanceColor(it) } ?: palette.track,
            height = 6.dp,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            attendance?.let {
                "${it.attended} de ${it.dictated} clases con registro · ${absencesLabel(absences(it))}"
            } ?: "Sin registro de asistencia en Intranet.",
            color = palette.muted,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Intranet solo publica el total del curso, sin desglose por teoría y laboratorio.",
            color = palette.faint,
            fontSize = 10.sp,
            lineHeight = 14.sp,
        )
    }
}

@Composable
private fun RemainingAbsencesCard(attendance: CourseAttendance?, modifier: Modifier) {
    val palette = LocalGlassPalette.current
    DesktopCard(modifier, padding = 20.dp) {
        Text(
            "Restantes",
            color = palette.strong,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                attendance?.let { absences(it).toString() } ?: "—",
                color = palette.strong,
                fontSize = 40.sp,
                lineHeight = 44.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                attendance?.let {
                    if (absences(it) == 1) " falta registrada" else " faltas registradas"
                } ?: " faltas registradas",
                color = palette.muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            attendance?.let { "${it.attended} de ${it.dictated} clases asistidas" }
                ?: "Intranet no publica cuántas clases se dictaron.",
            color = palette.muted,
            fontSize = 11.sp,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Intranet no publica el mínimo exigido, así que no se puede calcular cuántas faltas te quedan.",
            color = palette.faint,
            fontSize = 10.sp,
            lineHeight = 14.sp,
        )
    }
}

@Composable
private fun AbsenceSimulationCard(
    attendance: CourseAttendance?,
    next: AcademicClass?,
    simulate: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val palette = LocalGlassPalette.current
    val available = attendance?.percentage != null
    DesktopCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    "¿Y si falto a la próxima clase?",
                    color = palette.strong,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    next?.let { "${it.day} · ${it.startTime} – ${it.endTime}" }
                        ?: "Sin próxima clase registrada",
                    color = palette.faint,
                    fontSize = 11.sp,
                )
            }
            Switch(
                checked = simulate,
                onCheckedChange = onToggle,
                enabled = available,
                modifier =
                    Modifier.semantics { contentDescription = "Simular falta a la próxima clase" },
            )
        }
        if (!available) {
            Spacer(Modifier.height(8.dp))
            DesktopEmpty("No hay registro de asistencia para hacer la simulación.")
        } else if (simulate) {
            val simulated = attendance.attended * 100.0 / (attendance.dictated + 1)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Asistencia simulada: ${academicNumber(simulated)} %",
                    color = palette.strong,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.width(10.dp))
                DesktopBadge(attendanceState(simulated), color = attendanceColor(simulated))
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "${attendance.attended} de ${attendance.dictated + 1} clases si faltas a la próxima.",
                color = palette.faint,
                fontSize = 11.sp,
            )
        } else {
            Spacer(Modifier.height(8.dp))
            Text(
                "Actívalo para descontar la próxima clase del total oficial.",
                color = palette.faint,
                fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun NextClassCard(course: CourseSummary, next: AcademicClass?) {
    val palette = LocalGlassPalette.current
    DesktopCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconTile(DeskIconKind.CALENDAR, CautionAmber, 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                DesktopLabel("Próxima clase")
                Text(
                    next?.let { "${it.day} · ${it.startTime} – ${it.endTime}" }
                        ?: "Sin clase programada",
                    color = palette.strong,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    next?.let { row ->
                        listOfNotNull(
                                row.detail.takeIf { it.isNotBlank() },
                                courseDisplayName(course.name),
                            )
                            .joinToString(" · ")
                    } ?: "Horario no disponible",
                    color = palette.muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(50))
                .background(palette.track)
                .semantics {
                    contentDescription = "Marcar mi asistencia, no disponible desde la app"
                },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DeskIcon(DeskIconKind.CHECK_CIRCLE, Modifier.size(16.dp), color = palette.faint)
            Spacer(Modifier.width(8.dp))
            Text(
                "Marcar mi asistencia",
                color = palette.faint,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Intranet no permite registrar asistencia desde la app.",
            color = palette.faint,
            fontSize = 10.sp,
        )
    }
}

@Composable
private fun AttendanceMetricsCard(attendance: CourseAttendance?, week: Pair<Int, Int>?) {
    val palette = LocalGlassPalette.current
    DesktopCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MiniMetric(
                "Asistencia global",
                attendance?.percentage?.let { "${academicNumber(it)} %" } ?: "—",
                Modifier.weight(1f),
                attendance?.percentage?.let { attendanceColor(it) },
            )
            HeaderDivider()
            MiniMetric(
                "Faltas registradas",
                attendance?.let { absences(it).toString() } ?: "—",
                Modifier.weight(1f),
            )
            HeaderDivider()
            MiniMetric(
                "Semanas sin registro",
                week?.second?.takeIf { attendance?.percentage != null }?.toString() ?: "—",
                Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Las semanas sin registro se cuentan sobre el total del período; Intranet no publica el detalle.",
            color = palette.faint,
            fontSize = 10.sp,
            lineHeight = 14.sp,
        )
    }
}

@Composable
private fun MiniMetric(
    label: String,
    value: String,
    modifier: Modifier,
    valueColor: Color? = null,
) {
    DesktopStat(value, label, modifier = modifier, valueColor = valueColor, labelMaxLines = 2)
}

@Composable
private fun AttendanceWarningCard(attendance: CourseAttendance?) {
    val palette = LocalGlassPalette.current
    val percentage = attendance?.percentage
    if (percentage == null) {
        DesktopCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(DeskIconKind.ALERT, palette.faint, 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Asistencia sin datos",
                        color = palette.strong,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "Intranet no publica la asistencia de este curso.",
                        color = palette.muted,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                    )
                }
            }
        }
        return
    }
    if (percentage >= 80.0) return
    val risk = percentage < 70.0
    DesktopCard(Modifier.fillMaxWidth(), color = palette.warningSoft) {
        Row(verticalAlignment = Alignment.Top) {
            IconTile(DeskIconKind.ALERT, palette.warning, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (risk) "Asistencia en riesgo" else "Cerca del límite",
                    color = palette.strong,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    if (risk)
                        "Estás por debajo del 70 %. Revisa el reglamento del curso antes de faltar."
                    else
                        "Estás por debajo del 80 %. Intranet solo publica el total, sin desglose por teoría o laboratorio.",
                    color = palette.muted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )
            }
        }
    }
}

/* ------------------------------------------------------------ aula virtual */

@Composable
internal fun VirtualClassroom(
    course: CourseSummary,
    contents: Result<List<CourseContentSection>>?,
    tasks: List<AcademicTask>?,
    tasksPartial: Boolean,
    canDownload: Boolean,
    onOpenTask: (AcademicTask) -> Unit,
    onContentOpenFailure: (Throwable) -> Unit,
    onFile: (CourseFile) -> Unit,
    now: Long,
    savedFiles: List<DownloadedCourseFile> = emptyList(),
    onOpenSaved: (DownloadedCourseFile) -> Unit = {},
    downloadingFile: String? = null,
    fixedIndex: Boolean = false,
) {
    val palette = LocalGlassPalette.current
    val uriHandler = LocalUriHandler.current
    val initialSection = org.basadrito.app.navigation.LocalSearchSection.current
    var selected by
        rememberSaveable(course.id, initialSection) { mutableIntStateOf(initialSection) }
    var panel by rememberSaveable(course.id) { mutableStateOf("Contenido") }
    val onlyTasks = panel == "Tareas"
    val openUrl: (String) -> Unit = { url ->
        runCatching { uriHandler.openUri(url) }.onFailure(onContentOpenFailure)
    }
    val sections = contents?.getOrNull().orEmpty()
    val rows = tasks.orEmpty()
    val linked =
        remember(sections, rows) {
            sections.map { section -> section.modules.mapNotNull { taskForModule(it, rows) } }
        }
    val extra = remember(rows) {
        rows.sortedWith(compareBy<AcademicTask> { it.pending == false }.thenBy {
            it.dueAtEpochSeconds ?: Long.MAX_VALUE
        })
    }
    val downloads = remember(sections, savedFiles) {
        val files = sections.flatMap { section -> section.modules.flatMap { it.files } }
        val names = files.groupingBy { it.name }.eachCount()
        files.associateWith { it.findSaved(savedFiles, names[it.name] == 1) }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Contenido", "Tareas", "Guardados").forEach { option ->
                val count = when (option) {
                    "Tareas" -> tasks?.size
                    "Guardados" -> savedFiles.size
                    else -> null
                }
                DesktopPill(option + (count?.let { " ($it)" } ?: ""), selected = panel == option,
                    height = 48.dp, onClick = { panel = option })
            }
        }
        if (panel == "Guardados") {
            Column(if (fixedIndex) Modifier.verticalScroll(rememberScrollState()) else Modifier) {
                if (savedFiles.isEmpty()) DesktopEmpty("Aún no hay archivos guardados.")
                savedFiles.forEach { file ->
                    TextButton({ onOpenSaved(file) }) { Text("Abrir " + file.name) }
                }
            }
            return@Column
        }
        if (tasksPartial || tasks == null)
            Text(
                if (tasks == null) "Tareas sin sincronizar" else "Sincronización parcial de tareas",
                color = palette.muted,
            )
        if (onlyTasks && tasks != null && extra.isEmpty())
            DesktopEmpty("No hay tareas sincronizadas para este curso.")
        if (onlyTasks) {
            Column(if (fixedIndex) Modifier.verticalScroll(rememberScrollState()) else Modifier) {
                extra.forEach { task ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable(role = Role.Button) { onOpenTask(task) }
                            .heightIn(min = 56.dp)
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        IconTile(DeskIconKind.ASSIGNMENT, palette.accent, 36.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                task.name,
                                color = palette.strong,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                            )
                            val status =
                                when {
                                    task.graded == true -> "Calificada"
                                    task.pending == false -> "Entregada"
                                    task.pending == true -> "Pendiente"
                                    else -> "Sin confirmar"
                                }
                            Text(
                                listOfNotNull(status, task.dueAtEpochSeconds?.let(::dueLine))
                                    .joinToString(" · "),
                                color =
                                    if (
                                        task.pending == true &&
                                            (task.dueAtEpochSeconds ?: Long.MAX_VALUE) < now
                                    )
                                        palette.warning
                                    else palette.muted,
                                fontSize = 13.sp,
                            )
                        }
                        DeskIcon(DeskIconKind.CHEVRON_RIGHT, Modifier.size(18.dp), palette.muted)
                    }
                    DesktopDivider()
                }
            }
        }
        if (!onlyTasks)
            when {
                contents == null -> LoadingRows(3)
                contents.isFailure -> DesktopEmpty("No se pudo consultar el aula virtual.")
                sections.isEmpty() -> DesktopEmpty("Sin secciones publicadas.")
                else ->
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val active = selected.takeIf { it in sections.indices } ?: 0
                        val section = sections[active]
                        @Composable
                        fun resource(module: CourseModule) {
                            ClassroomModule(module, rows, canDownload, onFile, openUrl, onOpenTask,
                                downloads, downloadingFile, onOpenSaved)
                        }
                        if (fixedIndex) {
                            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                LazyColumn(Modifier.width(216.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    itemsIndexed(sections) { index, entry ->
                                        SectionNavRow(entry, active == index,
                                            linked[index].count { it.pending == true }) { selected = index }
                                    }
                                }
                                key(active) {
                                    LazyColumn(Modifier.weight(1f).fillMaxHeight(),
                                        contentPadding = PaddingValues(bottom = 32.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        item { DesktopSectionTitle(section.name.ifBlank { "Sección" }) }
                                        if (section.modules.isEmpty()) item { DesktopEmpty("Sin recursos publicados.") }
                                        itemsIndexed(section.modules) { index, module ->
                                            if (index > 0) {
                                                DesktopDivider()
                                                Spacer(Modifier.height(12.dp))
                                            }
                                            resource(module)
                                        }
                                    }
                                }
                            }
                        } else {
                            var expanded by remember { mutableStateOf(false) }
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                TextButton({ expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                                    DeskIcon(DeskIconKind.LAYERS, Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (expanded) "Cerrar índice" else section.name.ifBlank { "Sección" },
                                        Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    if (!expanded) Text("Cambiar")
                                }
                                if (expanded) {
                                    sections.forEachIndexed { index, entry ->
                                        SectionNavRow(entry, active == index, linked[index].count { it.pending == true }) {
                                            selected = index
                                            expanded = false
                                        }
                                    }
                                } else {
                                    if (section.modules.isEmpty()) DesktopEmpty("Sin recursos publicados.")
                                    section.modules.forEachIndexed { index, module ->
                                        if (index > 0) DesktopDivider()
                                        resource(module)
                                    }
                                }
                            }
                        }
                    }
            }
    }
}

@Composable
private fun SectionNavRow(
    section: CourseContentSection,
    selected: Boolean,
    pending: Int,
    onClick: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(14.dp)
    val outline =
        if (selected) {
            Modifier.border(BorderStroke(1.dp, palette.accent.copy(alpha = 0.35f)), shape)
        } else {
            Modifier
        }
    Row(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(if (selected) palette.accentSoft else Color.Transparent)
            .then(outline)
            .clickable(role = Role.Tab, onClickLabel = "Ver ${section.name}", onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(
            sectionIcon(section),
            if (selected) palette.accent else sectionTint(section, palette),
            30.dp,
        )
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                section.name.ifBlank { "Sección" },
                color = if (selected) palette.strong else palette.muted,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                buildString {
                    append(
                        if (section.modules.size == 1) "1 recurso"
                        else "${section.modules.size} recursos"
                    )
                    if (pending == 1) append(" · 1 pendiente")
                    else if (pending > 1) append(" · $pending pendientes")
                },
                color = if (selected) palette.muted else palette.faint,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ClassroomModule(
    module: CourseModule,
    tasks: List<AcademicTask>,
    canDownload: Boolean,
    onFile: (CourseFile) -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenTask: (AcademicTask) -> Unit,
    downloads: Map<CourseFile, DownloadedCourseFile?>,
    downloadingFile: String?,
    onOpenSaved: (DownloadedCourseFile) -> Unit,
) {
    val palette = LocalGlassPalette.current
    val task = remember(module, tasks) { taskForModule(module, tasks) }
    val kind = if (task != null) DeskIconKind.ASSIGNMENT else moduleIconKind(module)
    val tint = moduleTint(kind, palette)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconTile(kind, tint, 36.dp, description = iconDescription(kind))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(module.name, color = palette.strong, fontSize = 15.sp,
                    fontWeight = FontWeight.Medium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                val detail = task?.dueAtEpochSeconds?.let(::dueLine) ?: module.type
                if (detail.isNotBlank()) Text(detail, color = palette.muted, fontSize = 12.sp)
            }
            if (task != null) {
                val action = when (task.pending) {
                    true -> "Entregar"
                    false -> "Ver entrega"
                    null -> "Ver tarea"
                }
                DesktopIconCircle("$action · " + task.name, { onOpenTask(task) }, size = 48.dp,
                    background = tint.copy(alpha = .13f)) {
                    DeskIcon(if (task.pending == true) DeskIconKind.SEND else DeskIconKind.ASSIGNMENT,
                        Modifier.size(19.dp), tint)
                }
            } else module.url?.takeIf { it.isNotBlank() }?.let { url ->
                DesktopIconCircle("Abrir enlace · " + module.name, { onOpenUrl(url) }, size = 48.dp,
                    background = palette.info.copy(alpha = .12f)) {
                    DeskIcon(DeskIconKind.LINK, Modifier.size(19.dp), palette.info)
                }
            }
        }
        module.files.forEach { file ->
            AttachmentRow(file, canDownload, onFile, downloads[file], downloadingFile, onOpenSaved)
        }
    }
}

internal fun CourseFile.storageName(): String {
    val prefix = "m$moduleId-$sizeBytes-"
    return prefix + name.takeLast(100 - prefix.length)
}

internal fun CourseFile.findSaved(files: List<DownloadedCourseFile>, unique: Boolean): DownloadedCourseFile? {
    val matches = files.filter { it.name == name.take(200) }
    return matches.firstOrNull { it.id.drop(37).startsWith("m$moduleId-$sizeBytes-") }
        ?: matches.singleOrNull()?.takeIf { unique && !it.id.drop(37).matches(Regex("m[0-9]+-[0-9]+-.*")) }
}

@Composable
private fun AttachmentRow(
    file: CourseFile,
    canDownload: Boolean,
    onFile: (CourseFile) -> Unit,
    saved: DownloadedCourseFile?,
    downloading: String?,
    open: (DownloadedCourseFile) -> Unit,
) {
    val palette = LocalGlassPalette.current
    val kind = fileIconKind(file) ?: DeskIconKind.FILE_TEXT
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.track.copy(alpha = 0.14f))
            .padding(start = 10.dp, top = 7.dp, end = 6.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DeskIcon(
            kind,
            Modifier.size(15.dp),
            color = moduleTint(kind, palette),
            description = iconDescription(kind),
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                file.name,
                color = palette.strong,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                fileFormatLabel(file.name, file.mimeType),
                color = palette.faint,
                fontSize = 10.sp,
                maxLines = 1,
            )
        }
        when {
            saved != null -> TextButton({ open(saved) }) { Text("Abrir") }
            downloading == file.name -> androidx.compose.material3.CircularProgressIndicator(
                Modifier.padding(12.dp).size(20.dp).semantics { contentDescription = "Descargando " + file.name },
                strokeWidth = 2.dp,
            )
            else -> androidx.compose.material3.IconButton({ onFile(file) }, enabled = canDownload) {
                DeskIcon(DeskIconKind.DOWNLOAD, Modifier.size(19.dp),
                    if (canDownload) palette.accent else palette.faint, description = "Descargar " + file.name)
            }
        }
    }
}

private fun sectionIcon(section: CourseContentSection): DeskIconKind =
    when {
        section.name.contains("laboratorio", ignoreCase = true) -> DeskIconKind.GRID
        section.name.contains("unidad", ignoreCase = true) -> DeskIconKind.LAYERS
        else -> DeskIconKind.FOLDER
    }

private fun sectionTint(section: CourseContentSection, palette: GlassPalette): Color =
    when {
        section.name.contains("laboratorio", ignoreCase = true) -> ApprovedGreen
        section.name.contains("unidad", ignoreCase = true) -> palette.indigo
        else -> palette.muted
    }

/** Icono del módulo: primero la actividad (tarea, foro, cuestionario…), luego el archivo. */
private fun moduleIconKind(module: CourseModule): DeskIconKind =
    activityIconKind(module.modName)
        ?: activityIconKind(module.type)
        ?: fileIconKind(module.files.firstOrNull())
        ?: DeskIconKind.FILE_TEXT

private fun activityIconKind(type: String): DeskIconKind? {
    val label = type.lowercase()
    return when {
        label.isBlank() -> null
        label.contains("pdf") -> DeskIconKind.FILE_PDF
        label.contains("tarea") || label.contains("assign") || label.contains("entrega") ->
            DeskIconKind.ASSIGNMENT
        label.contains("cuestionario") || label.contains("quiz") || label.contains("examen") ->
            DeskIconKind.QUIZ
        label.contains("foro") || label.contains("forum") -> DeskIconKind.FORUM
        label.contains("carpeta") || label.contains("folder") -> DeskIconKind.FOLDER
        label.contains("etiqueta") || label.contains("label") -> DeskIconKind.TAG
        label.contains("enlace") ||
            label.contains("url") ||
            label.contains("vínculo") ||
            label.contains("vinculo") ||
            label.contains("página") ||
            label.contains("pagina") ||
            label.contains("libro") ||
            label.contains("page") -> DeskIconKind.LINK
        label.contains("video") -> DeskIconKind.VIDEO
        label.contains("imagen") -> DeskIconKind.IMAGE
        label.contains("hoja") || label.contains("cálculo") || label.contains("calculo") ->
            DeskIconKind.FILE_SHEET
        label.contains("presentaci") -> DeskIconKind.FILE_SLIDES
        else -> null
    }
}

/** Módulo del aula virtual que publica una tarea de Moodle (assign). */
internal fun isAssignmentModule(module: CourseModule): Boolean {
    if (module.modName.equals("assign", ignoreCase = true)) return true
    val type = module.type.trim().lowercase()
    return type.contains("tarea") || type.contains("assign")
}

/** Nombres más cortos que esto solo se emparejan por igualdad: "Tarea" no identifica nada. */
private const val MIN_LOOSE_TASK_NAME_LENGTH = 6

/**
 * Clave de nombre para emparejar módulos y tareas: sin tildes, mayúsculas ni signos, de modo que
 * "Tarea 2: Ensayo" y "tarea 2 ensayo" coincidan.
 */
internal fun taskNameKey(raw: String): String =
    raw.trim()
        .lowercase()
        .map { char ->
            when (char) {
                'á',
                'à',
                'ä',
                'â' -> 'a'
                'é',
                'è',
                'ë',
                'ê' -> 'e'
                'í',
                'ì',
                'ï',
                'î' -> 'i'
                'ó',
                'ò',
                'ö',
                'ô' -> 'o'
                'ú',
                'ù',
                'ü',
                'û' -> 'u'
                'ñ' -> 'n'
                'ç' -> 'c'
                else -> char
            }
        }
        .filter { it.isLetterOrDigit() }
        .joinToString("")

/**
 * Tarea que corresponde a un módulo del aula virtual. Primero por la instancia de Moodle (el id del
 * assign, el mismo que usa la entrega); si el origen no la publica, por nombre normalizado.
 * Devuelve null cuando no hay una única tarea: un módulo ambiguo conserva su enlace y nunca se
 * inventa una entrega.
 */
internal fun taskForModule(module: CourseModule, tasks: List<AcademicTask>): AcademicTask? =
    when {
        !isAssignmentModule(module) -> null
        module.instanceId > 0 ->
            tasks.singleOrNull { it.id == module.instanceId } ?: taskByName(module, tasks)
        else -> taskByName(module, tasks)
    }

/** Nombre normalizado como respaldo cuando el origen no publica la instancia del módulo. */
private fun taskByName(module: CourseModule, tasks: List<AcademicTask>): AcademicTask? {
    val key = taskNameKey(module.name)
    val exact = if (key.isEmpty()) null else tasks.singleOrNull { taskNameKey(it.name) == key }
    // Moodle puede publicar el módulo con un sufijo o prefijo distinto al de la tarea; solo se
    // acepta cuando un único candidato lo contiene.
    val loose =
        if (key.length < MIN_LOOSE_TASK_NAME_LENGTH) null
        else
            tasks
                .filter { task ->
                    val other = taskNameKey(task.name)
                    other.length >= MIN_LOOSE_TASK_NAME_LENGTH &&
                        (other.contains(key) || key.contains(other))
                }
                .singleOrNull()
    return exact ?: loose
}

/** Tipo de archivo por MIME o extensión; null cuando no hay archivo reconocible. */
internal fun fileIconKind(file: CourseFile?): DeskIconKind? = file?.let {
    fileIconKind(it.name, it.mimeType)
}

internal fun fileIconKind(name: String, mimeType: String): DeskIconKind? {
    val mime = mimeType.lowercase()
    val extension = name.substringAfterLast('.', "").lowercase()
    return when {
        mime == "application/pdf" || extension == "pdf" -> DeskIconKind.FILE_PDF
        mime.startsWith("image/") || extension in ImageExtensions -> DeskIconKind.IMAGE
        mime.contains("spreadsheet") ||
            mime.contains("excel") ||
            mime.contains("csv") ||
            extension in SheetExtensions -> DeskIconKind.FILE_SHEET
        mime.contains("presentation") ||
            mime.contains("powerpoint") ||
            extension in SlideExtensions -> DeskIconKind.FILE_SLIDES
        mime.startsWith("text/") ||
            mime.contains("word") ||
            mime.contains("opendocument.text") ||
            extension in DocumentExtensions -> DeskIconKind.FILE_TEXT
        mime.contains("zip") || mime.contains("compressed") || extension in ArchiveExtensions ->
            DeskIconKind.FOLDER
        else -> null
    }
}

private val ImageExtensions = setOf("png", "jpg", "jpeg", "gif", "webp", "svg", "bmp", "heic")
private val SheetExtensions = setOf("xls", "xlsx", "ods", "csv")
private val SlideExtensions = setOf("ppt", "pptx", "odp")
private val DocumentExtensions = setOf("doc", "docx", "odt", "txt", "rtf", "md")
private val ArchiveExtensions = setOf("zip", "rar", "7z", "tar", "gz")

internal fun fileFormatLabel(name: String, mimeType: String): String {
    val extension = name.substringAfterLast('.', "").uppercase()
    if (extension.length in 1..5) return extension
    return mimeType.substringAfter('/', "").uppercase().ifBlank { "Archivo" }
}

internal fun moduleTint(kind: DeskIconKind, palette: GlassPalette): Color =
    when (kind) {
        DeskIconKind.FILE_PDF -> Color(0xFFE45360)
        DeskIconKind.FILE_SHEET -> ApprovedGreen
        DeskIconKind.FILE_SLIDES -> CautionAmber
        DeskIconKind.FILE_TEXT -> desktopCourseAccent(4)
        DeskIconKind.IMAGE -> palette.info
        DeskIconKind.LINK -> palette.indigo
        DeskIconKind.ASSIGNMENT -> desktopCourseAccent(0)
        DeskIconKind.QUIZ -> palette.indigo
        DeskIconKind.FORUM -> palette.info
        DeskIconKind.FOLDER -> palette.muted
        DeskIconKind.TAG -> palette.faint
        DeskIconKind.VIDEO -> CautionAmber
        else -> palette.accent
    }

/** Etiqueta accesible del icono: el nombre del tipo, no el del recurso (que ya está al lado). */
internal fun iconDescription(kind: DeskIconKind): String =
    when (kind) {
        DeskIconKind.FILE_PDF -> "Archivo PDF"
        DeskIconKind.FILE_SHEET -> "Hoja de cálculo"
        DeskIconKind.FILE_SLIDES -> "Presentación"
        DeskIconKind.FILE_TEXT -> "Documento"
        DeskIconKind.IMAGE -> "Imagen"
        DeskIconKind.LINK -> "Enlace"
        DeskIconKind.ASSIGNMENT -> "Tarea"
        DeskIconKind.QUIZ -> "Cuestionario"
        DeskIconKind.FORUM -> "Foro"
        DeskIconKind.FOLDER -> "Carpeta"
        DeskIconKind.TAG -> "Etiqueta"
        DeskIconKind.VIDEO -> "Video"
        else -> "Recurso"
    }

/* ------------------------------------------------------------------ apoyo */

@Composable
internal fun IconTile(kind: DeskIconKind, tint: Color, size: Dp, description: String? = null) {
    Box(
        Modifier.size(size)
            .clip(RoundedCornerShape(size * 0.32f))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        DeskIcon(kind, Modifier.size(size * 0.48f), color = tint, description = description)
    }
}

private fun absences(attendance: CourseAttendance): Int =
    (attendance.dictated - attendance.attended).coerceAtLeast(0)

private fun absencesLabel(count: Int): String = if (count == 1) "1 falta" else "$count faltas"

private fun attendanceColor(percentage: Double): Color =
    when {
        percentage >= 80.0 -> ApprovedGreen
        percentage >= 70.0 -> CautionAmber
        else -> Color(0xFFC0392B)
    }

private fun attendanceState(percentage: Double): String =
    when {
        percentage >= 80.0 -> "En regla"
        percentage >= 70.0 -> "Cerca del límite"
        else -> "En riesgo"
    }

internal fun dueDateLine(due: Long): String {
    val local = (Instant.fromEpochSeconds(due) - 5.hours).toString().take(16).replace('T', ' ')
    val date = institutionDateLabel(institutionDate(due)).replaceFirstChar { it.lowercase() }
    return "$date · ${local.takeLast(5)}"
}

private fun dueLine(due: Long): String = "Vence ${dueDateLine(due)}"

internal fun deadlineChip(due: Long, now: Long): String {
    if (due < now) return "Vencida"
    val text = deadlineText(due, now)
    return when (text) {
        "Hoy",
        "Mañana" -> text
        else -> "En ${text.lowercase()}"
    }
}
