package org.basadrito.app.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import org.basadrito.app.designsystem.*
import org.basadrito.app.domain.academic.*
import org.basadrito.app.domain.calendar.institutionDate
import org.basadrito.app.domain.courses.CourseSummary
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

private val ApprovedGreen = Color(0xFF1E9C69)
private val CautionAmber = Color(0xFFE39232)
private val SpreadIndigo = Color(0xFF5A5CD3)
private const val PASSING_AVERAGE = 10.5
private const val MAX_GRADE = 20.0

/**
 * Detalle de curso de escritorio (diseños 04.2 Notas, Asistencia y Aula virtual).
 * Todo valor proviene de Intranet/Moodle; los datos ausentes se muestran como estados
 * vacíos explícitos en lugar de inventar desgloses que el dominio no expone.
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
    canPrepareAssignment: Boolean = false,
    onPrepareAssignment: (AcademicTask) -> Unit = {},
    onContentOpenFailure: (Throwable) -> Unit = {},
    onSyllabus: (CourseGradeDetail) -> Unit = {},
    onFile: (CourseFile) -> Unit = {},
    onSimulate: (Int) -> Unit = {},
) {
    val palette = LocalGlassPalette.current
    var tab by rememberSaveable(course.id) { mutableIntStateOf(0) }
    var simulateAbsence by rememberSaveable(course.id) { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val nowInstant = remember(course.id) { Clock.System.now() }
    val now = nowInstant.epochSeconds

    val attendance = remember(course, courses, academic.attendance) {
        uniqueCourseMatch(course, courses, academic.attendance) { it.course }
    }
    val classes = remember(course, courses, academic.classes) {
        matchingCourseClasses(course, courses, academic.classes).orEmpty()
    }
    val next = remember(course, courses, academic.classes, nowInstant) {
        nextClass(course, courses, academic.classes, nowInstant)
    }
    val grade = remember(course, courses, grades) {
        uniqueCourseMatch(course, courses, grades?.getOrNull()) { it.courseName }
    }
    val units = remember(grade) {
        grade?.units.orEmpty().map { unit ->
            UnitView(
                name = unit.name,
                total = gradeValue(unit.total),
                ec = gradeValue(unit.ec), ed = gradeValue(unit.ed), ep = gradeValue(unit.ep),
                ecPercent = unit.ecPercent, edPercent = unit.edPercent, epPercent = unit.epPercent,
            )
        }
    }
    val average = remember(units, grade) {
        gradeValue(grade?.finalGrade)
            ?: units.mapNotNull { it.total }.takeIf { it.isNotEmpty() }?.average()
    }
    val gap = remember(units) { epTarget(units) }

    val tasks = remember(course.id, academic.tasks) { academic.tasks?.filter { it.courseId == course.id } }
    val pendingKnown = tasks != null && !tasksPartial && tasks.none { it.pending == null }
    val pending = remember(tasks, pendingKnown) {
        if (!pendingKnown) emptyList()
        else tasks.orEmpty().filter { it.pending == true }.sortedBy { it.dueAtEpochSeconds ?: Long.MAX_VALUE }
    }
    val pendingCount = if (pendingKnown) pending.size else null
    val week = remember(courses, now) { academicWeek(courses, now) }

    val teacher = academic.teachers?.get(course.id)?.takeIf { it.isNotBlank() }
    val classroom = (next?.detail ?: classes.firstOrNull()?.detail)?.takeIf { it.isNotBlank() }
    // Intranet reutiliza `detail` para aula, sección o docente: solo se etiqueta como aula si lo parece.
    val room = classroom?.takeIf { it.startsWith("aula", ignoreCase = true) || it.startsWith("lab", ignoreCase = true) }
    val schedule = next?.takeIf { it.startTime.isNotBlank() || it.endTime.isNotBlank() }
    val syllabusReady = grade != null && grade.studentSectionId.isNotBlank() && grade.syllabusTeacherId.isNotBlank()

    val chips = buildList {
        grade?.section?.takeIf { it.isNotBlank() }?.let { section ->
            add(if (section.startsWith("Sección", ignoreCase = true)) section else "Sección $section")
        }
        grade?.credits?.takeIf { it.isNotBlank() }?.let { credits ->
            add(if (credits.contains("crédit", ignoreCase = true)) credits else "$credits créditos")
        }
        room?.let { add(it) }
    }
    val subtitle = listOfNotNull(
        teacher,
        classroom,
        schedule?.let { "${it.day} ${it.startTime} – ${it.endTime}".trim() },
    ).joinToString(" · ")

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
            BoxWithConstraints(Modifier.widthIn(max = 1280.dp).fillMaxWidth().padding(bottom = 24.dp)) {
                val wide = maxWidth >= 1100.dp
                val header: @Composable () -> Unit = {
                    CourseHeaderBlock(course, subtitle, chips, onBack)
                }
                val summary: @Composable (Modifier) -> Unit = { modifier ->
                    DesktopCard(modifier, padding = 18.dp) {
                        Row(Modifier.fillMaxWidth().height(62.dp), verticalAlignment = Alignment.CenterVertically) {
                            DesktopStat(
                                value = average?.let { decimalText(it, 1) } ?: "—",
                                label = "Promedio", unit = "/ 20", modifier = Modifier.weight(1f),
                            )
                            HeaderDivider()
                            DesktopStat(
                                value = attendance?.percentage?.let { "${academicNumber(it)} %" } ?: "—",
                                label = "Asistencia", modifier = Modifier.weight(1f),
                                valueColor = attendance?.percentage?.let { attendanceColor(it) },
                            )
                            HeaderDivider()
                            DesktopStat(
                                value = pendingCount?.toString() ?: "—",
                                label = "Pendientes", modifier = Modifier.weight(1f),
                                valueColor = if ((pendingCount ?: 0) > 0) palette.accent else null,
                            )
                        }
                    }
                }
                Column(Modifier.fillMaxWidth()) {
                if (wide) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Box(Modifier.weight(1f)) { header() }
                        Spacer(Modifier.width(24.dp))
                        summary(Modifier.width(520.dp))
                    }
                } else {
                    header()
                    Spacer(Modifier.height(14.dp))
                    summary(Modifier.fillMaxWidth())
                }

                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Notas", "Asistencia", "Aula virtual").forEachIndexed { index, title ->
                            Box(Modifier.semantics(mergeDescendants = true) {
                                role = Role.Tab
                                selected = tab == index
                            }) {
                                DesktopPill(title, selected = tab == index, height = 38.dp, onClick = { tab = index })
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (syllabusReady && canDownload) {
                        DesktopSolidPill("Abrir sílabo del curso", onClick = { onSyllabus(grade) },
                            leading = { DeskIcon(DeskIconKind.FILE_TEXT, Modifier.size(15.dp), color = palette.base) })
                    } else {
                        DesktopPill("Abrir sílabo del curso", enabled = false, height = 38.dp,
                            leading = { DeskIcon(DeskIconKind.FILE_TEXT, Modifier.size(15.dp), color = palette.faint) })
                    }
                }

                Spacer(Modifier.height(18.dp))
                when (tab) {
                    0 -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(840f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            GradesPanel(grades, grade, units, gap, onSimulate = { onSimulate(course.id) })
                        }
                        Column(Modifier.weight(419f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            AverageCard(average, units)
                            UnitEvolutionCard(units)
                            NextAssessmentCard(pending.firstOrNull(), pendingKnown, tasksPartial, now)
                        }
                    }
                    1 -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(840f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                OfficialAttendanceCard(attendance, Modifier.weight(1f))
                                RemainingAbsencesCard(attendance, Modifier.weight(1f))
                            }
                            AbsenceSimulationCard(attendance, next, simulateAbsence, onToggle = { simulateAbsence = it })
                            NextClassCard(course, next)
                            WeeklyHistoryCard(week)
                        }
                        Column(Modifier.weight(419f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            AttendanceMetricsCard(attendance, week)
                            AttendanceWarningCard(attendance)
                        }
                    }
                    else -> VirtualClassroom(
                        course = course,
                        contents = contents,
                        tasks = tasks,
                        pending = pending,
                        pendingKnown = pendingKnown,
                        tasksPartial = tasksPartial,
                        pendingCount = pendingCount,
                        syllabusReady = syllabusReady && canDownload,
                        onSyllabus = { grade?.let(onSyllabus) },
                        canDownload = canDownload,
                        canPrepareAssignment = canPrepareAssignment,
                        onPrepareAssignment = onPrepareAssignment,
                        onContentOpenFailure = onContentOpenFailure,
                        onFile = onFile,
                        columns = if (wide) 3 else 2,
                        now = now,
                    )
                }

                if (savedFiles.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    DesktopCard {
                        DesktopSectionTitle("Archivos guardados")
                        Spacer(Modifier.height(4.dp))
                        savedFiles.forEach { file ->
                            TextButton({ onOpenSaved(file) }) { Text("Abrir ${file.name}", fontSize = 12.sp) }
                        }
                    }
                }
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
            DesktopOutlinePill("Mis cursos", onClick = onBack,
                leading = { DeskIcon(DeskIconKind.ARROW_LEFT, Modifier.size(14.dp), color = palette.strong) })
            Spacer(Modifier.height(10.dp))
        }
        Text(courseDisplayName(course.name), color = palette.strong, fontSize = 30.sp, lineHeight = 36.sp,
            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (subtitle.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(subtitle, color = palette.muted, fontSize = 12.sp, lineHeight = 17.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(44.dp).background(palette.cardBorder))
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
    val closed: Boolean get() = ec != null && ed != null && ep != null
    val partial: Boolean get() = !closed && (ec != null || ed != null || ep != null)
    val hasEvidence: Boolean get() = ec != null || ed != null || ep != null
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
    return if (required.isFinite()) EpTarget(last.name.ifBlank { "última unidad" }, required) else null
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
            grade?.formula?.takeIf { it.isNotBlank() }?.let {
                DesktopBadge("Fórmula: $it", color = palette.muted)
            }
        }
        Spacer(Modifier.height(14.dp))
        when {
            grades == null -> DesktopEmpty("Consultando calificaciones…")
            grades.isFailure -> DesktopEmpty("No se pudieron consultar las calificaciones de este curso.")
            grade == null -> DesktopEmpty("Intranet no publica calificaciones para este curso.")
            units.isEmpty() -> DesktopEmpty("No hay parciales publicados para este curso.")
            else -> {
                units.forEachIndexed { index, unit ->
                    if (index > 0) DesktopDivider(Modifier.padding(vertical = 16.dp))
                    UnitHeader(unit)
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        EvidenceCard("EC", unit.ecPercent, unit.ec, Modifier.weight(1f))
                        EvidenceCard("ED", unit.edPercent, unit.ed, Modifier.weight(1f))
                        EvidenceCard("EP", unit.epPercent, unit.ep, Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(16.dp))
                GapBand(gap, onSimulate)
            }
        }
    }
}

@Composable
private fun UnitHeader(unit: UnitView) {
    val palette = LocalGlassPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(unit.name, color = palette.strong, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(8.dp))
        when {
            unit.closed -> DesktopBadge("Cerrada", color = ApprovedGreen)
            unit.partial -> DesktopBadge("En curso · parcial", color = CautionAmber)
            unit.hasEvidence -> DesktopBadge("En curso", color = palette.info)
            else -> DesktopBadge("Sin evidencias", color = palette.faint)
        }
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(unit.total?.let { decimalText(it, 1) } ?: "—", color = palette.strong, fontSize = 22.sp,
                lineHeight = 26.sp, fontWeight = FontWeight.Bold)
            Text(if (unit.partial && unit.total != null) " parcial / 20" else " / 20", color = palette.faint, fontSize = 11.sp,
                modifier = Modifier.padding(bottom = 3.dp))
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
        Text(value?.let { decimalText(it, 1) } ?: "—",
            color = if (value == null) palette.faint else palette.strong,
            fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun GapBand(gap: EpTarget?, onSimulate: () -> Unit) {
    val palette = LocalGlassPalette.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ApprovedGreen.copy(alpha = 0.12f))
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            when {
                gap == null -> Text(
                    "Para aprobar necesitas un promedio de 10.5 o más. Aún faltan datos de las dos unidades " +
                        "para estimar cuánto necesitas en el EP.",
                    color = palette.muted, fontSize = 11.sp, lineHeight = 16.sp,
                )
                gap.value <= 0.0 -> Text("Con las notas registradas ya alcanzas el promedio 10.5.",
                    color = palette.muted, fontSize = 12.sp, lineHeight = 17.sp)
                gap.value > MAX_GRADE -> Text(
                    "Con el EP no se alcanza el promedio 10.5: haría falta más de 20 en la ${gap.unit}.",
                    color = palette.muted, fontSize = 12.sp, lineHeight = 17.sp,
                )
                else -> {
                    Text("Para aprobar (promedio 10.5 o más) necesitas en el EP de la ${gap.unit}",
                        color = palette.muted, fontSize = 11.sp, lineHeight = 16.sp)
                    Text("al menos ${decimalText(gap.value, 1)}", color = palette.strong, fontSize = 20.sp,
                        lineHeight = 25.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        DesktopSolidPill("Simular", onClick = onSimulate,
            leading = { DeskIcon(DeskIconKind.CALCULATOR, Modifier.size(15.dp), color = palette.base) })
    }
}

@Composable
private fun AverageCard(average: Double?, units: List<UnitView>) {
    val palette = LocalGlassPalette.current
    val state = when {
        units.isNotEmpty() && average == null -> "Sin promedio publicado"
        units.isNotEmpty() && units.all { it.closed } -> "Cerrado"
        units.isNotEmpty() -> "En curso · ${units.last().name}"
        average != null -> "Calificación final"
        else -> "Sin notas"
    }
    DesktopAccentCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Promedio del curso", color = Color.White.copy(alpha = 0.82f), fontSize = 11.sp,
                fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            DesktopBadge(state, color = Color.White, background = Color.White.copy(alpha = 0.18f))
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(average?.let { decimalText(it, 1) } ?: "—", color = Color.White, fontSize = 44.sp,
                lineHeight = 50.sp, fontWeight = FontWeight.Bold)
            Text("/ 20", color = Color.White.copy(alpha = 0.78f), fontSize = 13.sp,
                modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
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
            Box(Modifier.align(Alignment.CenterStart).offset(x = maxWidth * 0.525f - 1.dp)
                .width(2.dp).height(14.dp).background(Color.White.copy(alpha = 0.85f)))
        }
        Spacer(Modifier.height(5.dp))
        Text("Aprueba desde 10.5", color = Color.White.copy(alpha = 0.78f), fontSize = 10.sp)
        if (average == null) {
            Spacer(Modifier.height(6.dp))
            Text("Intranet no publica el promedio de este curso.", color = Color.White.copy(alpha = 0.78f),
                fontSize = 10.sp, lineHeight = 14.sp)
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
                Text("$label vs. ${units.first().name}", color = if (it >= 0) ApprovedGreen else palette.warning,
                    fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }
        Spacer(Modifier.height(12.dp))
        if (units.isEmpty()) {
            DesktopEmpty("Sin notas por unidad para mostrar.")
        } else {
            units.forEachIndexed { index, unit ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(unit.name, color = palette.muted, fontSize = 11.sp, maxLines = 1,
                        modifier = Modifier.width(66.dp))
                    DesktopProgress(
                        fraction = ((unit.total ?: 0.0) / MAX_GRADE).toFloat().coerceIn(0f, 1f),
                        color = when (index.mod(3)) {
                            0 -> palette.accent
                            1 -> CautionAmber
                            else -> palette.info
                        },
                        modifier = Modifier.weight(1f),
                        height = 8.dp,
                    )
                    Text(unit.total?.let { decimalText(it, 1) } ?: "—", color = palette.strong,
                        fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End,
                        modifier = Modifier.width(34.dp))
                }
                if (index < units.lastIndex) Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun NextAssessmentCard(task: AcademicTask?, pendingKnown: Boolean, tasksPartial: Boolean, now: Long) {
    val palette = LocalGlassPalette.current
    DesktopCard(Modifier.fillMaxWidth()) {
        if (task == null) {
            DesktopLabel("Próxima evaluación")
            Spacer(Modifier.height(6.dp))
            DesktopEmpty(
                when {
                    !pendingKnown && tasksPartial -> "No se pudieron confirmar las tareas del curso."
                    !pendingKnown -> "El estado de las entregas no está disponible."
                    else -> "No hay evaluaciones pendientes con fecha."
                },
            )
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconTile(DeskIconKind.CALENDAR, CautionAmber, 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    DesktopLabel("Próxima evaluación")
                    Text(task.name, color = palette.strong, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(task.dueAtEpochSeconds?.let { dueDateLine(it) } ?: "Sin fecha de entrega",
                        color = palette.faint, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                task.dueAtEpochSeconds?.let { due ->
                    DesktopBadge(deadlineChip(due, now), color = if (due < now) palette.warning else CautionAmber)
                }
            }
        }
    }
}

/* -------------------------------------------------------------- asistencia */

