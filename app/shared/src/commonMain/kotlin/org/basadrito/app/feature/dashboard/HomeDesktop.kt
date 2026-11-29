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

private val numericSuffix = Regex("([IVX]+|\\d+)")
private val courseStopWords = setOf("de", "del", "la", "las", "el", "los", "y", "e", "en", "para")

/* --------------------------- Métricas del diseño Figma --------------------------- */
/*
 * Volcado de Figma Dev Mode del nodo 1064:2420 ("03 - Home · Dark · Color vivo"),
 * lienzo 1440x1024. Las tarjetas se dibujan con posiciones absolutas sobre ese
 * lienzo; aquí se traducen a filas y columnas de Compose conservando medidas:
 *   · tarjeta exterior: radio 24, padding 23 (el contenido arranca a 23.25 px)
 *   · separación del grid: 24 px
 *   · filas del dashboard: 270 / 478 / 290 px
 *   · escala tipográfica: 40/48, 30, 28/36, 24/32, 20/28, 18/24, 16/24,
 *     14/20, 13, 12/16, 11, 10 (Inter; pesos 400/500/600/700)
 * Los textos fijan lineHeight explícito porque el estilo por defecto de Material3
 * arrastra 24 sp de interlineado a cualquier tamaño.
 */
private val dashCardRadius = 24.dp
private val dashCardPadding = 23.dp
private val dashGridGap = 24.dp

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
        DesktopPageHeader(
            title = "$greeting, $name",
            subtitle = subtitle,
            actions = {
                if (canRefresh) DesktopOutlinePill(
                    label = if (feed.isRefreshing) "Actualizando…" else "Actualizar",
                    onClick = onRefresh,
                    enabled = !feed.isRefreshing,
                    modifier = Modifier.semantics { contentDescription = "Actualizar datos académicos" },
                    leading = {
                        if (feed.isRefreshing) CircularProgressIndicator(
                            Modifier.size(14.dp), strokeWidth = 2.dp, color = palette.muted,
                        ) else DeskIcon(DeskIconKind.TREND, Modifier.size(14.dp), palette.muted)
                    },
                )
            },
        )
        Spacer(Modifier.height(22.dp))
        // Fila 1 del diseño: 437 + 436 + 360 px de ancho, 270 px de alto.
        Row(
            Modifier.fillMaxWidth().height(270.dp),
            horizontalArrangement = Arrangement.spacedBy(dashGridGap),
        ) {
            WeekCard(week, period, Modifier.weight(437f).fillMaxHeight())
            AttendanceCard(
                rows = attendance,
                global = globalAttendance,
                hasData = attendanceRows != null,
                modifier = Modifier.weight(436f).fillMaxHeight(),
            )
            RecentPeopleCard(Modifier.weight(360f).fillMaxHeight())
        }
        Spacer(Modifier.height(dashGridGap))
        // Fila 2: 895 + 360 px de ancho, 478 px de alto.
        Row(
            Modifier.fillMaxWidth().height(478.dp),
            horizontalArrangement = Arrangement.spacedBy(dashGridGap),
        ) {
            PendingCard(
                tasks = pending,
                tasksKnown = feed.snapshot.tasks != null,
                partial = feed.tasksPartial || feed.hasUnknownTaskStatus,
                courses = courses,
                classRow = focusClass,
                now = now,
                onCalendar = onCalendar,
                modifier = Modifier.weight(895f).fillMaxHeight(),
            )
            TodayClassesCard(
                date = date,
                period = period,
                classes = todayClasses,
                hasSchedule = feed.snapshot.classes != null,
                focus = focusClass,
                now = now,
                modifier = Modifier.weight(360f).fillMaxHeight(),
            )
        }
        Spacer(Modifier.height(dashGridGap))
        // Fila 3: en el diseño es una tarjeta contenedora de 1279 x 450 con
        // sub-bloques de 324 (promedio), 552 (notas) y 307 (avance).
        Row(
            Modifier.fillMaxWidth().height(290.dp),
            horizontalArrangement = Arrangement.spacedBy(dashGridGap),
        ) {
            AverageCard(
                average = average.value,
                unitOneAverage = unitOneAverage,
                delta = delta,
                modifier = Modifier.weight(324f).fillMaxHeight(),
            )
            GradesCard(
                grades = grades,
                points = chartData,
                period = period,
                modifier = Modifier.weight(552f).fillMaxHeight(),
            )
            CreditCard(feed.snapshot.credits, Modifier.weight(307f).fillMaxHeight())
        }
        Spacer(Modifier.height(dashGridGap))
    }
}

