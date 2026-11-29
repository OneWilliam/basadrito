package org.basadrito.app.feature.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.basadrito.app.designsystem.*
import org.basadrito.app.domain.academic.AcademicClass
import org.basadrito.app.domain.academic.AcademicFeed
import org.basadrito.app.domain.academic.AcademicTask
import org.basadrito.app.domain.academic.CourseGradeDetail
import org.basadrito.app.domain.academic.CourseGradeUnit
import org.basadrito.app.domain.academic.CreditProgress
import org.basadrito.app.domain.academic.matchesAcademicCourse
import org.basadrito.app.domain.calendar.CalendarMonth
import org.basadrito.app.domain.calendar.institutionDate
import org.basadrito.app.domain.calendar.institutionTime
import org.basadrito.app.domain.courses.CourseSummary
import kotlin.math.roundToInt
import kotlin.time.Instant

private val focusSolid = Color(0xFF2E3A9E)
private val numericSuffix = Regex("([IVX]+|\\d+)")
private val courseStopWords = setOf("de", "del", "la", "las", "el", "los", "y", "e", "en", "para")

/**
 * Home de escritorio del diseño "03 - Home v2". Reproduce el dashboard en tres
 * bloques: avance y semana, notas por unidad y promedio, clases y pendientes.
 * Todos los valores salen de [feed], los cursos y las notas; los datos ausentes
 * se muestran como "—" o con un estado vacío explícito.
 */