@Composable
private fun OfficialAttendanceCard(attendance: CourseAttendance?, modifier: Modifier) {
    val palette = LocalGlassPalette.current
    val percentage = attendance?.percentage
    DesktopCard(modifier, padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Asistencia oficial", color = palette.strong, fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            percentage?.let { DesktopBadge(attendanceState(it), color = attendanceColor(it)) }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(percentage?.let { academicNumber(it) } ?: "—", color = palette.strong, fontSize = 40.sp,
                lineHeight = 44.sp, fontWeight = FontWeight.Bold)
            Text(" %", color = palette.muted, fontSize = 14.sp, modifier = Modifier.padding(bottom = 6.dp))
        }
        Spacer(Modifier.height(10.dp))
        DesktopProgress(
            fraction = ((percentage ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f),
            color = percentage?.let { attendanceColor(it) } ?: palette.track,
            height = 6.dp,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            attendance?.let { "${it.attended} de ${it.dictated} clases con registro · ${absencesLabel(absences(it))}" }
                ?: "Sin registro de asistencia en Intranet.",
            color = palette.muted, fontSize = 11.sp, lineHeight = 16.sp,
        )
        Spacer(Modifier.height(4.dp))
        Text("Intranet solo publica el total del curso, sin desglose por teoría y laboratorio.",
            color = palette.faint, fontSize = 10.sp, lineHeight = 14.sp)
    }
}