/* ------------------------------- Piezas de tarjeta ------------------------------- */

/** Pastilla del diseño: px-[10px] py-[3px], radio 999, texto 11 px Medium. */
@Composable
private fun DashChip(
    modifier: Modifier = Modifier,
    background: Color = LocalGlassPalette.current.track.copy(alpha = 0.30f),
    verticalPadding: Dp = 3.dp,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(background)
            .padding(horizontal = 10.dp, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

@Composable
private fun DashChipText(text: String, color: Color = LocalGlassPalette.current.muted) {
    Text(text, color = color, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
}

/** Título de tarjeta del diseño: Inter 20 Medium, interlineado 28. */
@Composable
private fun DashCardTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier, color = LocalGlassPalette.current.strong,
        fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

/** Subtítulo de tarjeta: Inter 12 Regular, interlineado 16. */
@Composable
private fun DashCardSubtitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier, color = LocalGlassPalette.current.muted,
        fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

/** Título de sección interna: Inter 16 SemiBold, interlineado 24. */
@Composable
private fun DashSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier, color = LocalGlassPalette.current.strong,
        fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
    )
}

/**
 * Personas recientes: el diseño de Figma la muestra con compañeros de equipo.
 * La app aún no tiene fuente de interacciones, así que se declara el vacío en
 * lugar de inventar nombres.
 */
@Composable
internal fun RecentPeopleCard(modifier: Modifier = Modifier) {
    DesktopCard(modifier, radius = dashCardRadius, padding = dashCardPadding) {
        DashCardTitle("Personas recientes")
        Spacer(Modifier.height(4.dp))
        DashCardSubtitle("Últimas interacciones de equipo")
        Spacer(Modifier.height(19.dp))
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopStart) {
            DesktopEmpty("Aún no hay interacciones de equipo registradas.")
        }
    }
}

/* ----------------------------- Cabecera superior ----------------------------- */