@Composable
internal fun HomeDesktop(
    modifier: Modifier = Modifier,
    name: String,
    feed: AcademicFeed,
    courses: List<CourseSummary>,
    grades: Result<List<CourseGradeDetail>>?,
    now: Instant,
    onCourses: () -> Unit,
    onCalendar: () -> Unit,
    onRefresh: () -> Unit,
    canRefresh: Boolean,
) {
    val palette = LocalGlassPalette.current
    val date = remember(now) { institutionDate(now.epochSeconds) }
    val week = remember(courses, now) { academicWeek(courses, now.epochSeconds) }
    val period = remember(courses) { courses.mapNotNull(::coursePeriod).distinct().singleOrNull() }
    val gradeList = grades?.getOrNull().orEmpty()
    val average = remember(gradeList) { weightedAverage(gradeList) }
    val performance = remember(gradeList) { unitPerformance(gradeList) }
    val chartData = remember(performance) { performance.filter { it.u1 != null || it.u2 != null } }
    val unitDetail = remember(gradeList) { gradeList.firstOrNull(::hasBothUnits) }
    val unitOneAverage = remember(gradeList) { unitWeightedAverage(gradeList, 0) }
    val delta = average.value?.let { total -> unitOneAverage?.let { total - it } }
    val todayClasses = remember(courses, feed.snapshot.classes, date) {
        classesForDate(feed.snapshot.classes, courses, date)
    }
    val focusClass = remember(todayClasses, now) {
        todayClasses.firstOrNull { isCurrentOrUpcoming(it, now) } ?: todayClasses.lastOrNull()
    }
    val attendanceRows = feed.snapshot.attendance
    val attendance = remember(attendanceRows) { attendanceSummaries(attendanceRows, limit = 5) }
    val globalAttendance = remember(attendanceRows) { globalAttendance(attendanceRows) }
    val pending = remember(feed.snapshot.tasks) {
        feed.snapshot.tasks?.filter { it.pending == true }?.sortedBy { it.dueAtEpochSeconds ?: Long.MAX_VALUE }
    }

    val weekLabel = week?.let { "Semana ${it.first} de ${it.second}" } ?: "Semana —"
    val semesterLabel = period?.let { "Semestre $it" } ?: "Semestre —"
    val subtitle = "${institutionDateLabel(date)} · $weekLabel · $semesterLabel"
    val greeting = when (institutionTime(now.epochSeconds).take(2).toIntOrNull() ?: 9) {
        in 5..11 -> "Buenos días"
        in 12..18 -> "Buenas tardes"
        else -> "Buenas noches"
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {

        // ── Cabecera con saludo + CTA asistente ──────────────────────────────
        HomeHeader(
            greeting = greeting,
            name = name,
            subtitle = subtitle,
            palette = palette,
        )

        Spacer(Modifier.height(16.dp))

        // ── Fila 1: KPIs (4 tarjetas compactas) ─────────────────────────────
        KpiStrip(
            credits = feed.snapshot.credits,
            week = week,
            average = average.value,
            pendingCount = pending?.size,
            pendingPartial = feed.tasksPartial || feed.hasUnknownTaskStatus,
            tasksKnown = feed.snapshot.tasks != null,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(16.dp))

        // ── Fila 2: gráfico notas + columna derecha ──────────────────────────
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            // Columna izquierda: notas, unidades (dos tarjetas compactas) y asistencia
            Column(Modifier.weight(1.6f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                GradesCard(
                    grades = grades,
                    points = chartData,
                    period = period,
                    modifier = Modifier.fillMaxWidth().height(250.dp),
                )
                Row(
                    Modifier.fillMaxWidth().height(132.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    UnitCard(
                        title = "Nota de Unidad 1",
                        value = unitDetail?.units?.getOrNull(0)?.let { gradeValue(it.total) },
                        unit = unitDetail?.units?.getOrNull(0),
                        course = unitDetail?.courseName,
                        closed = true,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    UnitCard(
                        title = "Nota de Unidad 2",
                        value = unitDetail?.units?.getOrNull(1)?.let { gradeValue(it.total) },
                        unit = unitDetail?.units?.getOrNull(1),
                        course = unitDetail?.courseName,
                        closed = false,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
                Row(
                    Modifier.fillMaxWidth().height(190.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    AverageCard(
                        average = average.value,
                        unitOneAverage = unitOneAverage,
                        delta = delta,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    AttendanceCard(
                        rows = attendance,
                        global = globalAttendance,
                        hasData = attendanceRows != null,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }

            // Columna derecha: clases hoy + pendientes
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                TodayClassesCard(
                    date = date,
                    period = period,
                    classes = todayClasses,
                    hasSchedule = feed.snapshot.classes != null,
                    focus = focusClass,
                    now = now,
                    modifier = Modifier.fillMaxWidth().height(286.dp),
                )
                PendingCard(
                    tasks = pending,
                    tasksKnown = feed.snapshot.tasks != null,
                    partial = feed.tasksPartial || feed.hasUnknownTaskStatus,
                    courses = courses,
                    classRow = focusClass,
                    now = now,
                    onCalendar = onCalendar,
                    modifier = Modifier.fillMaxWidth().height(336.dp),
                )
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

/* ───────────────────────────── Cabecera + asistente ─────────────────────────── */

@Composable
private fun HomeHeader(
    greeting: String,
    name: String,
    subtitle: String,
    palette: GlassPalette,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "$greeting, $name",
                color = palette.strong,
                fontSize = 26.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                subtitle,
                color = palette.muted,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AssistantCta(
            palette = palette,
            modifier = Modifier.weight(1.1f),
        )
    }
}

/* ───────────────────────────── CTA del asistente ────────────────────────────── */

@Composable
private fun AssistantCta(
    palette: GlassPalette,
    modifier: Modifier = Modifier,
) {
    DesktopCard(modifier.height(68.dp), padding = 0.dp) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(palette.accent.copy(alpha = 0.85f), palette.accent.copy(alpha = 0.30f)),
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                DeskIcon(DeskIconKind.SPARKLES, Modifier.size(20.dp), Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "¿En qué puedo ayudarte?",
                    color = palette.strong,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    "Pregunta sobre notas, horarios o tareas",
                    color = palette.muted,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            GlassPill(
                height = 28.dp,
                color = palette.accent,
                borderColor = Color.Transparent,
            ) {
                Text(
                    "Preguntar",
                    color = Color.White,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

/* ─────────────────────────── KPI strip (3 chips) ───────────────────────────── */

@Composable
private fun KpiStrip(
    credits: CreditProgress?,
    week: Pair<Int, Int>?,
    average: Double?,
    pendingCount: Int?,
    pendingPartial: Boolean,
    tasksKnown: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    Row(modifier.height(88.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {

        KpiChip(
            label = "Avance curricular",
            modifier = Modifier.weight(1f).fillMaxHeight(),
        ) {
            Text(
                credits?.let { "${it.approved} / ${it.total}" } ?: "—",
                color = palette.strong,
                fontSize = 20.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                credits?.fraction?.let { "${decimalDot(it * 100, 1)} % aprobado" } ?: "Sin datos",
                color = palette.muted,
                fontSize = 9.5.sp,
                lineHeight = 12.sp,
                maxLines = 1,
            )
        }

        KpiChip(
            label = "Semana académica",
            modifier = Modifier.weight(1f).fillMaxHeight(),
        ) {
            Text(
                week?.let { "Semana ${it.first}" } ?: "Por confirmar",
                color = palette.strong,
                fontSize = 20.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                week?.let { "${(it.first * 100.0 / it.second).roundToInt()} % del semestre" } ?: "Sin fechas",
                color = palette.muted,
                fontSize = 9.5.sp,
                lineHeight = 12.sp,
                maxLines = 1,
            )
        }

        KpiChip(
            label = "Promedio",
            modifier = Modifier.weight(1f).fillMaxHeight(),
        ) {
            Text(
                average?.let { decimalDot(it, 2) } ?: "—",
                color = palette.strong,
                fontSize = 20.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                if (average != null) "sobre 20" else "Sin notas",
                color = palette.muted,
                fontSize = 9.5.sp,
                lineHeight = 12.sp,
                maxLines = 1,
            )
        }

        KpiChip(
            label = "Pendientes",
            modifier = Modifier.weight(1f).fillMaxHeight(),
            accent = if (tasksKnown && (pendingCount ?: 0) > 0) palette.accent else null,
        ) {
            Text(
                when {
                    !tasksKnown -> "—"
                    pendingCount == null -> "—"
                    else -> "$pendingCount${if (pendingPartial) "+" else ""}"
                },
                color = if (tasksKnown && (pendingCount ?: 0) > 0) palette.accent else palette.strong,
                fontSize = 20.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                if (!tasksKnown) "Sin datos aún"
                else if ((pendingCount ?: 0) == 0) "Todo al día"
                else "por entregar",
                color = palette.muted,
                fontSize = 9.5.sp,
                lineHeight = 12.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun KpiChip(
    label: String,
    modifier: Modifier = Modifier,
    accent: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalGlassPalette.current
    DesktopCard(modifier, padding = 0.dp) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (accent != null) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(accent))
                }
                Text(
                    label,
                    color = palette.faint,
                    fontSize = 9.5.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
        }
    }
}

/* ----------------------------- Cabecera superior ----------------------------- */

@Composable
internal fun CreditCard(credits: CreditProgress?, modifier: Modifier = Modifier) {
    val palette = LocalGlassPalette.current
    DesktopCard(modifier, padding = 16.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Avance curricular", color = palette.strong, fontSize = 13.sp, lineHeight = 17.sp,
                fontWeight = FontWeight.Bold, maxLines = 1)
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.semantics { contentDescription = "Ver malla, disponible próximamente" },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("Ver malla", color = palette.faint, fontSize = 10.sp, lineHeight = 13.sp)
                DeskIcon(DeskIconKind.ARROW_RIGHT, Modifier.size(11.dp), palette.faint)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(
                credits?.fraction,
                Modifier.size(98.dp),
                description = if (credits != null) {
                    val pct = decimalDot(credits.fraction * 100, 2)
                    "Avance curricular: $pct% completado, ${wholeText(credits.approved)} de ${wholeText(credits.total)} créditos aprobados"
                } else "Avance curricular sin datos",
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    credits?.let { "${wholeText(it.approved)} / ${wholeText(it.total)}" } ?: "— / —",
                    color = palette.strong, fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    if (credits != null) "créditos aprobados" else "Créditos sin datos",
                    color = palette.faint, fontSize = 9.5.sp, lineHeight = 12.sp, maxLines = 1,
                )
                Spacer(Modifier.height(7.dp))
                LegendItem(palette.accent, "Aprobados", credits?.let { wholeText(it.approved) } ?: "—")
                LegendItem(palette.indigo, "En curso", "—")
                LegendItem(palette.track, "Pendientes", credits?.let { wholeText(it.total - it.approved) } ?: "—")
            }
        }
    }
}



@Composable
internal fun WeekCard(week: Pair<Int, Int>?, period: String?, modifier: Modifier = Modifier) {
    val palette = LocalGlassPalette.current
    DesktopCard(modifier, padding = 16.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Semana académica", color = palette.strong, fontSize = 13.sp, lineHeight = 17.sp,
                fontWeight = FontWeight.Bold, maxLines = 1)
            Spacer(Modifier.weight(1f))
            week?.let {
                val remaining = (it.second - it.first).coerceAtLeast(0)
                GlassPill(height = 21.dp, color = palette.accentSoft, borderColor = Color.Transparent) {
                    Text(
                        if (remaining == 1) "Falta 1 semana" else "Faltan $remaining semanas",
                        color = palette.accent, fontSize = 8.5.sp, lineHeight = 11.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                week?.let { "Semana ${it.first}" } ?: "Semana —",
                color = palette.strong, fontSize = 23.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                week?.let { "de ${it.second} · ${(it.first * 100.0 / it.second).roundToInt()} % del semestre" }
                    ?: (period?.let { "Calendario del $it sin fechas" } ?: "Calendario sin datos"),
                color = palette.muted, fontSize = 9.5.sp, lineHeight = 12.sp, maxLines = 1,
                modifier = Modifier.padding(bottom = 3.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        if (week == null) {
            Box(Modifier.fillMaxWidth().height(62.dp), contentAlignment = Alignment.CenterStart) {
                DesktopEmpty("Las fechas del período aún no están confirmadas.")
            }
        } else {
            WeekBars(week.first, week.second)
            Spacer(Modifier.height(4.dp))
            UnitWeekLabels(week.second)
        }
    }
}

@Composable
internal fun WeekBars(current: Int, total: Int) {
    val palette = LocalGlassPalette.current
    Row(
        Modifier.fillMaxWidth().height(46.dp)
            .semantics { contentDescription = "Semana $current de $total del semestre" },
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        repeat(total.coerceIn(1, 30)) { index ->
            val number = index + 1
            val active = number == current
            val past = number < current
            Box(
                Modifier.weight(1f)
                    .height(if (active) 46.dp else if (past) 32.dp else 28.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(
                        when {
                            active -> palette.accent
                            past -> palette.info.copy(alpha = 0.85f)
                            else -> palette.track
                        },
                    ),
            )
        }
    }
}

@Composable
internal fun UnitWeekLabels(total: Int) {
    val palette = LocalGlassPalette.current
    val firstUnitEnd = total / 2
    Row(Modifier.fillMaxWidth()) {
        Text(
            "UNIDAD 1 · sem. 1–$firstUnitEnd",
            Modifier.weight(firstUnitEnd.toFloat().coerceAtLeast(1f)),
            color = palette.faint, fontSize = 8.sp, lineHeight = 11.sp, maxLines = 1,
        )
        Text(
            "UNIDAD 2 · sem. ${firstUnitEnd + 1}–$total",
            Modifier.weight((total - firstUnitEnd).toFloat().coerceAtLeast(1f)),
            color = palette.faint, fontSize = 8.sp, lineHeight = 11.sp, maxLines = 1,
        )
    }
}

/* ------------------------------- Notas por curso ------------------------------ */

@Composable
internal fun GradesCard(
    grades: Result<List<CourseGradeDetail>>?,
    points: List<UnitPerformance>,
    period: String?,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    DesktopCard(modifier, padding = 18.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text("Notas por curso", color = palette.strong, fontSize = 14.sp, lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1)
                Text("Nota de Unidad 1 y Unidad 2 en cada curso", color = palette.faint, fontSize = 9.5.sp,
                    lineHeight = 12.sp, maxLines = 1)
            }
            GlassPill(height = 21.dp, color = palette.accentSoft, borderColor = Color.Transparent) {
                Text("Unidad 2 en curso", color = palette.accent, fontSize = 8.5.sp, lineHeight = 11.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            DesktopLegendDot(palette.accent, "Unidad 1")
            DesktopLegendDot(palette.info, "Unidad 2")
            if (period != null) {
                Spacer(Modifier.weight(1f))
                Text("Semestre $period", color = palette.faint, fontSize = 8.sp, maxLines = 1)
            }
        }
        Spacer(Modifier.height(6.dp))
        when {
            points.isNotEmpty() -> UnitLineChart(points, Modifier.fillMaxWidth().weight(1f))
            grades == null -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.CenterStart) {
                DesktopEmpty("Consultando notas del período…")
            }
            grades.isFailure -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.CenterStart) {
                DesktopEmpty("No se pudieron cargar las notas de este período.")
            }
            else -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.CenterStart) {
                DesktopEmpty("Sin notas por unidad para este período.")
            }
        }
    }
}

@Composable
internal fun UnitLineChart(points: List<UnitPerformance>, modifier: Modifier = Modifier) {
    val palette = LocalGlassPalette.current
    val firstColor = palette.accent
    val secondColor = palette.info
    val ringColor = palette.base
    val description = remember(points) {
        points.joinToString("; ") { item ->
            "${compactCourseLabel(item.course)}: Unidad 1 " +
                (item.u1?.let { decimalDot(it, 1) } ?: "sin nota") +
                ", Unidad 2 " + (item.u2?.let { decimalDot(it, 1) } ?: "sin nota")
        }
    }
    Column(
        modifier.semantics { contentDescription = "Gráfico de notas por curso. $description" },
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val labelInset = 22.dp
            val topInset = 15.dp
            val bottomInset = 15.dp
            val plotWidth = maxWidth - labelInset
            val plotHeight = maxHeight - topInset - bottomInset
            val xOf: (Int) -> Dp = { index ->
                labelInset + plotWidth * ((index + 0.5f) / points.size)
            }
            val yOf: (Double) -> Dp = { value ->
                val fraction = ((value.coerceIn(10.0, 20.0) - 10.0) / 10.0).toFloat()
                topInset + plotHeight * (1f - fraction)
            }

            Canvas(Modifier.matchParentSize()) {
                val left = labelInset.toPx()
                val right = size.width
                val top = topInset.toPx()
                val baseline = top + plotHeight.toPx()
                for (index in 0..5) {
                    val y = top + (baseline - top) * (1f - (index / 5f))
                    drawLine(palette.track.copy(alpha = 0.55f), Offset(left, y), Offset(right, y), 1.dp.toPx())
                }
                drawLine(palette.track.copy(alpha = 0.30f), Offset(left, top), Offset(left, baseline), 1.dp.toPx())
                val threshold = top + (baseline - top) * 0.95f
                drawLine(
                    color = palette.warning.copy(alpha = 0.65f),
                    start = Offset(left, threshold),
                    end = Offset(right, threshold),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(
                        floatArrayOf(4.dp.toPx(), 4.dp.toPx()),
                    ),
                )
                drawUnitSeries(
                    points = points,
                    color = firstColor,
                    ringColor = ringColor,
                    pick = { it.u1 },
                    x = { index -> left + (xOf(index) - labelInset).toPx() },
                    y = { value -> top + (baseline - top) * (1f - ((value.coerceIn(10.0, 20.0) - 10.0) / 10.0).toFloat()) },
                    baseline = baseline,
                )
                drawUnitSeries(
                    points = points,
                    color = secondColor,
                    ringColor = ringColor,
                    pick = { it.u2 },
                    x = { index -> left + (xOf(index) - labelInset).toPx() },
                    y = { value -> top + (baseline - top) * (1f - ((value.coerceIn(10.0, 20.0) - 10.0) / 10.0).toFloat()) },
                    baseline = baseline,
                )
            }

            for (index in 0..5) {
                val value = 20.0 - index * 2
                Text(
                    value.toInt().toString(),
                    Modifier.offset(y = yOf(value) - 5.dp).width(labelInset - 4.dp),
                    color = palette.faint, fontSize = 8.5.sp, lineHeight = 10.sp, textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }

            points.forEachIndexed { index, item ->
                val center = xOf(index)
                item.u1?.let { value ->
                    Text(
                        decimalDot(value, 1),
                        Modifier.offset(x = center - 14.dp, y = yOf(value) - 15.dp).width(28.dp),
                        color = firstColor, fontSize = 8.5.sp, lineHeight = 10.sp, fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center, maxLines = 1,
                    )
                }
                item.u2?.let { value ->
                    Text(
                        decimalDot(value, 1),
                        Modifier.offset(x = center - 14.dp, y = yOf(value) + 5.dp).width(28.dp),
                        color = secondColor, fontSize = 8.5.sp, lineHeight = 10.sp, fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center, maxLines = 1,
                    )
                }
            }

            Text(
                "Aprueba desde 10.5",
                Modifier.offset(x = labelInset + plotWidth - 96.dp, y = yOf(10.5) - 12.dp).width(96.dp),
                color = palette.warning, fontSize = 8.5.sp, lineHeight = 10.sp, textAlign = TextAlign.End, maxLines = 1,
            )
        }
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(22.dp))
            points.forEach { item ->
                Text(
                    compactCourseLabel(item.course),
                    Modifier.weight(1f),
                    color = palette.faint, fontSize = 8.5.sp, lineHeight = 11.sp,
                    textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun DrawScope.drawUnitSeries(
    points: List<UnitPerformance>,
    color: Color,
    ringColor: Color,
    pick: (UnitPerformance) -> Double?,
    x: (Int) -> Float,
    y: (Double) -> Float,
    baseline: Float,
) {
    val stroke = 1.8.dp.toPx()
    var segment = mutableListOf<Offset>()
    fun flush() {
        if (segment.size >= 2) {
            val line = Path().apply {
                moveTo(segment.first().x, segment.first().y)
                segment.drop(1).forEach { lineTo(it.x, it.y) }
            }
            val area = Path().apply {
                moveTo(segment.first().x, baseline)
                lineTo(segment.first().x, segment.first().y)
                segment.drop(1).forEach { lineTo(it.x, it.y) }
                lineTo(segment.last().x, baseline)
                close()
            }
            drawPath(
                path = area,
                brush = Brush.verticalGradient(
                    colors = listOf(color.copy(alpha = 0.20f), color.copy(alpha = 0f)),
                    startY = 0f,
                    endY = baseline,
                ),
            )
            drawPath(path = line, color = color, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        segment = mutableListOf()
    }
    points.forEachIndexed { index, item ->
        val value = pick(item)
        if (value == null) {
            flush()
        } else {
            segment += Offset(x(index), y(value))
        }
    }
    flush()
    points.forEachIndexed { index, item ->
        val value = pick(item) ?: return@forEachIndexed
        val center = Offset(x(index), y(value))
        drawCircle(ringColor, 4.dp.toPx(), center)
        drawCircle(color, 2.8.dp.toPx(), center)
    }
}

@Composable
internal fun UnitCard(
    title: String,
    value: Double?,
    unit: CourseGradeUnit?,
    course: String?,
    closed: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    DesktopCard(modifier, padding = 16.dp) {
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = palette.muted, fontSize = 10.sp, lineHeight = 13.sp, maxLines = 1)
                Text(
                    value?.let { decimalDot(it, 1) } ?: "—",
                    color = palette.strong, fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                UnitStatusChip(closed = closed, available = value != null)
                if (course != null) {
                    Text(
                        compactCourseLabel(course),
                        color = palette.faint, fontSize = 8.sp, lineHeight = 11.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (unit != null) {
                Spacer(Modifier.width(8.dp))
                UnitBars(unit, Modifier.width(82.dp).fillMaxHeight())
            }
        }
    }
}

@Composable
internal fun UnitStatusChip(closed: Boolean, available: Boolean) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.clip(shape).background(palette.card)
            .border(BorderStroke(1.dp, palette.cardBorder), shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when {
            !available -> Box(Modifier.size(5.dp).clip(CircleShape).background(palette.faint))
            closed -> DeskIcon(DeskIconKind.CHECK_CIRCLE, Modifier.size(9.dp), palette.info, "Unidad cerrada")
            else -> Box(Modifier.size(5.dp).clip(CircleShape).background(palette.warning))
        }
        Text(
            when {
                !available -> "Sin notas"
                closed -> "Cerrada"
                else -> "En curso · parcial"
            },
            color = if (available) palette.muted else palette.faint,
            fontSize = 8.5.sp, lineHeight = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1,
        )
    }
}

@Composable
internal fun UnitBars(unit: CourseGradeUnit, modifier: Modifier = Modifier) {
    val palette = LocalGlassPalette.current
    val colors = listOf(palette.accent, palette.info, palette.indigo)
    val parts = listOf(
        "EC" to unit.ecPercent,
        "ED" to unit.edPercent,
        "EP" to unit.epPercent,
    )
    Column(modifier.semantics {
        contentDescription = "Desglose: EC ${unit.ecPercent} %, ED ${unit.edPercent} %, EP ${unit.epPercent} %"
    }) {
        Row(
            Modifier.fillMaxWidth().weight(1f),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            parts.forEachIndexed { index, (_, percent) ->
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
                    Box(
                        Modifier.fillMaxWidth()
                            .height((4 + 30 * (percent.coerceIn(0, 100) / 100f)).dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors[index]),
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "$percent%",
                        color = palette.faint, fontSize = 7.5.sp, lineHeight = 9.sp, textAlign = TextAlign.Center,
                        maxLines = 1, modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            parts.forEachIndexed { index, (label, _) ->
                Text(
                    label,
                    Modifier.weight(1f),
                    color = colors[index], fontSize = 7.5.sp, lineHeight = 9.sp,
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/* ------------------------------- Promedio y asistencia ------------------------ */

@Composable
internal fun AverageCard(
    average: Double?,
    unitOneAverage: Double?,
    delta: Double?,
    modifier: Modifier = Modifier,
) {
    val onCard = Color.White
    DesktopAccentCard(modifier) {
        Text("Promedio ponderado del semestre", color = onCard.copy(alpha = 0.82f), fontSize = 10.5.sp,
            lineHeight = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                average?.let { decimalDot(it, 2) } ?: "—",
                color = onCard, fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            )
            Spacer(Modifier.width(6.dp))
            Text("/ 20", color = onCard.copy(alpha = 0.65f), fontSize = 11.sp, lineHeight = 14.sp,
                modifier = Modifier.padding(bottom = 6.dp))
        }
        if (delta != null) {
            Spacer(Modifier.height(4.dp))
            GlassPill(height = 22.dp, color = Color.White.copy(alpha = 0.18f), borderColor = Color.Transparent) {
                DeskIcon(DeskIconKind.TREND, Modifier.size(10.dp), onCard)
                Spacer(Modifier.width(5.dp))
                Text(
                    "${signedDecimal(delta, 2)} vs. Unidad 1",
                    color = onCard, fontSize = 9.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        if (delta != null && average != null && unitOneAverage != null) {
            AverageSparkline(
                from = unitOneAverage,
                to = average,
                modifier = Modifier.fillMaxWidth().height(46.dp)
                    .semantics {
                        contentDescription = "Evolución del promedio: ${decimalDot(unitOneAverage, 2)} en Unidad 1, " +
                            "${decimalDot(average, 2)} en el semestre"
                    },
            )
            Row(Modifier.fillMaxWidth()) {
                Text("Sem. I", color = onCard.copy(alpha = 0.68f), fontSize = 8.sp, lineHeight = 10.sp)
                Spacer(Modifier.weight(1f))
                Text("Sem. II", color = onCard.copy(alpha = 0.68f), fontSize = 8.sp, lineHeight = 10.sp)
            }
        } else {
            Text(
                if (average == null) "Promedio sin calificaciones finales." else "Sin comparación por unidad.",
                color = onCard.copy(alpha = 0.62f), fontSize = 8.5.sp, lineHeight = 11.sp,
            )
        }
    }
}

@Composable
internal fun AverageSparkline(from: Double, to: Double, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = 1.8.dp.toPx()
        val startY = size.height * (1f - (from / 20.0).toFloat().coerceIn(0f, 1f))
        val endY = size.height * (1f - (to / 20.0).toFloat().coerceIn(0f, 1f))
        val line = Path().apply {
            moveTo(0f, startY)
            cubicTo(size.width * 0.45f, startY, size.width * 0.55f, endY, size.width, endY)
        }
        val area = Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, startY)
            cubicTo(size.width * 0.45f, startY, size.width * 0.55f, endY, size.width, endY)
            lineTo(size.width, size.height)
            close()
        }
        drawPath(
            path = area,
            brush = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.02f)),
                startY = 0f,
                endY = size.height,
            ),
        )
        drawPath(path = line, color = Color.White.copy(alpha = 0.9f),
            style = Stroke(stroke, cap = StrokeCap.Round))
        drawCircle(Color.White, 4.dp.toPx(), Offset(size.width, endY))
    }
}

@Composable
internal fun AttendanceCard(
    rows: List<AttendanceSummary>,
    global: Double?,
    hasData: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    DesktopCard(modifier, padding = 18.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Asistencia por curso", color = palette.strong, fontSize = 13.sp, lineHeight = 17.sp,
                fontWeight = FontWeight.Bold, maxLines = 1)
            Spacer(Modifier.weight(1f))
            GlassPill(height = 21.dp, color = palette.card, borderColor = palette.cardBorder) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(palette.info))
                Spacer(Modifier.width(5.dp))
                Text(
                    global?.let { "Global ${decimalDot(it, 1)} %" } ?: "Global —",
                    color = palette.muted, fontSize = 8.5.sp, lineHeight = 11.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        when {
            !hasData -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.CenterStart) {
                DesktopEmpty("Asistencias sin datos.")
            }
            rows.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.CenterStart) {
                DesktopEmpty("Sin registros de asistencia.")
            }
            else -> Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.SpaceEvenly) {
                rows.forEachIndexed { index, row ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 26.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(desktopCourseAccent(index)))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            compactCourseLabel(row.course),
                            Modifier.weight(1.05f),
                            color = palette.muted, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.weight(0.9f)) {
                            DesktopProgress(
                                fraction = ((row.percentage ?: 0.0) / 100.0).toFloat(),
                                color = desktopCourseAccent(index),
                                height = 5.dp,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            row.percentage?.let { "${decimalDot(it, 1)} %" } ?: "—",
                            Modifier.width(38.dp),
                            color = palette.strong, fontSize = 9.5.sp, lineHeight = 12.sp,
                            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, maxLines = 1,
                        )
                        Text(
                            if (row.dictated > 0) "${row.absences} faltas" else "—",
                            Modifier.width(48.dp),
                            color = palette.faint, fontSize = 9.sp, lineHeight = 11.sp,
                            textAlign = TextAlign.End, maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/* --------------------------------- Clases de hoy ------------------------------- */

@Composable
internal fun TodayClassesCard(
    date: String,
    period: String?,
    classes: List<AcademicClass>,
    hasSchedule: Boolean,
    focus: AcademicClass?,
    now: Instant,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    DesktopCard(modifier, padding = 18.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text("Clases de hoy", color = palette.strong, fontSize = 16.sp, lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1)
                Text(
                    when {
                        !hasSchedule -> "Horario sin datos"
                        classes.isEmpty() -> "${institutionDateLabel(date)} · sin clases"
                        else -> "${institutionDateLabel(date)} · ${classes.size} " +
                            (if (classes.size == 1) "clase" else "clases")
                    },
                    color = palette.muted, fontSize = 10.sp, lineHeight = 13.sp, maxLines = 1,
                )
            }
            Spacer(Modifier.width(8.dp))
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(palette.card)
                    .border(BorderStroke(1.dp, palette.cardBorder), RoundedCornerShape(50))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                DeskIcon(DeskIconKind.CLOCK, Modifier.size(10.dp), palette.muted)
                Text(
                    "Horario ${period ?: "—"}",
                    color = palette.muted, fontSize = 8.5.sp, lineHeight = 11.sp, fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        when {
            !hasSchedule -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.CenterStart) {
                DesktopEmpty("El horario se mostrará cuando Intranet lo publique.")
            }
            classes.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.CenterStart) {
                DesktopEmpty("No hay clases programadas para hoy.")
            }
            focus != null -> {
                FocusClassCard(focus, now)
                Spacer(Modifier.height(8.dp))
                Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    classes.filter { it !== focus }.take(3).forEachIndexed { index, row ->
                        ClassRow(row, index, now)
                    }
                    val hidden = classes.count { it !== focus } - 3
                    if (hidden > 0) {
                        Text(
                            "+$hidden clases más en el horario",
                            color = palette.faint, fontSize = 8.5.sp, lineHeight = 11.sp,
                            modifier = Modifier.padding(start = 13.dp, top = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun FocusClassCard(row: AcademicClass, now: Instant) {
    val status = classStatus(row, now)
    val onCard = Color.White
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(focusSolid).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(onCard.copy(alpha = 0.16f))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                DeskIcon(DeskIconKind.CLOCK, Modifier.size(10.dp), onCard)
                Text(
                    status, color = onCard, fontSize = 9.sp, lineHeight = 12.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1,
                )
            }
            Spacer(Modifier.width(9.dp))
            Text(
                if (status == "Finalizada") "Última clase" else "Próxima clase",
                color = onCard.copy(alpha = 0.72f), fontSize = 9.sp, lineHeight = 12.sp, maxLines = 1,
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            courseDisplayName(row.course),
            color = onCard, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            DeskIcon(DeskIconKind.CLOCK, Modifier.size(11.dp), onCard.copy(alpha = 0.78f))
            Spacer(Modifier.width(5.dp))
            Text(
                "${row.startTime} – ${row.endTime}",
                color = onCard.copy(alpha = 0.82f), fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1,
            )
            Spacer(Modifier.width(14.dp))
            DeskIcon(DeskIconKind.PIN, Modifier.size(11.dp), onCard.copy(alpha = 0.78f))
            Spacer(Modifier.width(5.dp))
            Text(
                row.detail.takeIf { it.isNotBlank() } ?: "Aula sin datos",
                color = onCard.copy(alpha = 0.82f), fontSize = 10.sp, lineHeight = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun ClassRow(row: AcademicClass, index: Int, now: Instant) {
    val palette = LocalGlassPalette.current
    val status = classStatus(row, now)
    Row(
        Modifier.fillMaxWidth().height(40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(3.dp).height(26.dp).clip(RoundedCornerShape(2.dp))
                .background(desktopCourseAccent(index)),
        )
        Spacer(Modifier.width(9.dp))
        Text(
            "${row.startTime} – ${row.endTime}",
            Modifier.width(84.dp),
            color = palette.muted, fontSize = 9.sp, lineHeight = 11.sp, maxLines = 1,
        )
        Column(Modifier.weight(1f)) {
            Text(
                courseDisplayName(row.course),
                color = palette.strong, fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                row.detail.takeIf { it.isNotBlank() } ?: "Aula sin datos",
                color = palette.faint, fontSize = 8.sp, lineHeight = 11.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))
        ClassStatusChip(status)
    }
}

@Composable
internal fun ClassStatusChip(status: String) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.clip(shape).background(palette.card)
            .border(BorderStroke(1.dp, palette.cardBorder), shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (status == "Finalizada") DeskIcon(DeskIconKind.CHECK_CIRCLE, Modifier.size(8.dp), palette.info)
        Text(
            status,
            color = if (status == "En curso") palette.accent else palette.muted,
            fontSize = 8.5.sp, lineHeight = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1,
        )
    }
}

/* ---------------------------------- Pendientes --------------------------------- */

@Composable
internal fun PendingCard(
    tasks: List<AcademicTask>?,
    tasksKnown: Boolean,
    partial: Boolean,
    courses: List<CourseSummary>,
    classRow: AcademicClass?,
    now: Instant,
    onCalendar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    var filter by remember { mutableStateOf("Todo") }
    val academic = filter != "Mis eventos"
    val limit = if (classRow != null) 3 else 4
    val shownTasks = if (academic) tasks?.take(limit).orEmpty() else emptyList()
    val hiddenTasks = if (academic) (tasks?.size ?: 0) - shownTasks.size else 0

    DesktopCard(modifier, padding = 18.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text("Pendientes", color = palette.strong, fontSize = 16.sp, lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1)
                Text(
                    if (partial) "Lista parcial · Moodle, Intranet y universidad"
                    else "Moodle, Intranet y universidad",
                    color = palette.muted, fontSize = 10.sp, lineHeight = 13.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            GlassPill(
                height = 21.dp,
                color = if (tasksKnown) palette.accentSoft else palette.card,
                borderColor = Color.Transparent,
            ) {
                Text(
                    tasks?.let { "${it.size}${if (partial) "+" else ""} por hacer" } ?: "Sin datos",
                    color = if (tasksKnown) palette.accent else palette.faint,
                    fontSize = 8.5.sp, lineHeight = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Todo", "Académico", "Universidad", "Mis eventos").forEach { tab ->
                val enabled = tab != "Universidad"
                DesktopPill(
                    label = tab,
                    selected = filter == tab,
                    enabled = enabled,
                    height = 25.dp,
                    onClick = if (enabled) ({ filter = tab }) else null,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        when {
            tasks == null -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopStart) {
                DesktopEmpty("Las tareas aún no están disponibles.")
            }
            !academic -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopStart) {
                DesktopEmpty("Los eventos personales se administran en el Calendario.")
            }
            shownTasks.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopStart) {
                DesktopEmpty(
                    if (partial) "No se pudo confirmar la lista completa."
                    else "No hay tareas pendientes.",
                )
            }
            else -> Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                shownTasks.forEachIndexed { index, task ->
                    PendingRow(
                        task = task,
                        course = courses.firstOrNull { it.id == task.courseId },
                        now = now,
                        accent = when {
                            task.dueAtEpochSeconds?.let { it <= now.epochSeconds } == true -> palette.warning
                            else -> desktopCourseAccent(index)
                        },
                    )
                }
                if (academic && classRow != null) {
                    ClassAgendaRow(classRow, now)
                }
                if (hiddenTasks > 0) {
                    Text(
                        "+$hiddenTasks más en el calendario",
                        color = palette.faint, fontSize = 8.5.sp, lineHeight = 11.sp,
                        modifier = Modifier.padding(start = 13.dp, top = 2.dp),
                    )
                }
            }
        }
        Row(
            Modifier
                .clickable(role = Role.Button, onClick = onCalendar)
                .semantics { contentDescription = "Ver calendario" }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Ver calendario", color = palette.muted, fontSize = 10.sp, lineHeight = 13.sp,
                fontWeight = FontWeight.Medium)
            DeskIcon(DeskIconKind.ARROW_RIGHT, Modifier.size(10.dp), palette.muted)
        }
    }
}

@Composable
internal fun PendingRow(
    task: AcademicTask,
    course: CourseSummary?,
    now: Instant,
    accent: Color,
) {
    val palette = LocalGlassPalette.current
    Row(Modifier.fillMaxWidth().heightIn(min = 42.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.width(3.dp).height(28.dp).clip(RoundedCornerShape(2.dp)).background(accent),
        )
        Spacer(Modifier.width(9.dp))
        Text(
            task.dueAtEpochSeconds?.let { shortInstitutionDate(it) } ?: "—",
            Modifier.width(46.dp),
            color = palette.muted, fontSize = 8.5.sp, lineHeight = 11.sp, maxLines = 1,
        )
        Column(Modifier.weight(1f)) {
            Text(
                task.name,
                color = palette.strong, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${course?.let { compactCourseLabel(it.name) } ?: "Aula virtual"} · ${dueLabel(task, now)}",
                color = palette.faint, fontSize = 8.5.sp, lineHeight = 11.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))
        SourceChip("Moodle")
    }
}

@Composable
internal fun ClassAgendaRow(row: AcademicClass, now: Instant) {
    val palette = LocalGlassPalette.current
    Row(Modifier.fillMaxWidth().heightIn(min = 42.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.width(3.dp).height(28.dp).clip(RoundedCornerShape(2.dp)).background(palette.info),
        )
        Spacer(Modifier.width(9.dp))
        Text(
            shortInstitutionDate(now.epochSeconds),
            Modifier.width(46.dp),
            color = palette.muted, fontSize = 8.5.sp, lineHeight = 11.sp, maxLines = 1,
        )
        Column(Modifier.weight(1f)) {
            Text(
                courseDisplayName(row.course),
                color = palette.strong, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(
                    "${row.startTime} – ${row.endTime}",
                    row.detail.takeIf { it.isNotBlank() },
                ).joinToString(" · "),
                color = palette.faint, fontSize = 8.5.sp, lineHeight = 11.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))
        SourceChip("Intranet")
    }
}

@Composable
internal fun SourceChip(label: String) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.clip(shape).background(palette.card)
            .border(BorderStroke(1.dp, palette.cardBorder), shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(label, color = palette.muted, fontSize = 8.5.sp, lineHeight = 11.sp,
            fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/* ------------------------------------ Datos ----------------------------------- */

private fun classesForDate(
    rows: List<AcademicClass>?,
    courses: List<CourseSummary>,
    date: String,
): List<AcademicClass> = rows.orEmpty()
    .filter { row -> row.startIso.take(10) == date }
    .filter { row -> courses.count { matchesAcademicCourse(it, row.course) } == 1 }
    .sortedWith(compareBy({ it.startTime }, { it.endTime }))

private fun hasBothUnits(detail: CourseGradeDetail): Boolean =
    gradeValue(detail.units.getOrNull(0)?.total) != null && gradeValue(detail.units.getOrNull(1)?.total) != null

private fun isCurrentOrUpcoming(row: AcademicClass, now: Instant): Boolean =
    civilClassInstant(row.endIso)?.let { it > now } ?: true

private fun classStatus(row: AcademicClass, now: Instant): String {
    val start = civilClassInstant(row.startIso) ?: return "Clase"
    val end = civilClassInstant(row.endIso) ?: return "Clase"
    val seconds = start.epochSeconds - now.epochSeconds
    return when {
        end <= now -> "Finalizada"
        start <= now -> "En curso"
        seconds < 60 -> "Ahora"
        seconds < 3_600 -> "En ${(seconds + 59) / 60} min"
        seconds < 86_400 -> "En ${(seconds + 3_599) / 3_600} h"
        else -> "Clase"
    }
}

private fun unitWeightedAverage(grades: List<CourseGradeDetail>, unitIndex: Int): Double? {
    var weighted = 0.0
    var weight = 0.0
    grades.forEach { detail ->
        val value = gradeValue(detail.units.getOrNull(unitIndex)?.total) ?: return@forEach
        val credits = gradeValue(detail.credits)?.takeIf { it > 0.0 } ?: return@forEach
        weighted += value * credits
        weight += credits
    }
    return if (weight > 0.0) weighted / weight else null
}

private fun dueLabel(task: AcademicTask, now: Instant): String {
    val due = task.dueAtEpochSeconds ?: return "Sin fecha"
    return "${deadlineText(due, now.epochSeconds).lowercase()} ${institutionTime(due)}"
}

private fun shortInstitutionDate(epochSeconds: Long): String {
    val date = institutionDate(epochSeconds)
    val month = CalendarMonth.containing(date)
    val day = date.takeLast(2).toInt()
    val weekdays = listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")
    return "${weekdays[(month.mondayOffset + day - 1) % 7]} $day"
}

/** Etiqueta compacta para el eje del gráfico: "Ing. Web", "IO II", "BD 2". */
private fun compactCourseLabel(name: String): String {
    val cleaned = courseDisplayName(name)
    val words = cleaned.split(' ', '(', '-', '/').map { it.trim() }.filter { it.isNotBlank() }
    if (words.isEmpty()) return "—"
    val significant = words.filter { it.lowercase() !in courseStopWords }
    if (significant.isEmpty()) return cleaned.take(8)
    val suffix = significant.last().takeIf { numericSuffix.matches(it) }
    val main = if (suffix != null) significant.dropLast(1) else significant
    if (main.isEmpty()) return suffix ?: "—"
    if (main.size == 1) {
        val word = main.first()
        return listOfNotNull(if (word.length <= 9) word else word.take(7) + ".", suffix).joinToString(" ")
    }
    val first = main.first()
    val second = main[1]
    val head = if (second.length <= 4) "${first.take(3)}. $second" else "${first.first()}${second.first()}"
    return listOfNotNull(head, suffix).joinToString(" ")
}

/** Etiqueta corta para el eje del gráfico: primera palabra significativa. */
internal fun shortCourseLabel(name: String): String {
    val cleaned = courseDisplayName(name)
    val words = cleaned.split(' ', '(', '-').filter(String::isNotBlank)
    return when {
        words.isEmpty() -> "—"
        words.first().length >= 4 -> words.first()
        words.size > 1 -> words.take(2).joinToString(" ")
        else -> words.first()
    }
}