@Composable
private fun RemainingAbsencesCard(attendance: CourseAttendance?, modifier: Modifier) {
    val palette = LocalGlassPalette.current
    DesktopCard(modifier, padding = 20.dp) {
        Text("Restantes", color = palette.strong, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(attendance?.let { absences(it).toString() } ?: "—", color = palette.strong, fontSize = 40.sp,
                lineHeight = 44.sp, fontWeight = FontWeight.Bold)
            Text(attendance?.let { if (absences(it) == 1) " falta registrada" else " faltas registradas" }
                ?: " faltas registradas", color = palette.muted, fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 8.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            attendance?.let { "${it.attended} de ${it.dictated} clases asistidas" }
                ?: "Intranet no publica cuántas clases se dictaron.",
            color = palette.muted, fontSize = 11.sp,
        )
        Spacer(Modifier.height(4.dp))
        Text("Intranet no publica el mínimo exigido, así que no se puede calcular cuántas faltas te quedan.",
            color = palette.faint, fontSize = 10.sp, lineHeight = 14.sp)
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
                Text("¿Y si falto a la próxima clase?", color = palette.strong, fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold)
                Text(
                    next?.let { "${it.day} · ${it.startTime} – ${it.endTime}" }
                        ?: "Sin próxima clase registrada",
                    color = palette.faint, fontSize = 11.sp,
                )
            }
            Switch(
                checked = simulate, onCheckedChange = onToggle, enabled = available,
                modifier = Modifier.semantics { contentDescription = "Simular falta a la próxima clase" },
            )
        }
        if (!available) {
            Spacer(Modifier.height(8.dp))
            DesktopEmpty("No hay registro de asistencia para hacer la simulación.")
        } else if (simulate) {
            val simulated = attendance.attended * 100.0 / (attendance.dictated + 1)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Asistencia simulada: ${academicNumber(simulated)} %", color = palette.strong,
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(10.dp))
                DesktopBadge(attendanceState(simulated), color = attendanceColor(simulated))
            }
            Spacer(Modifier.height(4.dp))
            Text("${attendance.attended} de ${attendance.dictated + 1} clases si faltas a la próxima.",
                color = palette.faint, fontSize = 11.sp)
        } else {
            Spacer(Modifier.height(8.dp))
            Text("Actívalo para descontar la próxima clase del total oficial.",
                color = palette.faint, fontSize = 11.sp)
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
                Text(next?.let { "${it.day} · ${it.startTime} – ${it.endTime}" } ?: "Sin clase programada",
                    color = palette.strong, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    next?.let { row -> listOfNotNull(row.detail.takeIf { it.isNotBlank() },
                        courseDisplayName(course.name)).joinToString(" · ") } ?: "Horario no disponible",
                    color = palette.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(50)).background(palette.track)
                .semantics { contentDescription = "Marcar mi asistencia, no disponible desde la app" },
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            DeskIcon(DeskIconKind.CHECK_CIRCLE, Modifier.size(16.dp), color = palette.faint)
            Spacer(Modifier.width(8.dp))
            Text("Marcar mi asistencia", color = palette.faint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(6.dp))
        Text("Intranet no permite registrar asistencia desde la app.", color = palette.faint, fontSize = 10.sp)
    }
}