/** Anillo de avance del diseño: 110 px, porcentaje Inter 18 Bold y leyenda 10. */
@Composable
private fun CreditRing(fraction: Double?, modifier: Modifier = Modifier, description: String) {
    val palette = LocalGlassPalette.current
    val percent = if (fraction != null) decimalDot(fraction * 100, 2) + "%" else "—"
    Box(modifier.semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 9.dp.toPx()
            val radius = size.minDimension / 2 - stroke / 2
            drawCircle(palette.track.copy(alpha = 0.55f), radius, style = Stroke(stroke))
            if (fraction != null) {
                drawArc(
                    color = palette.accent,
                    startAngle = -90f,
                    sweepAngle = (fraction * 360).toFloat(),
                    useCenter = false,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(percent, color = palette.strong, fontSize = 18.sp, lineHeight = 22.sp,
                fontWeight = FontWeight.Bold, maxLines = 1)
            Text("completado", color = palette.faint, fontSize = 10.sp, lineHeight = 12.sp,
                fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

@Composable
internal fun CreditCard(credits: CreditProgress?, modifier: Modifier = Modifier) {
    val palette = LocalGlassPalette.current
    // Sub-bloque del diseño: 307 x 264 con padding 20 y radio 24.
    DesktopCard(modifier, radius = dashCardRadius, padding = 20.dp) {
        Row(Modifier.fillMaxWidth().height(24.dp), verticalAlignment = Alignment.CenterVertically) {
            DashSectionTitle("Avance curricular", Modifier.weight(1f))
            Row(
                Modifier.semantics { contentDescription = "Ver malla, disponible próximamente" },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("Ver malla", color = palette.muted, fontSize = 12.sp, lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1)
                DeskIcon(DeskIconKind.ARROW_RIGHT, Modifier.size(12.dp), palette.muted)
            }
        }
        Spacer(Modifier.height(32.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            CreditRing(
                credits?.fraction,
                Modifier.size(110.dp),
                description = if (credits != null) {
                    val pct = decimalDot(credits.fraction * 100, 2)
                    "Avance curricular: $pct% completado, ${wholeText(credits.approved)} de ${wholeText(credits.total)} créditos aprobados"
                } else "Avance curricular sin datos",
            )
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    credits?.let { "${wholeText(it.approved)} / ${wholeText(it.total)}" } ?: "— / —",
                    color = palette.strong, fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    if (credits != null) "créditos aprobados" else "Créditos sin datos",
                    color = palette.muted, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1,
                )
                Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CreditLegend(palette.accent, "Aprobados", credits?.let { wholeText(it.approved) } ?: "—")
                    CreditLegend(palette.info, "En curso", "—")
                    CreditLegend(palette.track, "Pendientes", credits?.let { wholeText(it.total - it.approved) } ?: "—")
                }
            }
        }
    }
}

@Composable
private fun CreditLegend(color: Color, label: String, value: String) {
    val palette = LocalGlassPalette.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text("$label $value", color = palette.muted, fontSize = 12.sp, lineHeight = 16.sp,
            fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
internal fun WeekCard(week: Pair<Int, Int>?, period: String?, modifier: Modifier = Modifier) {
    val palette = LocalGlassPalette.current
    // Tarjeta del diseño: 437 x 270, padding 23.25, cabecera de 28 px.
    DesktopCard(modifier, radius = dashCardRadius, padding = dashCardPadding) {
        Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
            DashCardTitle("Progreso del semestre", Modifier.weight(1f))
            week?.let {
                val remaining = (it.second - it.first).coerceAtLeast(0)
                DashChip(verticalPadding = 3.dp) {
                    DashChipText(if (remaining == 1) "Falta 1 semana" else "Faltan $remaining semanas")
                }
            }
        }
        Spacer(Modifier.height(26.dp))
        Row(Modifier.height(48.dp), verticalAlignment = Alignment.Bottom) {
            Text(
                week?.let { "Semana $it.first" } ?: "Semana —",
                color = palette.strong, fontSize = 40.sp, lineHeight = 48.sp, fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                week?.let { "de $it.second · ${(it.first * 100.0 / it.second).roundToInt()} % del semestre" }
                    ?: (period?.let { "Calendario del $it sin fechas" } ?: "Calendario sin datos"),
                color = palette.strong, fontSize = 14.sp, lineHeight = 20.sp, maxLines = 1,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        if (week == null) {
            Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.CenterStart) {
                DesktopEmpty("Las fechas del período aún no están confirmadas.")
            }
        } else {
            WeekBars(week.first, week.second)
            Spacer(Modifier.height(6.dp))
            UnitWeekLabels(week.second)
        }
    }
}

@Composable
internal fun WeekBars(current: Int, total: Int) {
    val palette = LocalGlassPalette.current
    // Gráfico de 66 px: barras de 30 px (la semana activa, 46), radio 8, gap 6.
    Row(
        Modifier.fillMaxWidth().height(46.dp)
            .semantics { contentDescription = "Semana $current de $total del semestre" },
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repeat(total.coerceIn(1, 30)) { index ->
            val number = index + 1
            val active = number == current
            val past = number < current
            Box(
                Modifier.weight(1f)
                    .height(if (active) 46.dp else 30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        when {
                            active -> palette.accent
                            past -> palette.info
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
            "UNIDAD 1 · sem. 1-$firstUnitEnd",
            Modifier.weight(firstUnitEnd.toFloat().coerceAtLeast(1f)),
            color = palette.muted, fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        Text(
            "UNIDAD 2 · sem. ${firstUnitEnd + 1}-$total",
            Modifier.weight((total - firstUnitEnd).toFloat().coerceAtLeast(1f)),
            color = palette.muted, fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1,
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
    // Bloque de notas del diseño: cabecera 16 + 12, leyenda y gráfico de 178 px.
    DesktopCard(modifier, radius = dashCardRadius, padding = 20.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text("Notas por curso", color = palette.strong, fontSize = 16.sp, lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1)
                DashCardSubtitle("Nota de Unidad 1 y Unidad 2 en cada curso")
            }
            Spacer(Modifier.width(12.dp))
            DashChip(verticalPadding = 4.dp) {
                DashChipText("Unidad 2 en curso")
            }
        }
        Spacer(Modifier.height(9.dp))
        Row(
            Modifier.fillMaxWidth().height(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendDot(palette.accent, "Unidad 1")
            LegendDot(palette.info, "Unidad 2")
            if (period != null) {
                Spacer(Modifier.weight(1f))
                Text("Semestre $period", color = palette.faint, fontSize = 11.sp, lineHeight = 14.sp,
                    maxLines = 1)
            }
        }
        Spacer(Modifier.height(7.dp))
        when {
            points.isNotEmpty() -> UnitLineChart(points, Modifier.fillMaxWidth().height(178.dp))
            grades == null -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopStart) {
                DesktopEmpty("Consultando notas del período…")
            }
            grades.isFailure -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopStart) {
                DesktopEmpty("No se pudieron cargar las notas de este período.")
            }
            else -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopStart) {
                DesktopEmpty("Sin notas por unidad para este período.")
            }
        }
    }
}

/** Leyenda del diseño: punto de 10 px + etiqueta Inter 12 Medium. */
@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(label, color = LocalGlassPalette.current.muted, fontSize = 12.sp, lineHeight = 16.sp,
            fontWeight = FontWeight.Medium, maxLines = 1)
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
            // Gráfico de 460 x 178: eje de 36 px, 6 px arriba, 22 px abajo.
            val labelInset = 36.dp
            val topInset = 6.dp
            val bottomInset = 22.dp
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
                    Modifier.offset(y = yOf(value) - 6.dp).width(30.dp),
                    color = palette.muted, fontSize = 11.sp, lineHeight = 13.sp, textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }

            points.forEachIndexed { index, item ->
                val center = xOf(index)
                item.u1?.let { value ->
                    Text(
                        decimalDot(value, 1),
                        Modifier.offset(x = center - 14.dp, y = yOf(value) - 18.dp).width(28.dp),
                        color = firstColor, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center, maxLines = 1,
                    )
                }
                item.u2?.let { value ->
                    Text(
                        decimalDot(value, 1),
                        Modifier.offset(x = center - 14.dp, y = yOf(value) + 5.dp).width(28.dp),
                        color = secondColor, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center, maxLines = 1,
                    )
                }
            }

            Text(
                "Aprueba desde 10.5",
                Modifier.offset(x = labelInset + plotWidth - 96.dp, y = yOf(10.5) - 14.dp).width(96.dp),
                color = palette.warning, fontSize = 10.sp, lineHeight = 12.sp, textAlign = TextAlign.End, maxLines = 1,
            )
        }
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(36.dp))
            points.forEach { item ->
                Text(
                    compactCourseLabel(item.course),
                    Modifier.weight(1f),
                    color = palette.muted, fontSize = 11.sp, lineHeight = 15.sp,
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
    val stroke = 2.dp.toPx()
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

/* ---------------------------------- Unidades ---------------------------------- */

/**
 * Fila de unidad del diseño: 604 x 66, etiqueta Inter 12 Medium a la izquierda,
 * nota 28 Bold, chip de estado y barras de 50 px de alto.
 */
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
    DesktopCard(modifier, radius = 16.dp, padding = 0.dp) {
        Row(
            Modifier.fillMaxWidth().height(66.dp).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.width(140.dp)) {
                Text(title, color = palette.muted, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1)
                if (course != null) {
                    Text(
                        compactCourseLabel(course),
                        color = palette.faint, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                value?.let { decimalDot(it, 1) } ?: "—",
                color = palette.strong, fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Spacer(Modifier.width(24.dp))
            UnitStatusChip(closed = closed, available = value != null)
            Spacer(Modifier.weight(1f))
            if (unit != null) UnitBars(unit)
        }
    }
}

@Composable
internal fun UnitStatusChip(closed: Boolean, available: Boolean) {
    val palette = LocalGlassPalette.current
    DashChip {
        when {
            !available -> Box(Modifier.size(5.dp).clip(CircleShape).background(palette.faint))
            closed -> DeskIcon(DeskIconKind.CHECK_CIRCLE, Modifier.size(11.dp), palette.muted, "Unidad cerrada")
            else -> Box(Modifier.size(8.dp).clip(CircleShape).background(palette.info))
        }
        DashChipText(
            when {
                !available -> "Sin notas"
                closed -> "Cerrada"
                else -> "En curso · parcial"
            },
        )
    }
}

/** Barras EC/ED/EP: 11 px de ancho, radio 4, alto máximo 50 (30 px = 100 %). */
@Composable
internal fun UnitBars(unit: CourseGradeUnit, modifier: Modifier = Modifier) {
    val palette = LocalGlassPalette.current
    val colors = listOf(palette.accent, palette.info, palette.indigo)
    val percents = listOf(unit.ecPercent, unit.edPercent, unit.epPercent)
    Row(
        modifier.height(50.dp).semantics {
            contentDescription = "Desglose: EC ${unit.ecPercent} %, ED ${unit.edPercent} %, EP ${unit.epPercent} %"
        },
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        percents.forEachIndexed { index, percent ->
            val fraction = percent.coerceIn(0, 100) / 100f
            Box(
                Modifier.width(11.dp)
                    .height((8 + 42 * fraction).dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors[index]),
            )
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
    // Resumen del diseño: 324 x 264, padding 19.25; título 14/20, cifra 40/48.
    DesktopAccentCard(modifier) {
        Text(
            "Promedio ponderado del semestre", color = onCard.copy(alpha = 0.82f), fontSize = 14.sp,
            lineHeight = 20.sp, fontWeight = FontWeight.Medium, maxLines = 1,
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                average?.let { decimalDot(it, 2) } ?: "—",
                color = onCard, fontSize = 40.sp, lineHeight = 48.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                "/ 20", color = onCard.copy(alpha = 0.65f), fontSize = 12.sp, lineHeight = 16.sp,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        if (delta != null) {
            DashChip(background = Color.White.copy(alpha = 0.18f), verticalPadding = 4.dp) {
                DashChipText("${signedDecimal(delta, 2)} vs. Unidad 1", onCard)
            }
        }
        Spacer(Modifier.height(20.dp))
        if (delta != null && average != null && unitOneAverage != null) {
            AverageSparkline(
                from = unitOneAverage,
                to = average,
                modifier = Modifier.fillMaxWidth().height(56.dp)
                    .semantics {
                        contentDescription = "Evolución del promedio: ${decimalDot(unitOneAverage, 2)} en Unidad 1, " +
                            "${decimalDot(average, 2)} en el semestre"
                    },
            )
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth()) {
                Text("Sem. 1", color = onCard.copy(alpha = 0.68f), fontSize = 10.sp, lineHeight = 12.sp,
                    fontWeight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                Text("Sem. 9", color = onCard.copy(alpha = 0.68f), fontSize = 10.sp, lineHeight = 12.sp,
                    fontWeight = FontWeight.Medium)
            }
        } else {
            Text(
                if (average == null) "Promedio sin calificaciones finales." else "Sin comparación por unidad.",
                color = onCard.copy(alpha = 0.62f), fontSize = 12.sp, lineHeight = 16.sp,
            )
        }
    }
}

@Composable
internal fun AverageSparkline(from: Double, to: Double, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = 2.dp.toPx()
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
    // Tarjeta del diseño: 436 x 270; filas de 28 px, barra de 96 x 8.
    DesktopCard(modifier, radius = dashCardRadius, padding = dashCardPadding) {
        Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
            DashCardTitle("Tu asistencia", Modifier.weight(1f))
            DashChip(verticalPadding = 4.dp) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(palette.info))
                DashChipText(global?.let { "Global ${decimalDot(it, 1)} %" } ?: "Global —")
            }
        }
        Spacer(Modifier.height(32.dp))
        when {
            !hasData -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopStart) {
                DesktopEmpty("Asistencias sin datos.")
            }
            rows.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopStart) {
                DesktopEmpty("Sin registros de asistencia.")
            }
            else -> Column(Modifier.fillMaxWidth().weight(1f)) {
                rows.forEachIndexed { index, row ->
                    Row(
                        Modifier.fillMaxWidth().height(28.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(desktopCourseAccent(index)))
                        Text(
                            compactCourseLabel(row.course),
                            Modifier.weight(1f),
                            color = palette.muted, fontSize = 13.sp, lineHeight = 16.sp,
                            fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        DesktopProgress(
                            fraction = ((row.percentage ?: 0.0) / 100.0).toFloat(),
                            color = desktopCourseAccent(index),
                            height = 8.dp,
                            modifier = Modifier.width(96.dp),
                        )
                        Text(
                            row.percentage?.let { "${decimalDot(it, 1)} %" } ?: "—",
                            Modifier.width(44.dp),
                            color = palette.muted, fontSize = 13.sp, lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, maxLines = 1,
                        )
                        Text(
                            if (row.dictated > 0) "${row.absences} faltas" else "—",
                            Modifier.width(44.dp),
                            color = palette.muted, fontSize = 11.sp, lineHeight = 14.sp,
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
    // Tarjeta del diseño: 360 x 478; próxima clase 312 x 122 y filas de 66 px.
    DesktopCard(modifier, radius = dashCardRadius, padding = dashCardPadding) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                DashCardTitle("Clases de hoy")
                DashCardSubtitle(
                    when {
                        !hasSchedule -> "Horario sin datos"
                        classes.isEmpty() -> "${institutionDateLabel(date)} · sin clases"
                        else -> "${institutionDateLabel(date)} · ${classes.size} " +
                            (if (classes.size == 1) "clase" else "clases")
                    },
                )
            }
            Spacer(Modifier.width(8.dp))
            DashChip(verticalPadding = 4.dp) {
                DeskIcon(DeskIconKind.CLOCK, Modifier.size(12.dp), palette.muted)
                DashChipText("Horario ${period ?: "—"}")
            }
        }
        Spacer(Modifier.height(16.dp))
        when {
            !hasSchedule -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopStart) {
                DesktopEmpty("El horario se mostrará cuando Intranet lo publique.")
            }
            classes.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopStart) {
                DesktopEmpty("No hay clases programadas para hoy.")
            }
            focus != null -> {
                FocusClassCard(focus, now)
                Spacer(Modifier.height(14.dp))
                Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    classes.filter { it !== focus }.take(3).forEachIndexed { index, row ->
                        ClassRow(row, index, now)
                    }
                }
            }
        }
    }
}

@Composable
internal fun FocusClassCard(row: AcademicClass, now: Instant) {
    val status = classStatus(row, now)
    val palette = LocalGlassPalette.current
    // Bloque "Próxima clase": 122 px, radio 20, padding 16, gap 8.
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(palette.accentSoft)
            .border(BorderStroke(1.dp, palette.cardBorder), RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DashChip(background = palette.card.copy(alpha = 0.65f), verticalPadding = 5.dp) {
                DeskIcon(DeskIconKind.CLOCK, Modifier.size(12.dp), palette.muted)
                Text(
                    status, color = palette.muted, fontSize = 12.sp, lineHeight = 15.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1,
                )
            }
            Text(
                if (status == "Finalizada") "Última clase" else "Próxima clase",
                color = palette.muted, fontSize = 12.sp, lineHeight = 15.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
        }
        Text(
            courseDisplayName(row.course),
            color = palette.strong, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DeskIcon(DeskIconKind.CLOCK, Modifier.size(14.dp), palette.muted)
                Text(
                    "${row.startTime} – ${row.endTime}",
                    color = palette.muted, fontSize = 13.sp, lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium, maxLines = 1,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DeskIcon(DeskIconKind.PIN, Modifier.size(14.dp), palette.muted)
                Text(
                    row.detail.takeIf { it.isNotBlank() } ?: "Aula sin datos",
                    color = palette.muted, fontSize = 13.sp, lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Fila de clase: 66 px de alto, radio 14, barra de 3 x 50 y textos 12/13/11. */
@Composable
internal fun ClassRow(row: AcademicClass, index: Int, now: Instant) {
    val palette = LocalGlassPalette.current
    val status = classStatus(row, now)
    Row(
        Modifier.fillMaxWidth().height(66.dp).clip(RoundedCornerShape(14.dp)).background(palette.card),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(3.dp).height(50.dp).clip(RoundedCornerShape(2.dp))
                .background(desktopCourseAccent(index)),
        )
        Column(Modifier.weight(1f).padding(start = 14.dp, top = 8.dp, bottom = 8.dp)) {
            Text(
                "${row.startTime} – ${row.endTime}",
                color = palette.muted, fontSize = 12.sp, lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
            Text(
                courseDisplayName(row.course),
                color = palette.muted, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                row.detail.takeIf { it.isNotBlank() } ?: "Aula sin datos",
                color = palette.faint, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(Modifier.padding(top = 6.dp, end = 10.dp)) { ClassStatusChip(status) }
    }
}

@Composable
internal fun ClassStatusChip(status: String) {
    val palette = LocalGlassPalette.current
    DashChip {
        if (status == "Finalizada") DeskIcon(DeskIconKind.CHECK_CIRCLE, Modifier.size(11.dp), palette.muted)
        DashChipText(status, if (status == "En curso") palette.accent else palette.muted)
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

    // Tarjeta del diseño: 895 x 478, cabecera 20/28 + 14/20, filas de 56 px.
    DesktopCard(modifier, radius = dashCardRadius, padding = dashCardPadding) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                DashCardTitle("Tu semana")
                Text(
                    if (partial) "Lista parcial · Moodle, Intranet y universidad"
                    else "Moodle, Intranet y universidad",
                    color = palette.muted, fontSize = 14.sp, lineHeight = 20.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            DashChip(verticalPadding = 4.dp) {
                DashChipText(
                    tasks?.let { "${it.size}${if (partial) "+" else ""} por hacer" } ?: "Sin datos",
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        DashSectionTitle("Mis pendientes y eventos")
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Todo", "Académico", "Universidad", "Mis eventos").forEach { tab ->
                val enabled = tab != "Universidad"
                DesktopPill(
                    label = tab,
                    selected = filter == tab,
                    enabled = enabled,
                    height = 24.dp,
                    onClick = if (enabled) ({ filter = tab }) else null,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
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
            else -> Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
            Text("Ver calendario", color = palette.muted, fontSize = 12.sp, lineHeight = 16.sp,
                fontWeight = FontWeight.Medium)
            DeskIcon(DeskIconKind.ARROW_RIGHT, Modifier.size(12.dp), palette.muted)
        }
    }
}

/** Fila de pendiente: 56 px, radio 12, padding 12 x 7, barra 4 x 30, textos 13/11. */
@Composable
internal fun PendingRow(
    task: AcademicTask,
    course: CourseSummary?,
    now: Instant,
    accent: Color,
) {
    val palette = LocalGlassPalette.current
    Row(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp))
            .background(palette.accentSoft)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.width(4.dp).height(30.dp).clip(RoundedCornerShape(2.dp)).background(accent),
        )
        Text(
            task.dueAtEpochSeconds?.let { shortInstitutionDate(it) } ?: "—",
            Modifier.width(44.dp),
            color = palette.muted, fontSize = 12.sp, lineHeight = 15.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1,
        )
        Column(Modifier.weight(1f)) {
            Text(
                task.name,
                color = palette.strong, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${course?.let { compactCourseLabel(it.name) } ?: "Aula virtual"} · ${dueLabel(task, now)}",
                color = palette.muted, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(2.dp))
        SourceChip("Moodle")
    }
}

@Composable
internal fun ClassAgendaRow(row: AcademicClass, now: Instant) {
    val palette = LocalGlassPalette.current
    Row(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp))
            .background(palette.track.copy(alpha = 0.30f))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.width(4.dp).height(30.dp).clip(RoundedCornerShape(2.dp)).background(palette.info),
        )
        Text(
            shortInstitutionDate(now.epochSeconds),
            Modifier.width(44.dp),
            color = palette.muted, fontSize = 12.sp, lineHeight = 15.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1,
        )
        Column(Modifier.weight(1f)) {
            Text(
                courseDisplayName(row.course),
                color = palette.strong, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(
                    "${row.startTime} – ${row.endTime}",
                    row.detail.takeIf { it.isNotBlank() },
                ).joinToString(" · "),
                color = palette.muted, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(2.dp))
        SourceChip("Intranet")
    }
}

@Composable
internal fun SourceChip(label: String) {
    DashChip {
        DashChipText(label)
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
    val weekdays = listOf("Lun", "Mar", "Mi├®", "Jue", "Vie", "S├íb", "Dom")
    return "${weekdays[(month.mondayOffset + day - 1) % 7]} $day"
}

/** Etiqueta compacta para el eje del gr├ífico: "Ing. Web", "IO II", "BD 2". */
private fun compactCourseLabel(name: String): String {
    val cleaned = courseDisplayName(name)
    val words = cleaned.split(' ', '(', '-', '/').map { it.trim() }.filter { it.isNotBlank() }
    if (words.isEmpty()) return "ÔÇö"
    val significant = words.filter { it.lowercase() !in courseStopWords }
    if (significant.isEmpty()) return cleaned.take(8)
    val suffix = significant.last().takeIf { numericSuffix.matches(it) }
    val main = if (suffix != null) significant.dropLast(1) else significant
    if (main.isEmpty()) return suffix ?: "ÔÇö"
    if (main.size == 1) {
        val word = main.first()
        return listOfNotNull(if (word.length <= 9) word else word.take(7) + ".", suffix).joinToString(" ")
    }
    val first = main.first()
    val second = main[1]
    val head = if (second.length <= 4) "${first.take(3)}. $second" else "${first.first()}${second.first()}"
    return listOfNotNull(head, suffix).joinToString(" ")
}

/** Etiqueta corta para el eje del gr├ífico: primera palabra significativa. */
internal fun shortCourseLabel(name: String): String {
    val cleaned = courseDisplayName(name)
    val words = cleaned.split(' ', '(', '-').filter(String::isNotBlank)
    return when {
        words.isEmpty() -> "ÔÇö"
        words.first().length >= 4 -> words.first()
        words.size > 1 -> words.take(2).joinToString(" ")
        else -> words.first()
    }
}