@Composable
private fun WeeklyHistoryCard(week: Pair<Int, Int>?) {
    val palette = LocalGlassPalette.current
    val weeks = (week?.second ?: 17).coerceIn(1, 17)
    DesktopCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DesktopSectionTitle("Historial por semana")
            Spacer(Modifier.weight(1f))
            Text(week?.let { "Semana ${it.first} de ${it.second}" } ?: "Semana actual por confirmar",
                color = palette.faint, fontSize = 11.sp)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(weeks) { index ->
                val number = index + 1
                Box(
                    Modifier.size(26.dp).clip(CircleShape).background(palette.card)
                        .semantics { contentDescription = "Semana $number: sin registro" },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(number.toString(), color = palette.faint, fontSize = 10.sp)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "Intranet no expone el detalle semanal: no hay asistencias ni faltas por semana para mostrar.",
            color = palette.muted, fontSize = 11.sp, lineHeight = 16.sp,
        )
    }
}

@Composable
private fun AttendanceMetricsCard(attendance: CourseAttendance?, week: Pair<Int, Int>?) {
    val palette = LocalGlassPalette.current
    DesktopCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MiniMetric("Asistencia global",
                attendance?.percentage?.let { "${academicNumber(it)} %" } ?: "—", Modifier.weight(1f),
                attendance?.percentage?.let { attendanceColor(it) })
            HeaderDivider()
            MiniMetric("Faltas registradas", attendance?.let { absences(it).toString() } ?: "—",
                Modifier.weight(1f))
            HeaderDivider()
            MiniMetric("Semanas sin registro", week?.second?.takeIf { attendance?.percentage != null }?.toString() ?: "—",
                Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Text("Las semanas sin registro se cuentan sobre el total del período; Intranet no publica el detalle.",
            color = palette.faint, fontSize = 10.sp, lineHeight = 14.sp)
    }
}

@Composable
private fun MiniMetric(label: String, value: String, modifier: Modifier, valueColor: Color? = null) {
    val palette = LocalGlassPalette.current
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value, color = valueColor ?: palette.strong, fontSize = 24.sp, lineHeight = 28.sp,
            fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, color = palette.faint, fontSize = 10.sp, lineHeight = 13.sp,
            textAlign = TextAlign.Center, maxLines = 2)
    }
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
                    Text("Asistencia sin datos", color = palette.strong, fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(3.dp))
                    Text("Intranet no publica la asistencia de este curso.",
                        color = palette.muted, fontSize = 11.sp, lineHeight = 15.sp)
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
                Text(if (risk) "Asistencia en riesgo" else "Cerca del límite", color = palette.strong,
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Text(
                    if (risk) "Estás por debajo del 70 %. Revisa el reglamento del curso antes de faltar."
                    else "Estás por debajo del 80 %. Intranet solo publica el total, sin desglose por teoría o laboratorio.",
                    color = palette.muted, fontSize = 11.sp, lineHeight = 15.sp,
                )
            }
        }
    }
}

/* ------------------------------------------------------------ aula virtual */

@Composable
private fun VirtualClassroom(
    course: CourseSummary,
    contents: Result<List<CourseContentSection>>?,
    tasks: List<AcademicTask>?,
    pending: List<AcademicTask>,
    pendingKnown: Boolean,
    tasksPartial: Boolean,
    pendingCount: Int?,
    syllabusReady: Boolean,
    onSyllabus: () -> Unit,
    canDownload: Boolean,
    canPrepareAssignment: Boolean,
    onPrepareAssignment: (AcademicTask) -> Unit,
    onContentOpenFailure: (Throwable) -> Unit,
    onFile: (CourseFile) -> Unit,
    columns: Int,
    now: Long,
) {
    val palette = LocalGlassPalette.current
    val uriHandler = LocalUriHandler.current
    var expanded by rememberSaveable(course.id) { mutableStateOf<String?>(null) }
    val openUrl: (String) -> Unit = { url -> runCatching { uriHandler.openUri(url) }.onFailure(onContentOpenFailure) }
    val sections = remember(contents) {
        val loaded = contents?.getOrNull().orEmpty()
        val named = loaded.filter {
            it.name.contains("unidad", ignoreCase = true) || it.name.contains("laboratorio", ignoreCase = true)
        }
        val otherModules = loaded.filterNot { it in named }.flatMap { it.modules }
        val hasOthers = loaded.any { it !in named }
        named + if (!hasOthers) emptyList() else listOf(CourseContentSection("Otros recursos", otherModules))
    }

    val pendingBySection = remember(pending, sections) {
        val matches = pending.associateWith { task ->
            sections.filter { section ->
                val key = courseNameKey(section.name)
                key.isNotEmpty() && courseNameKey(task.name).contains(key)
            }
        }
        sections.associateWith { section ->
            matches.values.count { hit -> hit.size == 1 && hit.first() == section }
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ActionCard(
                title = "Avisos",
                subtitle = "Comunicados del docente",
                icon = DeskIconKind.BELL,
                tint = palette.accent,
                badge = pendingCount?.let {
                    when {
                        it == 0 -> "Sin pendientes"
                        it == 1 -> "1 pendiente"
                        else -> "$it pendientes"
                    }
                } ?: "Sin datos",
                badgeColor = palette.accent,
                modifier = Modifier.weight(1f),
            )
            ActionCard(
                title = "Sílabo",
                subtitle = if (syllabusReady) "Plan de estudios del curso" else "Sílabo no disponible",
                icon = DeskIconKind.FILE_TEXT,
                tint = SpreadIndigo,
                enabled = syllabusReady,
                onClick = if (syllabusReady) onSyllabus else null,
                modifier = Modifier.weight(1f),
            )
            ActionCard(
                title = "Videollamada",
                subtitle = "Unirse a la clase en línea",
                icon = DeskIconKind.VIDEO,
                tint = CautionAmber,
                badge = "No disponible",
                badgeColor = palette.faint,
                enabled = false,
                modifier = Modifier.weight(1f),
            )
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DesktopSectionTitle("Unidades y laboratorios")
            Spacer(Modifier.weight(1f))
            if (sections.isNotEmpty()) {
                DesktopBadge("${sections.size} secciones publicadas", color = palette.muted)
            }
        }

        when {
            contents == null -> DesktopCard(Modifier.fillMaxWidth()) { DesktopEmpty("Consultando aula virtual…") }
            contents.isFailure -> DesktopCard(Modifier.fillMaxWidth()) {
                DesktopEmpty("No se pudo consultar el aula virtual de este curso.")
            }
            sections.isEmpty() -> DesktopCard(Modifier.fillMaxWidth()) {
                DesktopEmpty("El aula virtual no tiene contenido publicado.")
            }
            else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                sections.chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        row.forEach { section ->
                            SectionCard(
                                section = section,
                                expanded = expanded == section.name,
                                onToggle = { expanded = if (expanded == section.name) null else section.name },
                                pending = pendingBySection[section] ?: 0,
                                canDownload = canDownload,
                                onFile = onFile,
                                onOpenUrl = openUrl,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top) {
            DeliveriesCard(
                pending = pending, pendingKnown = pendingKnown, tasksPartial = tasksPartial,
                canPrepareAssignment = canPrepareAssignment, onPrepareAssignment = onPrepareAssignment,
                now = now, modifier = Modifier.weight(1f),
            )
            RecentNoticesCard(
                tasks = tasks, course = course, tasksPartial = tasksPartial, now = now,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ActionCard(
    title: String,
    subtitle: String,
    icon: DeskIconKind,
    tint: Color,
    modifier: Modifier,
    badge: String? = null,
    badgeColor: Color = LocalGlassPalette.current.muted,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val palette = LocalGlassPalette.current
    val clickable = if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = "Abrir $title", onClick = onClick) else Modifier
    DesktopCard(modifier.then(clickable), radius = 20.dp, padding = 16.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, if (enabled) tint else palette.faint, 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, modifier = Modifier.weight(1f), color = if (enabled) palette.strong else palette.muted,
                        fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    if (badge != null) {
                        Spacer(Modifier.width(6.dp))
                        DesktopBadge(badge, color = if (enabled) badgeColor else palette.faint)
                    }
                }
                Text(subtitle, color = palette.faint, fontSize = 11.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
            if (onClick != null) {
                DeskIcon(DeskIconKind.ARROW_UP_RIGHT, Modifier.size(16.dp), color = palette.muted)
            }
        }
    }
}

@Composable
private fun SectionCard(
    section: CourseContentSection,
    expanded: Boolean,
    onToggle: () -> Unit,
    pending: Int,
    canDownload: Boolean,
    onFile: (CourseFile) -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier,
) {
    val palette = LocalGlassPalette.current
    val laboratory = section.name.contains("laboratorio", ignoreCase = true)
    DesktopCard(
        modifier.clickable(
            role = Role.Button,
            onClickLabel = if (expanded) "Contraer ${section.name}" else "Expandir ${section.name}",
            onClick = onToggle,
        ),
        radius = 20.dp, padding = 16.dp,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconTile(if (laboratory) DeskIconKind.GRID else DeskIconKind.LAYERS,
                if (laboratory) ApprovedGreen else SpreadIndigo, 38.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(section.name, color = palette.strong, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (section.modules.isEmpty()) "Sin recursos publicados"
                    else "Recursos y tareas · ${section.modules.size}",
                    color = palette.faint, fontSize = 11.sp, maxLines = 1,
                )
            }
            if (pending > 0) {
                DesktopBadge(if (pending == 1) "1 pendiente" else "$pending pendientes", color = palette.accent)
                Spacer(Modifier.width(6.dp))
            }
            HomeChevron(expanded, if (expanded) "Contraer ${section.name}" else "Expandir ${section.name}")
        }
        if (expanded) {
            if (section.modules.isEmpty()) {
                Spacer(Modifier.height(10.dp))
                DesktopEmpty("Esta sección no tiene recursos ni tareas publicadas.")
            } else {
                section.modules.forEach { module ->
                    Spacer(Modifier.height(10.dp))
                    DesktopDivider()
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(module.name, color = palette.strong, fontSize = 12.sp,
                                fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (module.type.isNotBlank()) {
                                Text(module.type, color = palette.faint, fontSize = 10.sp)
                            }
                        }
                        module.url?.takeIf { it.isNotBlank() }?.let { url ->
                            TextButton(onClick = { onOpenUrl(url) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                Text("Abrir", fontSize = 11.sp)
                            }
                        }
                    }
                    module.files.forEach { file ->
                        TextButton(onClick = { onFile(file) }, enabled = canDownload,
                            contentPadding = PaddingValues(horizontal = 0.dp)) {
                            Text("Descargar ${file.name}", fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeliveriesCard(
    pending: List<AcademicTask>,
    pendingKnown: Boolean,
    tasksPartial: Boolean,
    canPrepareAssignment: Boolean,
    onPrepareAssignment: (AcademicTask) -> Unit,
    now: Long,
    modifier: Modifier,
) {
    val palette = LocalGlassPalette.current
    val dated = pending.filter { it.dueAtEpochSeconds != null }
    DesktopCard(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DesktopSectionTitle("Próximas entregas")
            Spacer(Modifier.weight(1f))
            if (dated.isNotEmpty()) {
                DesktopBadge(if (dated.size == 1) "1 pendiente" else "${dated.size} pendientes",
                    color = palette.accent)
            }
        }
        Spacer(Modifier.height(10.dp))
        when {
            !pendingKnown && tasksPartial -> DesktopEmpty("No se pudieron confirmar las entregas pendientes.")
            !pendingKnown -> DesktopEmpty("El estado de las entregas no está disponible.")
            pending.isEmpty() -> DesktopEmpty("No hay entregas pendientes con fecha.")
            dated.isEmpty() -> DesktopEmpty("Las tareas pendientes no tienen fecha publicada.")
            else -> dated.take(4).forEachIndexed { index, task ->
                if (index > 0) Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(DeskIconKind.SEND, palette.accent, 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(task.name, color = palette.strong, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            task.dueAtEpochSeconds?.let { dueLine(it) } ?: "Sin fecha de entrega",
                            color = palette.faint, fontSize = 10.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (canPrepareAssignment) {
                            TextButton(onClick = { onPrepareAssignment(task) },
                                contentPadding = PaddingValues(0.dp), modifier = Modifier.height(24.dp)) {
                                Text("Preparar entrega", fontSize = 10.sp)
                            }
                        }
                    }
                    task.dueAtEpochSeconds?.let { due ->
                        DesktopBadge(deadlineChip(due, now), color = if (due < now) palette.warning else CautionAmber)
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentNoticesCard(
    tasks: List<AcademicTask>?,
    course: CourseSummary,
    tasksPartial: Boolean,
    now: Long,
    modifier: Modifier,
) {
    val palette = LocalGlassPalette.current
    val recent = remember(tasks) {
        tasks.orEmpty().sortedByDescending { it.opensAtEpochSeconds ?: it.dueAtEpochSeconds ?: Long.MIN_VALUE }.take(3)
    }
    DesktopCard(modifier) {
        DesktopSectionTitle("Avisos recientes")
        Spacer(Modifier.height(10.dp))
        when {
            tasks == null -> DesktopEmpty("Las tareas y avisos del curso no están disponibles.")
            tasksPartial && tasks.isEmpty() -> DesktopEmpty("No se pudieron confirmar los avisos del curso.")
            recent.isEmpty() -> DesktopEmpty("No hay tareas ni avisos registrados en este curso.")
            else -> recent.forEachIndexed { index, task ->
                if (index > 0) Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(DeskIconKind.BELL, if (task.pending == true) palette.accent else palette.info, 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(task.name, color = palette.strong, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${courseDisplayName(course.name)} · " + (task.dueAtEpochSeconds?.let { dueLine(it) }
                                ?: "Sin fecha"),
                            color = palette.faint, fontSize = 10.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    task.dueAtEpochSeconds?.let { due ->
                        DesktopBadge(deadlineChip(due, now), color = palette.accent)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            if (tasksPartial) "Intranet no publica avisos del docente: se listan las tareas disponibles (la lista puede estar incompleta)."
            else "Intranet no publica avisos del docente: aquí se listan las tareas del curso.",
            color = palette.faint, fontSize = 10.sp, lineHeight = 14.sp,
        )
    }
}

/* ------------------------------------------------------------------ apoyo */

@Composable
private fun IconTile(kind: DeskIconKind, tint: Color, size: Dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        DeskIcon(kind, Modifier.size(size * 0.48f), color = tint)
    }
}

private fun absences(attendance: CourseAttendance): Int = (attendance.dictated - attendance.attended).coerceAtLeast(0)

private fun absencesLabel(count: Int): String = if (count == 1) "1 falta" else "$count faltas"

private fun attendanceColor(percentage: Double): Color = when {
    percentage >= 80.0 -> ApprovedGreen
    percentage >= 70.0 -> CautionAmber
    else -> Color(0xFFC0392B)
}

private fun attendanceState(percentage: Double): String = when {
    percentage >= 80.0 -> "En regla"
    percentage >= 70.0 -> "Cerca del límite"
    else -> "En riesgo"
}

private fun dueDateLine(due: Long): String {
    val local = (Instant.fromEpochSeconds(due) - 5.hours).toString().take(16).replace('T', ' ')
    val date = institutionDateLabel(institutionDate(due)).replaceFirstChar { it.lowercase() }
    return "$date · ${local.takeLast(5)}"
}

private fun dueLine(due: Long): String = "Vence ${dueDateLine(due)}"

private fun deadlineChip(due: Long, now: Long): String {
    if (due < now) return "Vencida"
    val text = deadlineText(due, now)
    return when (text) {
        "Hoy", "Mañana" -> text
        else -> "En ${text.lowercase()}"
    }
}
