package org.basadrito.app.feature.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlin.time.Instant
import org.basadrito.app.designsystem.*
import org.basadrito.app.domain.academic.AcademicClass
import org.basadrito.app.domain.academic.AcademicFeed
import org.basadrito.app.domain.academic.AcademicTask
import org.basadrito.app.domain.academic.CourseGradeDetail
import org.basadrito.app.domain.academic.CourseGradeUnit
import org.basadrito.app.domain.academic.CreditProgress
import org.basadrito.app.domain.academic.InstitutionalAcademicCalendar
import org.basadrito.app.domain.academic.matchesAcademicCourse
import org.basadrito.app.domain.calendar.CalendarMonth
import org.basadrito.app.domain.calendar.institutionDate
import org.basadrito.app.domain.calendar.institutionTime
import org.basadrito.app.domain.courses.CourseSummary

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

/* --------------------------- Sistema de tamaños --------------------------- */
/*
 * El dashboard se mide contra tres lienzos del diseño: móvil 430, tablet 834 y
 * escritorio 1440 (nodos 1078:2430, 1078:2797 y 1064:2420). En lugar de pesos
 * fijos cada tarjeta recibe ancho, alto y escala tipográfica de esta tabla, y
 * [HomeDesktop] elige la fila según el ancho real que le da el shell.
 */

/** Punto de corte del grid: <600 compacto, 600–1000 medio, >1000 expandido. */
internal enum class DashBreakpoint {
    Compact,
    Medium,
    Expanded,
}

internal data class DashMetrics(
    val breakpoint: DashBreakpoint,
    val padding: Dp,
    val gap: Dp,
    val weekWidth: Dp,
    val attendanceWidth: Dp,
    val peopleWidth: Dp,
    val pendingWidth: Dp,
    val todayWidth: Dp,
    val averageWidth: Dp,
    val gradesWidth: Dp,
    val creditWidth: Dp,
    val unitWidth: Dp,
    val rowOneHeight: Dp,
    val rowTwoHeight: Dp,
    /** Altos propios cuando la tarjeta ocupa su fila sin vecinas (compacto). */
    val attendanceHeight: Dp,
    val peopleHeight: Dp,
    val todayHeight: Dp,
    val averageHeight: Dp,
    val gradesHeight: Dp,
    val creditHeight: Dp,
    /** Cifra "Semana N": 36 / 48 / 40 sp. */
    val weekNumber: TextUnit,
    val weekNumberLine: TextUnit,
    val weekNumberHeight: Dp,
    val weekSuffix: TextUnit,
    val weekSuffixLine: TextUnit,
    /** Barra semanal: 17 barras del período. */
    val barWidth: Dp,
    val barHeight: Dp,
    val barActiveHeight: Dp,
    val barGap: Dp,
    /** Título de tarjeta: 18 en compacto, 20 en medio y expandido. */
    val cardTitle: TextUnit,
    val cardTitleLine: TextUnit,
    /** Filas de lista: compactas 44, medias 48 y 56 en expandido. */
    val listRowHeight: Dp,
    val attendanceRowHeight: Dp,
    val attendanceBarWidth: Dp,
    val attendanceBarHeight: Dp,
) {
    companion object {
        /** Lienzo 430 con márgenes de 20: tarjetas de 390. */
        val Compact =
            DashMetrics(
                breakpoint = DashBreakpoint.Compact,
                padding = 20.75.dp,
                gap = 16.dp,
                weekWidth = 390.dp,
                attendanceWidth = 390.dp,
                peopleWidth = 390.dp,
                pendingWidth = 390.dp,
                todayWidth = 390.dp,
                averageWidth = 348.dp,
                gradesWidth = 348.dp,
                creditWidth = 348.dp,
                unitWidth = 348.dp,
                rowOneHeight = 213.5.dp,
                rowTwoHeight = 520.dp,
                attendanceHeight = 260.dp,
                peopleHeight = 170.dp,
                todayHeight = 430.dp,
                averageHeight = 264.dp,
                gradesHeight = 300.dp,
                creditHeight = 236.dp,
                weekNumber = 36.sp,
                weekNumberLine = 43.sp,
                weekNumberHeight = 44.dp,
                weekSuffix = 12.sp,
                weekSuffixLine = 16.sp,
                barWidth = 16.7.dp,
                barHeight = 16.dp,
                barActiveHeight = 24.dp,
                barGap = 4.dp,
                cardTitle = 18.sp,
                cardTitleLine = 24.sp,
                listRowHeight = 44.dp,
                attendanceRowHeight = 24.dp,
                attendanceBarWidth = 72.dp,
                attendanceBarHeight = 6.dp,
            )

        /** Lienzo 834 con dos columnas de 385 y 24 de separación. */
        val Medium =
            DashMetrics(
                breakpoint = DashBreakpoint.Medium,
                padding = 24.dp,
                gap = 24.dp,
                weekWidth = 385.dp,
                attendanceWidth = 385.dp,
                peopleWidth = 385.dp,
                pendingWidth = 385.dp,
                todayWidth = 385.dp,
                averageWidth = 361.dp,
                gradesWidth = 361.dp,
                creditWidth = 746.dp,
                unitWidth = 361.dp,
                rowOneHeight = 250.dp,
                rowTwoHeight = 520.dp,
                attendanceHeight = 250.dp,
                peopleHeight = 250.dp,
                todayHeight = 478.dp,
                averageHeight = 264.dp,
                gradesHeight = 264.dp,
                creditHeight = 264.dp,
                weekNumber = 48.sp,
                weekNumberLine = 58.sp,
                weekNumberHeight = 60.dp,
                weekSuffix = 14.sp,
                weekSuffixLine = 20.sp,
                barWidth = 14.8.dp,
                barHeight = 26.dp,
                barActiveHeight = 40.dp,
                barGap = 5.dp,
                cardTitle = 20.sp,
                cardTitleLine = 28.sp,
                listRowHeight = 48.dp,
                attendanceRowHeight = 26.dp,
                attendanceBarWidth = 96.dp,
                attendanceBarHeight = 8.dp,
            )

        /** Lienzo 1440 del volcado: 437 / 436 / 360 con 24 de separación. */
        val Expanded =
            DashMetrics(
                breakpoint = DashBreakpoint.Expanded,
                padding = 23.25.dp,
                gap = 24.dp,
                weekWidth = 437.dp,
                attendanceWidth = 436.dp,
                peopleWidth = 360.dp,
                pendingWidth = 895.dp,
                todayWidth = 360.dp,
                averageWidth = 324.dp,
                gradesWidth = 552.dp,
                creditWidth = 307.dp,
                unitWidth = 604.dp,
                rowOneHeight = 270.dp,
                rowTwoHeight = 478.dp,
                attendanceHeight = 270.dp,
                peopleHeight = 270.dp,
                todayHeight = 478.dp,
                averageHeight = 264.dp,
                gradesHeight = 264.dp,
                creditHeight = 264.dp,
                weekNumber = 40.sp,
                weekNumberLine = 48.sp,
                weekNumberHeight = 48.dp,
                weekSuffix = 14.sp,
                weekSuffixLine = 20.sp,
                barWidth = 17.dp,
                barHeight = 30.dp,
                barActiveHeight = 46.dp,
                barGap = 6.dp,
                cardTitle = 20.sp,
                cardTitleLine = 28.sp,
                listRowHeight = 56.dp,
                attendanceRowHeight = 28.dp,
                attendanceBarWidth = 96.dp,
                attendanceBarHeight = 8.dp,
            )
    }
}

/** Fila de la tabla que corresponde al ancho disponible del dashboard. */
internal fun dashMetricsFor(width: Dp): DashMetrics =
    when {
        width < 600.dp -> DashMetrics.Compact
        width < 1000.dp -> DashMetrics.Medium
        else -> DashMetrics.Expanded
    }

private val dashMint: Color
    @Composable get() = if (LocalDarkAppearance.current) Color(0xFF90E4C1) else Color(0xFF146344)

/**
 * Home de escritorio del diseño "03 - Home v2". Reproduce el dashboard en tres bloques: avance y
 * semana, notas por unidad y promedio, clases y pendientes. Todos los valores salen de [feed], los
 * cursos y las notas; los datos ausentes se muestran como "—" o con un estado vacío explícito.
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
    val unitTwoAverage = remember(gradeList) { unitWeightedAverage(gradeList, 1) }
    // Franja inferior del bloque de rendimiento: 5 cursos y su nota por unidad.
    val comparison =
        remember(performance) {
            performance.filter { it.u1 != null || it.u2 != null }.take(5)
        }
    val delta = average.value?.let { total -> unitOneAverage?.let { total - it } }
    val todayClasses =
        remember(courses, feed.snapshot.classes, date) {
            classesForDate(feed.snapshot.classes, courses, date)
        }
    val focusClass =
        remember(todayClasses, now) {
            todayClasses.firstOrNull { isCurrentOrUpcoming(it, now) } ?: todayClasses.lastOrNull()
        }
    val attendanceRows = feed.snapshot.attendance
    // Sin registros de Intranet la tarjeta lista los cursos del período con "—"
    // y 0 faltas, en vez de declararse vacía.
    val attendance =
        remember(attendanceRows, courses) {
            attendanceSummaries(attendanceRows, limit = 5, courses = courses)
        }
    val globalAttendance = remember(attendanceRows) { globalAttendance(attendanceRows) }
    val pending =
        remember(feed.snapshot.tasks) {
            feed.snapshot.tasks
                ?.filter { it.pending == true }
                ?.sortedBy { it.dueAtEpochSeconds ?: Long.MAX_VALUE }
        }
    // Franja de 7 días del diseño: clases del horario y tareas pendientes por fecha.
    val weekDays =
        remember(courses, feed.snapshot.classes, feed.snapshot.tasks, date) {
            weeklyAgenda(feed.snapshot.classes, feed.snapshot.tasks, courses, date)
        }

    val subtitle =
        listOfNotNull(
                institutionDateLabel(date),
                week?.let { "Semana ${it.first} de ${it.second}" },
                period?.let { "Semestre $it" },
            )
            .joinToString(" · ")
    val greeting =
        when (institutionTime(now.epochSeconds).take(2).toIntOrNull() ?: 9) {
            in 5..11 -> "Buenos días"
            in 12..18 -> "Buenas tardes"
            else -> "Buenas noches"
        }

    // El grid se mide con el ancho real del contenido: de ahí salen el breakpoint
    // y los anchos/altos que recibe cada tarjeta.
    BoxWithConstraints(modifier.fillMaxSize()) {
        val metrics = dashMetricsFor(maxWidth)
        val weekSlot: @Composable (Modifier) -> Unit = { m -> WeekCard(week, period, metrics, m) }
        val attendanceSlot: @Composable (Modifier) -> Unit = { m ->
            AttendanceCard(
                rows = attendance,
                global = globalAttendance,
                hasData = attendanceRows != null,
                loading = feed.isRefreshing,
                metrics = metrics,
                modifier = m,
            )
        }
        val peopleSlot: @Composable (Modifier) -> Unit = { m -> RecentPeopleCard(metrics, m) }
        val pendingSlot: @Composable (Modifier) -> Unit = { m ->
            PendingCard(
                tasks = pending,
                tasksKnown = feed.snapshot.tasks != null,
                refreshing = feed.isRefreshing,
                partial = feed.tasksPartial || feed.hasUnknownTaskStatus,
                courses = courses,
                classRow = focusClass,
                now = now,
                onCalendar = onCalendar,
                modifier = m,
                weekDays = weekDays,
                weekRange = weekRangeLabel(weekDays),
                metrics = metrics,
            )
        }
        val todaySlot: @Composable (Modifier) -> Unit = { m ->
            TodayClassesCard(
                date = date,
                period = period,
                classes = todayClasses,
                hasSchedule = feed.snapshot.classes != null,
                focus = focusClass,
                now = now,
                modifier = m,
                metrics = metrics,
            )
        }
        // Fila 3: una sola tarjeta contenedora con promedio, notas, avance y la
        // banda de unidades dentro (nodo 1064:2597).
        val performanceSlot: @Composable (Modifier) -> Unit = { m ->
            PerformanceCard(
                average = average.value,
                unitOneAverage = unitOneAverage,
                unitTwoAverage = unitTwoAverage,
                delta = delta,
                grades = grades,
                points = chartData,
                period = period,
                credits = feed.snapshot.credits,
                comparison = comparison,
                unitOneClosed = week?.let { it.first > it.second / 2 } ?: false,
                unitTwoClosed = week?.let { it.first >= it.second } ?: false,
                metrics = metrics,
                modifier = m,
            )
        }

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            DesktopPageHeader(
                title =
                    if (this@BoxWithConstraints.maxWidth < 480.dp) greeting else "$greeting, $name",
                subtitle = subtitle,
                // Sin botón de actualizar: el refresco ocurre al abrir y desde el aviso de estado.
            )
            Spacer(Modifier.height(22.dp))
            HomeCards(
                metrics,
                weekSlot,
                attendanceSlot,
                peopleSlot,
                pendingSlot,
                todaySlot,
                performanceSlot,
            )
            Spacer(Modifier.height(metrics.gap))
        }
    }
}

@Composable
internal fun HomeCards(
    metrics: DashMetrics,
    week: @Composable (Modifier) -> Unit,
    attendance: @Composable (Modifier) -> Unit,
    people: @Composable (Modifier) -> Unit,
    pending: @Composable (Modifier) -> Unit,
    today: @Composable (Modifier) -> Unit,
    performance: @Composable (Modifier) -> Unit,
    stacked: Boolean = metrics.breakpoint == DashBreakpoint.Compact,
) {
    val gap = Arrangement.spacedBy(metrics.gap)
    val full = Modifier.fillMaxWidth()
    val wide = metrics.breakpoint == DashBreakpoint.Expanded
    Column(full, verticalArrangement = gap) {
        if (stacked) {
            week(full.height(metrics.rowOneHeight))
            attendance(full.height(metrics.attendanceHeight))
            pending(full.height(metrics.rowTwoHeight))
            today(full.height(metrics.todayHeight))
        } else {
            Row(full, horizontalArrangement = gap) {
                week(Modifier.weight(metrics.weekWidth.value).height(metrics.rowOneHeight))
                attendance(
                    Modifier.weight(metrics.attendanceWidth.value).height(metrics.attendanceHeight)
                )
                if (wide)
                    people(Modifier.weight(metrics.peopleWidth.value).height(metrics.peopleHeight))
            }
            Row(full, horizontalArrangement = gap) {
                pending(Modifier.weight(metrics.pendingWidth.value).height(metrics.rowTwoHeight))
                today(Modifier.weight(metrics.todayWidth.value).height(metrics.todayHeight))
            }
        }
        performance(full)
        if (!wide || stacked) people(full.height(metrics.peopleHeight))
    }
}

@Composable
internal fun RestoringHome() {
    val palette = LocalGlassPalette.current
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val mobile = maxWidth < 840.dp
        val rail =
            LocalAppearancePreferences.current?.sidebarVisible?.collectAsState()?.value ?: true
        val start = if (mobile) 20.dp else if (rail) 120.dp else 26.dp
        val end = if (mobile) 20.dp else 26.dp
        val metrics = dashMetricsFor(maxWidth - start - end)
        val tint = palette.muted.copy(alpha = .15f)
        @Composable
        fun block(modifier: Modifier) {
            Spacer(modifier.background(tint, RoundedCornerShape(8.dp)))
        }
        @Composable
        fun card(mod: Modifier, title: String, body: @Composable ColumnScope.() -> Unit) {
            DesktopCard(mod, radius = dashCardRadius, padding = metrics.padding) {
                DashCardTitle(
                    title,
                    fontSize = metrics.cardTitle,
                    lineHeight = metrics.cardTitleLine,
                )
                Spacer(Modifier.height(20.dp))
                body()
            }
        }
        Column(
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = start, end = end, top = if (mobile) 16.dp else 94.dp)
        ) {
            block(Modifier.fillMaxWidth(.46f).height(30.dp))
            Spacer(Modifier.height(8.dp))
            block(Modifier.fillMaxWidth(.34f).height(14.dp))
            Spacer(Modifier.height(26.dp))
            HomeCards(
                metrics,
                week = {
                    card(it, if (mobile) "Semestre" else "Progreso del semestre") {
                        block(Modifier.fillMaxWidth(.68f).height(metrics.weekNumberHeight))
                        Spacer(Modifier.height(18.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            repeat(19) { block(Modifier.weight(1f).height(metrics.barHeight)) }
                        }
                    }
                },
                attendance = {
                    card(it, "Tu asistencia") {
                        repeat(5) {
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                block(Modifier.weight(1f).height(12.dp))
                                block(Modifier.width(metrics.attendanceBarWidth).height(10.dp))
                                block(Modifier.width(44.dp).height(12.dp))
                            }
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                },
                people = { card(it, "Conversaciones") { LoadingRows(2) } },
                pending = {
                    card(it, "Tu semana") {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            repeat(7) { block(Modifier.weight(1f).height(94.dp)) }
                        }
                        Spacer(Modifier.height(20.dp))
                        DashSectionTitle("Mis pendientes y eventos")
                        repeat(3) {
                            Spacer(Modifier.height(12.dp))
                            block(Modifier.fillMaxWidth().height(metrics.listRowHeight))
                        }
                    }
                },
                today = {
                    card(it, "Clases de hoy") {
                        block(Modifier.fillMaxWidth().height(108.dp))
                        Spacer(Modifier.height(16.dp))
                        LoadingLines()
                    }
                },
                performance = {
                    card(it, "Rendimiento académico") {
                        block(Modifier.fillMaxWidth().height(116.dp))
                    }
                },
                stacked = mobile,
            )
        }
    }
}

/* ------------------------------- Piezas de tarjeta ------------------------------- */

/**
 * Pastilla del diseño: px-[10px] py-[3px], radio 999, texto 11 px Medium #9aa9bf y degradado
 * vertical de tarjeta. Quien necesita un tinte propio pasa [background] y conserva la forma.
 */
@Composable
private fun DashChip(
    modifier: Modifier = Modifier,
    background: Color? = null,
    verticalPadding: Dp = 3.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(50)
    val base = modifier.clip(shape)
    val filled =
        if (background != null) {
            base.background(background)
        } else {
            base.background(Brush.verticalGradient(listOf(palette.cardTop, palette.cardBottom)))
        }
    Row(
        filled.padding(horizontal = 10.dp, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

@Composable
private fun DashChipText(text: String, color: Color = LocalGlassPalette.current.muted) {
    Text(
        text,
        color = color,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
    )
}

/** Título de tarjeta del diseño: Inter 20 Medium, interlineado 28 (18/24 en compacto). */
@Composable
private fun DashCardTitle(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 20.sp,
    lineHeight: TextUnit = 28.sp,
) {
    Text(
        text,
        modifier,
        color = LocalGlassPalette.current.strong,
        fontSize = fontSize,
        lineHeight = lineHeight,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Subtítulo de tarjeta: Inter 12 Regular, interlineado 16. */
@Composable
private fun DashCardSubtitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier,
        color = LocalGlassPalette.current.muted,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Título de sección interna: Inter 16 SemiBold, interlineado 24. */
@Composable
private fun DashSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier,
        color = LocalGlassPalette.current.strong,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
    )
}

@Composable
internal fun RecentPeopleCard(
    metrics: DashMetrics = DashMetrics.Expanded,
    modifier: Modifier = Modifier,
) {
    DesktopCard(modifier, radius = dashCardRadius, padding = metrics.padding) {
        CompositionLocalProvider(LocalContentColor provides LocalGlassPalette.current.strong) {
            RecentContacts()
        }
    }
}

/* ----------------------------- Cabecera superior ----------------------------- */

/** Anillo de avance del diseño: 110 px, porcentaje Inter 18 Bold y leyenda 10. */
@Composable
private fun CreditRing(fraction: Double?, modifier: Modifier = Modifier, description: String) {
    val palette = LocalGlassPalette.current
    val percent = if (fraction != null) decimalDot(fraction * 100, 2) + "%" else "—"
    Box(
        modifier.semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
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
            Text(
                percent,
                color = palette.strong,
                fontSize = 18.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                "completado",
                color = palette.faint,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun CreditCard(
    credits: CreditProgress?,
    modifier: Modifier = Modifier,
    metrics: DashMetrics = DashMetrics.Expanded,
) {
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
                Text(
                    "Ver malla",
                    color = palette.muted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                DeskIcon(DeskIconKind.ARROW_RIGHT, Modifier.size(12.dp), palette.muted)
            }
        }
        Spacer(Modifier.height(32.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            CreditRing(
                credits?.fraction,
                Modifier.size(110.dp),
                description =
                    if (credits != null) {
                        val pct = decimalDot(credits.fraction * 100, 2)
                        "Avance curricular: $pct% completado, ${wholeText(credits.approved)} de ${wholeText(credits.total)} créditos aprobados"
                    } else "Avance curricular sin datos",
            )
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    credits?.let { "${wholeText(it.approved)} / ${wholeText(it.total)}" }
                        ?: "— / —",
                    color = palette.strong,
                    fontSize = 24.sp,
                    lineHeight = 29.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    if (credits != null) "créditos aprobados" else "Créditos sin datos",
                    color = palette.muted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                )
                Column(
                    Modifier.padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CreditLegend(
                        palette.accent,
                        "Aprobados",
                        credits?.let { wholeText(it.approved) } ?: "—",
                    )
                    CreditLegend(palette.info, "En curso", "—")
                    CreditLegend(
                        palette.track,
                        "Pendientes",
                        credits?.let { wholeText(it.total - it.approved) } ?: "—",
                    )
                }
            }
        }
    }
}

@Composable
private fun CreditLegend(color: Color, label: String, value: String) {
    val palette = LocalGlassPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(
            "$label $value",
            color = palette.muted,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
internal fun WeekCard(
    week: Pair<Int, Int>?,
    period: String?,
    metrics: DashMetrics = DashMetrics.Expanded,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    // Tarjeta del diseño: 437 x 270, padding 23.25, cabecera de 28 px.
    DesktopCard(modifier, radius = dashCardRadius, padding = metrics.padding) {
        Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
            DashCardTitle(
                if (metrics.breakpoint == DashBreakpoint.Compact) "Semestre"
                else "Progreso del semestre",
                Modifier.weight(1f),
                fontSize = metrics.cardTitle,
                lineHeight = metrics.cardTitleLine,
            )
            week?.let {
                val remaining = (it.second - it.first).coerceAtLeast(0)
                DashChip(verticalPadding = 3.dp) {
                    DashChipText(
                        if (remaining == 1) "Falta 1 semana" else "Faltan $remaining semanas"
                    )
                }
            }
        }
        // 26 px desde la cabecera en expandido; 20 y 12 cuando la tarjeta baja de
        // alto en tableta y móvil.
        Spacer(
            Modifier.height(
                when (metrics.breakpoint) {
                    DashBreakpoint.Compact -> 12.dp
                    DashBreakpoint.Medium -> 20.dp
                    DashBreakpoint.Expanded -> 26.dp
                }
            )
        )
        Row(
            Modifier.fillMaxWidth().height(metrics.weekNumberHeight),
            verticalAlignment = Alignment.Bottom,
        ) {
            // La cifra sale de la tabla (36/48/40) y no se parte.
            Text(
                week?.let { "Semana ${it.first}" } ?: "Semana —",
                color = palette.strong,
                fontSize = metrics.weekNumber,
                lineHeight = metrics.weekNumberLine,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.width(6.dp))
            // El sufijo compite por el ancho restante: nunca se recorta a media
            // letra, se acorta con puntos suspensivos cuando no cabe.
            Text(
                week?.let {
                    "de ${it.second} · ${(it.first * 100.0 / it.second).roundToInt()} %"
                } ?: (period?.let { "Calendario del $it sin fechas" } ?: "Calendario sin datos"),
                color = palette.strong,
                fontSize = metrics.weekSuffix,
                lineHeight = metrics.weekSuffixLine,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).padding(bottom = 4.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        if (week == null) {
            Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.CenterStart) {
                DesktopEmpty("Las fechas del período aún no están confirmadas.")
            }
        } else {
            WeekBars(week.first, week.second, metrics)
            Spacer(Modifier.height(6.dp))
            val term = InstitutionalAcademicCalendar.terms.singleOrNull { it.id == period }
            val weekLabel = term?.weekLabels?.get(week.first)
            if (weekLabel != null) {
                Text(
                    weekLabel,
                    color = palette.strong,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            } else {
                UnitWeekLabels(week.second, term?.secondUnitEndsInWeek ?: week.second)
            }
        }
    }
}

@Composable
internal fun WeekBars(current: Int, total: Int, metrics: DashMetrics = DashMetrics.Expanded) {
    val palette = LocalGlassPalette.current
    // Las 17 semanas del período. Ancho y altos salen de la tabla (16.7×16/24 en
    // móvil, 14.8×26/40 en tableta y 17×30/46 en escritorio); si el ancho del
    // breakpoint no alcanza, la barra se recorta antes que desbordar la tarjeta.
    val weeks = total.coerceIn(1, 30)
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(metrics.barActiveHeight).semantics {
            contentDescription = "Semana $current de $weeks del semestre"
        }
    ) {
        val gap = metrics.barGap
        val fit = (maxWidth - gap * (weeks - 1).toFloat()) / weeks.toFloat()
        val width = fit.coerceIn(2.dp, metrics.barWidth)
        Row(
            Modifier.fillMaxSize(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            repeat(weeks) { index ->
                val number = index + 1
                val active = number == current
                val past = number < current
                Box(
                    Modifier.width(width)
                        .height(if (active) metrics.barActiveHeight else metrics.barHeight)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            when {
                                active -> palette.accent
                                past -> palette.info
                                else -> palette.track
                            }
                        )
                )
            }
        }
    }
}

@Composable
internal fun UnitWeekLabels(total: Int, secondUnitEnd: Int = total) {
    val palette = LocalGlassPalette.current
    val firstUnitEnd = total / 2
    Row(Modifier.fillMaxWidth()) {
        Text(
            "UNIDAD 1 · sem. 1-$firstUnitEnd",
            Modifier.weight(firstUnitEnd.toFloat().coerceAtLeast(1f)),
            color = palette.muted,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        Text(
            "UNIDAD 2 · sem. ${firstUnitEnd + 1}-$secondUnitEnd",
            Modifier.weight((secondUnitEnd - firstUnitEnd).toFloat().coerceAtLeast(1f)),
            color = palette.muted,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.SemiBold,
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
    metrics: DashMetrics = DashMetrics.Expanded,
    /**
     * En expandido el bloque vive dentro de la tarjeta de rendimiento, sin tarjeta ni padding
     * propios (mide 552 x 264 en el volcado).
     */
    embedded: Boolean = false,
) {
    if (embedded) {
        Column(modifier) { GradesBody(grades, points, period) }
    } else {
        // Bloque de notas del diseño: cabecera 16 + 12, leyenda y gráfico de 178 px.
        DesktopCard(modifier, radius = dashCardRadius, padding = 20.dp) {
            GradesBody(grades, points, period)
        }
    }
}

/** Contenido de notas, compartido por la tarjeta suelta y el contenedor. */
@Composable
private fun ColumnScope.GradesBody(
    grades: Result<List<CourseGradeDetail>>?,
    points: List<UnitPerformance>,
    period: String?,
) {
    val palette = LocalGlassPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                "Notas por curso",
                color = palette.strong,
                fontSize = 16.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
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
        LegendDot(palette.info, "Unidad 1")
        LegendDot(dashMint, "Unidad 2")
        if (period != null) {
            Spacer(Modifier.weight(1f))
            Text(
                "Semestre $period",
                color = palette.faint,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                maxLines = 1,
            )
        }
    }
    Spacer(Modifier.height(7.dp))
    when {
        // El gráfico toma el alto que queda del bloque: en el contenedor de
        // rendimiento las notas miden 264 y no cabría un alto fijo de 178.
        points.isNotEmpty() -> UnitLineChart(points, Modifier.fillMaxWidth().weight(1f))
        grades == null ->
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopStart) {
                DesktopEmpty("Consultando notas del período…")
            }
        grades.isFailure ->
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopStart) {
                DesktopEmpty("No se pudieron cargar las notas de este período.")
            }
        else ->
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopStart) {
                DesktopEmpty("Sin notas por unidad para este período.")
            }
    }
}

/**
 * Fila 3 del diseño (nodo 1064:2597): una tarjeta contenedora de 1279 x 450 con borde y padding
 * 23.25. Dentro van el promedio (324 x 264), las notas (552), el avance curricular (307 x 264) y,
 * 20 px más abajo, la banda de unidades de 604 x 66. En tableta la rejilla interior baja a dos
 * columnas y en móvil se apila; la banda conserva sus 66 px y su separación de 23.
 */
@Composable
private fun PerformanceCard(
    average: Double?,
    unitOneAverage: Double?,
    unitTwoAverage: Double?,
    delta: Double?,
    grades: Result<List<CourseGradeDetail>>?,
    points: List<UnitPerformance>,
    period: String?,
    credits: CreditProgress?,
    comparison: List<UnitPerformance>,
    unitOneClosed: Boolean,
    unitTwoClosed: Boolean,
    metrics: DashMetrics,
    modifier: Modifier = Modifier,
) {
    DesktopCard(modifier, radius = dashCardRadius, padding = metrics.padding) {
        Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
            DashCardTitle(
                "Rendimiento académico",
                Modifier.weight(1f),
                fontSize = metrics.cardTitle,
                lineHeight = metrics.cardTitleLine,
            )
            if (period != null) {
                DashChip(verticalPadding = 4.dp) { DashChipText("Semestre $period") }
            }
        }
        Spacer(Modifier.height(metrics.gap))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = metrics.gap
            when (metrics.breakpoint) {
                // 324 + 24 + 552 + 24 + 307: el ancho exacto del volcado. Si la
                // ventana no llega, los tres bloques se escalan en bloque.
                DashBreakpoint.Expanded -> {
                    val reference =
                        metrics.averageWidth + gap + metrics.gradesWidth + gap + metrics.creditWidth
                    val fit = (maxWidth / reference).coerceIn(0f, 1f)
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        AverageCard(
                            average,
                            unitOneAverage,
                            delta,
                            Modifier.width(metrics.averageWidth * fit)
                                .height(metrics.averageHeight),
                            metrics,
                        )
                        GradesCard(
                            grades,
                            points,
                            period,
                            Modifier.width(metrics.gradesWidth * fit).height(metrics.gradesHeight),
                            metrics,
                            embedded = true,
                        )
                        CreditCard(
                            credits,
                            Modifier.width(metrics.creditWidth * fit).height(metrics.creditHeight),
                            metrics,
                        )
                    }
                }
                DashBreakpoint.Medium -> {
                    val half = ((maxWidth - gap) / 2f).coerceAtLeast(1.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            AverageCard(
                                average,
                                unitOneAverage,
                                delta,
                                Modifier.width(half).height(metrics.averageHeight),
                                metrics,
                            )
                            GradesCard(
                                grades,
                                points,
                                period,
                                Modifier.width(half).height(metrics.gradesHeight),
                                metrics,
                                embedded = true,
                            )
                        }
                        CreditCard(
                            credits,
                            Modifier.fillMaxWidth().height(metrics.creditHeight),
                            metrics,
                        )
                    }
                }
                DashBreakpoint.Compact ->
                    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                        AverageCard(
                            average,
                            unitOneAverage,
                            delta,
                            Modifier.fillMaxWidth().height(metrics.averageHeight),
                            metrics,
                        )
                        GradesCard(
                            grades,
                            points,
                            period,
                            Modifier.fillMaxWidth().height(metrics.gradesHeight),
                            metrics,
                            embedded = true,
                        )
                        CreditCard(
                            credits,
                            Modifier.fillMaxWidth().height(metrics.creditHeight),
                            metrics,
                        )
                    }
            }
        }
        // Banda de unidades: 20 px bajo el bloque de notas, 604 + 23 + 604.
        Spacer(Modifier.height(20.dp))
        UnitComparisonStrip(
            points = comparison,
            unitOne = unitOneAverage,
            unitTwo = unitTwoAverage,
            unitOneClosed = unitOneClosed,
            unitTwoClosed = unitTwoClosed,
            metrics = metrics,
        )
    }
}

/** Leyenda del diseño: punto de 10 px + etiqueta Inter 12 Medium. */
@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(
            label,
            color = LocalGlassPalette.current.muted,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
internal fun UnitLineChart(points: List<UnitPerformance>, modifier: Modifier = Modifier) {
    val palette = LocalGlassPalette.current
    val firstColor = palette.info
    val secondColor = dashMint
    val ringColor = palette.base
    val description =
        remember(points) {
            points.joinToString("; ") { item ->
                "${compactCourseLabel(item.course)}: Unidad 1 " +
                    (item.u1?.let { decimalDot(it, 1) } ?: "sin nota") +
                    ", Unidad 2 " +
                    (item.u2?.let { decimalDot(it, 1) } ?: "sin nota")
            }
        }
    Column(modifier.semantics { contentDescription = "Gráfico de notas por curso. $description" }) {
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
                    drawLine(
                        palette.track.copy(alpha = 0.55f),
                        Offset(left, y),
                        Offset(right, y),
                        1.dp.toPx(),
                    )
                }
                drawLine(
                    palette.track.copy(alpha = 0.30f),
                    Offset(left, top),
                    Offset(left, baseline),
                    1.dp.toPx(),
                )
                val threshold = top + (baseline - top) * 0.95f
                drawLine(
                    color = palette.warning.copy(alpha = 0.65f),
                    start = Offset(left, threshold),
                    end = Offset(right, threshold),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                )
                drawUnitSeries(
                    points = points,
                    color = firstColor,
                    ringColor = ringColor,
                    pick = { it.u1 },
                    x = { index -> left + (xOf(index) - labelInset).toPx() },
                    y = { value ->
                        top +
                            (baseline - top) *
                                (1f - ((value.coerceIn(10.0, 20.0) - 10.0) / 10.0).toFloat())
                    },
                    baseline = baseline,
                )
                drawUnitSeries(
                    points = points,
                    color = secondColor,
                    ringColor = ringColor,
                    pick = { it.u2 },
                    x = { index -> left + (xOf(index) - labelInset).toPx() },
                    y = { value ->
                        top +
                            (baseline - top) *
                                (1f - ((value.coerceIn(10.0, 20.0) - 10.0) / 10.0).toFloat())
                    },
                    baseline = baseline,
                )
            }

            for (index in 0..5) {
                val value = 20.0 - index * 2
                Text(
                    value.toInt().toString(),
                    Modifier.offset(y = yOf(value) - 6.dp).width(30.dp),
                    color = palette.muted,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }

            points.forEachIndexed { index, item ->
                val center = xOf(index)
                item.u1?.let { value ->
                    Text(
                        decimalDot(value, 1),
                        Modifier.offset(x = center - 14.dp, y = yOf(value) - 18.dp).width(28.dp),
                        color = firstColor,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
                item.u2?.let { value ->
                    Text(
                        decimalDot(value, 1),
                        Modifier.offset(x = center - 14.dp, y = yOf(value) + 5.dp).width(28.dp),
                        color = secondColor,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }

            Text(
                "Aprueba desde 10.5",
                Modifier.offset(x = labelInset + plotWidth - 96.dp, y = yOf(10.5) - 14.dp)
                    .width(96.dp),
                color = palette.warning,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                textAlign = TextAlign.End,
                maxLines = 1,
            )
        }
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(36.dp))
            points.forEach { item ->
                Text(
                    compactCourseLabel(item.course),
                    Modifier.weight(1f),
                    color = palette.muted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
            val line =
                Path().apply {
                    moveTo(segment.first().x, segment.first().y)
                    segment.drop(1).forEach { lineTo(it.x, it.y) }
                }
            val area =
                Path().apply {
                    moveTo(segment.first().x, baseline)
                    lineTo(segment.first().x, segment.first().y)
                    segment.drop(1).forEach { lineTo(it.x, it.y) }
                    lineTo(segment.last().x, baseline)
                    close()
                }
            drawPath(
                path = area,
                brush =
                    Brush.verticalGradient(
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
 * Fila de unidad del diseño: 604 x 66, etiqueta Inter 12 Medium a la izquierda, nota 28 Bold, chip
 * de estado y barras de 50 px de alto.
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
                Text(
                    title,
                    color = palette.muted,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                )
                if (course != null) {
                    Text(
                        compactCourseLabel(course),
                        color = palette.faint,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                value?.let { decimalDot(it, 1) } ?: "—",
                color = palette.strong,
                fontSize = 28.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.Bold,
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
            closed ->
                DeskIcon(
                    DeskIconKind.CHECK_CIRCLE,
                    Modifier.size(11.dp),
                    palette.muted,
                    "Unidad cerrada",
                )
            else -> Box(Modifier.size(8.dp).clip(CircleShape).background(palette.info))
        }
        DashChipText(
            when {
                !available -> "Sin notas"
                closed -> "Cerrada"
                else -> "En curso · parcial"
            }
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
            contentDescription =
                "Desglose: EC ${unit.ecPercent} %, ED ${unit.edPercent} %, EP ${unit.epPercent} %"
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
                    .background(colors[index])
            )
        }
    }
}

/* --------------------- Comparación de notas por unidad ------------------------ */

/**
 * Banda inferior de "Rendimiento académico" (nodos 1064:2670 y 1064:2683): dos tarjetas de 604 x
 * 66, radio 16 y degradado card-top → card-bottom, con la nota de cada unidad, su chip de estado y
 * las barras por curso.
 */
@Composable
internal fun UnitComparisonStrip(
    points: List<UnitPerformance>,
    unitOne: Double?,
    unitTwo: Double?,
    unitOneClosed: Boolean,
    unitTwoClosed: Boolean,
    metrics: DashMetrics = DashMetrics.Expanded,
    modifier: Modifier = Modifier,
) {
    if (metrics.breakpoint == DashBreakpoint.Expanded) {
        // 604 + 23 + 604 dentro del contenedor de rendimiento.
        Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(23.dp)) {
            UnitNoteCard(
                title = "Nota de Unidad 1",
                value = unitOne,
                unitValues = points.map { it.u1 },
                closed = unitOneClosed,
                modifier = Modifier.weight(604f),
            )
            UnitNoteCard(
                title = "Nota de Unidad 2",
                value = unitTwo,
                unitValues = points.map { it.u2 },
                closed = unitTwoClosed,
                modifier = Modifier.weight(604f),
            )
        }
    } else {
        // Tableta y móvil no llegan a 604: cada nota ocupa el ancho del
        // contenedor. En móvil se omiten las mini barras, que no caben con la
        // etiqueta, la cifra y el chip.
        val compact = metrics.breakpoint == DashBreakpoint.Compact
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            UnitNoteCard(
                title = "Nota de Unidad 1",
                value = unitOne,
                unitValues = points.map { it.u1 },
                closed = unitOneClosed,
                labelWidth = if (compact) 96.dp else 140.dp,
                valueWidth = if (compact) 64.dp else 94.dp,
                showBars = !compact,
                modifier = Modifier.fillMaxWidth(),
            )
            UnitNoteCard(
                title = "Nota de Unidad 2",
                value = unitTwo,
                unitValues = points.map { it.u2 },
                closed = unitTwoClosed,
                labelWidth = if (compact) 96.dp else 140.dp,
                valueWidth = if (compact) 64.dp else 94.dp,
                showBars = !compact,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Tarjeta 604 x 66: etiqueta 12 a 20 px, cifra 28/36 a 160 px y chip desde 254. */
@Composable
private fun UnitNoteCard(
    title: String,
    value: Double?,
    unitValues: List<Double?>,
    closed: Boolean,
    modifier: Modifier = Modifier,
    labelWidth: Dp = 140.dp,
    valueWidth: Dp = 94.dp,
    showBars: Boolean = true,
) {
    val palette = LocalGlassPalette.current
    val courseGrades = unitValues.filterNotNull()
    val available = value != null || courseGrades.isNotEmpty()
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(palette.cardTop, palette.cardBottom)))
    ) {
        Row(
            Modifier.fillMaxWidth().height(66.dp).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                Modifier.width(labelWidth),
                color = palette.muted,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!available) {
                DesktopEmpty("Sin notas de esta unidad.")
                Spacer(Modifier.weight(1f))
                UnitStatusChip(closed = false, available = false)
            } else {
                Text(
                    value?.let { decimalDot(it, 1) } ?: "—",
                    Modifier.width(valueWidth),
                    color = palette.strong,
                    fontSize = 28.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                UnitStatusChip(closed = closed, available = value != null)
                Spacer(Modifier.weight(1f))
                if (showBars && courseGrades.isNotEmpty()) UnitComparisonBars(courseGrades)
            }
        }
    }
}

/**
 * Mini gráfico del volcado: una barra de 11 px por curso, radio 4, gap 6, alto proporcional a la
 * nota sobre 20 (máximo 50) y en coral bajo 10.5.
 */
@Composable
private fun UnitComparisonBars(grades: List<Double>) {
    val palette = LocalGlassPalette.current
    Row(
        Modifier.height(50.dp).semantics {
            contentDescription =
                "Notas por curso: " + grades.joinToString(", ") { decimalDot(it, 1) }
        },
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        grades.forEach { grade ->
            val fraction = (grade / 20.0).coerceIn(0.0, 1.0).toFloat()
            Box(
                Modifier.width(11.dp)
                    .height((50f * fraction).coerceAtLeast(3f).dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (grade < 10.5) palette.warning else palette.muted)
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
    metrics: DashMetrics = DashMetrics.Expanded,
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .clip(shape)
            .background(palette.card)
            .border(BorderStroke(0.75.dp, palette.cardBorder), shape),
        propagateMinConstraints = true,
    ) {
        if (
            LocalAppearancePreferences.current?.backgroundGradient?.collectAsState()?.value == true
        ) {
            Dither(Modifier.matchParentSize(), strength = .14f)
        }
        Column(Modifier.fillMaxWidth().padding(19.25.dp)) {
            Text(
                "Promedio ponderado del semestre",
                color = palette.muted,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    average?.let { decimalDot(it, 2) } ?: "—",
                    color = palette.info,
                    fontSize = 40.sp,
                    lineHeight = 48.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "/ 20",
                    color = palette.muted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            if (delta != null) {
                Row(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(
                            Brush.verticalGradient(listOf(palette.cardTop, palette.cardBottom))
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${signedDecimal(delta, 2)} vs. Unidad 1",
                        color = palette.muted,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            if (delta != null && average != null && unitOneAverage != null) {
                AverageSparkline(
                    from = unitOneAverage,
                    to = average,
                    modifier =
                        Modifier.fillMaxWidth().height(56.dp).semantics {
                            contentDescription =
                                "Evolución del promedio: ${decimalDot(unitOneAverage, 2)} en Unidad 1, " +
                                    "${decimalDot(average, 2)} en el semestre"
                        },
                )
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        "Sem. 1",
                        color = palette.muted,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "Sem. 9",
                        color = palette.muted,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            } else {
                Text(
                    if (average == null) "Promedio sin calificaciones finales."
                    else "Sin comparación por unidad.",
                    color = palette.muted.copy(alpha = 0.72f),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }
        }
    }
}

@Composable
internal fun AverageSparkline(from: Double, to: Double, modifier: Modifier = Modifier) {
    val accent = LocalGlassPalette.current.info
    Canvas(modifier) {
        val stroke = 2.dp.toPx()
        val startY = size.height * (1f - (from / 20.0).toFloat().coerceIn(0f, 1f))
        val endY = size.height * (1f - (to / 20.0).toFloat().coerceIn(0f, 1f))
        val line =
            Path().apply {
                moveTo(0f, startY)
                cubicTo(size.width * 0.45f, startY, size.width * 0.55f, endY, size.width, endY)
            }
        val area =
            Path().apply {
                moveTo(0f, size.height)
                lineTo(0f, startY)
                cubicTo(size.width * 0.45f, startY, size.width * 0.55f, endY, size.width, endY)
                lineTo(size.width, size.height)
                close()
            }
        drawPath(
            path = area,
            brush =
                Brush.verticalGradient(
                    listOf(accent.copy(alpha = 0.30f), accent.copy(alpha = 0.02f)),
                    startY = 0f,
                    endY = size.height,
                ),
        )
        drawPath(path = line, color = accent, style = Stroke(stroke, cap = StrokeCap.Round))
        drawCircle(accent, 4.dp.toPx(), Offset(size.width, endY))
    }
}

@Composable
internal fun AttendanceCard(
    rows: List<AttendanceSummary>,
    global: Double?,
    hasData: Boolean,
    loading: Boolean = false,
    modifier: Modifier = Modifier,
    metrics: DashMetrics = DashMetrics.Expanded,
) {
    val palette = LocalGlassPalette.current
    // Tarjeta del diseño: 436 x 270; filas de 28 px, barra de 96 x 8.
    DesktopCard(modifier, radius = dashCardRadius, padding = metrics.padding) {
        Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
            DashCardTitle(
                "Tu asistencia",
                Modifier.weight(1f),
                fontSize = metrics.cardTitle,
                lineHeight = metrics.cardTitleLine,
            )
            DashChip(verticalPadding = 4.dp) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(palette.info))
                DashChipText(global?.let { "Global ${decimalDot(it, 1)} %" } ?: "Global —")
            }
        }
        Spacer(Modifier.height(32.dp))
        when {
            !hasData && loading ->
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    repeat(4) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Spacer(
                                Modifier.weight(1f)
                                    .height(12.dp)
                                    .background(palette.muted.copy(alpha = .16f), CircleShape)
                            )
                            Spacer(
                                Modifier.width(metrics.attendanceBarWidth)
                                    .height(metrics.attendanceBarHeight)
                                    .background(palette.muted.copy(alpha = .16f), CircleShape)
                            )
                            Spacer(
                                Modifier.width(44.dp)
                                    .height(12.dp)
                                    .background(palette.muted.copy(alpha = .16f), CircleShape)
                            )
                        }
                    }
                }
            !hasData ->
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopStart) {
                    DesktopEmpty("Asistencias sin datos.")
                }
            rows.isEmpty() ->
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopStart) {
                    DesktopEmpty("Sin cursos del período para mostrar asistencia.")
                }
            else ->
                Column(Modifier.fillMaxWidth().weight(1f)) {
                    rows.forEachIndexed { index, row ->
                        Row(
                            Modifier.fillMaxWidth().height(metrics.attendanceRowHeight),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                Modifier.size(8.dp)
                                    .clip(CircleShape)
                                    .background(desktopCourseAccent(index))
                            )
                            Text(
                                compactCourseLabel(row.course),
                                Modifier.weight(1f),
                                color = palette.muted,
                                fontSize = 13.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            DesktopProgress(
                                fraction = ((row.percentage ?: 0.0) / 100.0).toFloat(),
                                color = desktopCourseAccent(index),
                                height = metrics.attendanceBarHeight,
                                modifier = Modifier.width(metrics.attendanceBarWidth),
                            )
                            Text(
                                row.percentage?.let { "${decimalDot(it, 1)} %" } ?: "—",
                                Modifier.width(44.dp),
                                color = palette.muted,
                                fontSize = 13.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                            )
                            Text(
                                // Con registros se cuentan las faltas reales; sin
                                // clases dictadas el curso sigue en 0 faltas.
                                if (row.hasRecords) "${row.absences} faltas" else "0 faltas",
                                Modifier.width(44.dp),
                                color = palette.muted,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                textAlign = TextAlign.End,
                                maxLines = 1,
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
    metrics: DashMetrics = DashMetrics.Expanded,
) {
    val palette = LocalGlassPalette.current
    // Tarjeta del diseño: 360 x 478; próxima clase 312 x 122 y filas de 66 px.
    DesktopCard(modifier, radius = dashCardRadius, padding = metrics.padding) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                DashCardTitle(
                    "Clases de hoy",
                    fontSize = metrics.cardTitle,
                    lineHeight = metrics.cardTitleLine,
                )
                DashCardSubtitle(
                    when {
                        !hasSchedule -> "Horario sin datos"
                        classes.isEmpty() -> "${institutionDateLabel(date)} · sin clases"
                        else ->
                            "${institutionDateLabel(date)} · ${classes.size} " +
                                (if (classes.size == 1) "clase" else "clases")
                    }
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
            !hasSchedule ->
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopStart) {
                    DesktopEmpty("El horario se mostrará cuando Intranet lo publique.")
                }
            classes.isEmpty() ->
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopStart) {
                    DesktopEmpty("No hay clases programadas para hoy.")
                }
            focus != null -> {
                FocusClassCard(focus, now)
                Spacer(Modifier.height(14.dp))
                Column(
                    Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    classes
                        .filter { it !== focus }
                        .take(3)
                        .forEachIndexed { index, row ->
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
    Column(
        Modifier.fillMaxWidth()
            .height(122.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(palette.cardBottom, palette.accentSoft)))
            .border(BorderStroke(0.75.dp, palette.cardBorder), RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Top),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DashChip(background = palette.card.copy(alpha = 0.65f), verticalPadding = 5.dp) {
                DeskIcon(DeskIconKind.CLOCK, Modifier.size(12.dp), palette.muted)
                Text(
                    status,
                    color = palette.muted,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            Text(
                if (status == "Finalizada") "Última clase" else "Próxima clase",
                color = palette.muted,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
        Text(
            courseDisplayName(row.course),
            color = palette.strong,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DeskIcon(DeskIconKind.CLOCK, Modifier.size(14.dp), palette.muted)
                Text(
                    "${row.startTime} – ${row.endTime}",
                    color = palette.muted,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DeskIcon(DeskIconKind.PIN, Modifier.size(14.dp), palette.muted)
                Text(
                    row.detail.takeIf { it.isNotBlank() } ?: "Aula sin datos",
                    color = palette.muted,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
        Modifier.fillMaxWidth()
            .height(66.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(3.dp)
                .height(50.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(desktopCourseAccent(index))
        )
        Column(Modifier.weight(1f).padding(start = 14.dp, top = 8.dp, bottom = 8.dp)) {
            Text(
                "${row.startTime} – ${row.endTime}",
                color = palette.muted,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                courseDisplayName(row.course),
                color = palette.muted,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                row.detail.takeIf { it.isNotBlank() } ?: "Aula sin datos",
                color = palette.faint,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                maxLines = 1,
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
        if (status == "Finalizada")
            DeskIcon(DeskIconKind.CHECK_CIRCLE, Modifier.size(11.dp), palette.muted)
        DashChipText(status, if (status == "En curso") palette.accent else palette.muted)
    }
}

/* ---------------------------------- Pendientes --------------------------------- */

@Composable
internal fun PendingCard(
    tasks: List<AcademicTask>?,
    tasksKnown: Boolean,
    refreshing: Boolean = false,
    partial: Boolean,
    courses: List<CourseSummary>,
    classRow: AcademicClass?,
    now: Instant,
    onCalendar: () -> Unit,
    modifier: Modifier = Modifier,
    /** Los 7 días de la semana actual; vacío en las stories que solo prueban pendientes. */
    weekDays: List<WeekDayCell> = emptyList(),
    weekRange: String? = null,
    metrics: DashMetrics = DashMetrics.Expanded,
) {
    val palette = LocalGlassPalette.current
    // Día elegido en la franja: filtra "Mis pendientes y eventos" en el mismo
    // sitio y se marca como activo. La franja no navega al calendario.
    var selectedDay by remember(weekDays) { mutableStateOf<String?>(null) }
    val todayIso = weekDays.firstOrNull { it.isToday }?.date
    val selectedLabel = selectedDay?.let { date ->
        weekDays.firstOrNull { it.date == date }?.let { "${it.label} ${it.day}" }
    }
    val visibleTasks =
        remember(tasks, selectedDay) {
            if (selectedDay == null) tasks
            else
                tasks?.filter { task ->
                    task.dueAtEpochSeconds?.let(::institutionDate) == selectedDay
                }
        }
    val classVisible = classRow != null && (selectedDay == null || selectedDay == todayIso)
    // En expandido caben 2 tareas + la clase de hoy; filtrado por día y apilado,
    // 2 filas para no sacar el resto del alto de la tarjeta.
    val limit =
        if (classVisible || selectedDay != null || metrics.breakpoint != DashBreakpoint.Expanded) 2
        else 3
    val shownTasks = visibleTasks?.take(limit).orEmpty()
    val personalCount = visibleTasks?.size ?: 0
    val eventCount = if (classVisible) 1 else 0
    val loading = refreshing && !tasksKnown
    val counts =
        if (loading) selectedLabel ?: "Consultando entregas…"
        else if (!tasksKnown) "Entregas sin confirmar"
        else if (selectedLabel != null) {
            buildString {
                append(personalCount)
                    .append(if (personalCount == 1) " pendiente" else " pendientes")
                append(" · ").append(selectedLabel)
            }
        } else {
            buildString {
                append(personalCount).append(if (personalCount == 1) " personal" else " personales")
                append(" · ")
                    .append(eventCount)
                    .append(if (eventCount == 1) " evento" else " eventos")
                if (partial) append(" · lista parcial")
            }
        }

    // Tarjeta del diseño: 895 x 478, radio 24, contenido a 23.25; franja de días de
    // 100 px (7 x 113 + 9 de separación) y 18 px hasta el título de 16/24.
    DesktopCard(modifier, radius = dashCardRadius, padding = metrics.padding) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                DashCardTitle(
                    "Tu semana",
                    fontSize = metrics.cardTitle,
                    lineHeight = metrics.cardTitleLine,
                )
                Text(
                    weekRange?.let { "$it · Entregas y eventos" }
                        ?: if (partial) "Lista parcial · Moodle, Intranet y universidad"
                        else "Moodle, Intranet y universidad",
                    color = palette.muted,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            Row(
                Modifier.clickable(role = Role.Button, onClick = onCalendar).semantics {
                    contentDescription = "Ver calendario"
                }
            ) {
                DashChip(verticalPadding = 4.dp) {
                    DashChipText(
                        tasks?.let { "${it.size}${if (partial) "+" else ""} por hacer" }
                            ?: if (loading) "…" else "Sin datos"
                    )
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        if (weekDays.isNotEmpty()) {
            WeekStrip(
                days = weekDays,
                selectedDate = selectedDay,
                onSelect = { date -> selectedDay = if (selectedDay == date) null else date },
            )
            Spacer(Modifier.height(18.dp))
        }
        val groups = org.basadrito.app.feature.tools.ToolAvailability.COMMUNITIES
        Row(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            PendingListColumn(
                tasks = visibleTasks,
                shownTasks = shownTasks,
                loading = loading,
                counts = counts,
                partial = partial,
                courses = courses,
                classRow = if (classVisible) classRow else null,
                now = now,
                rowHeight = metrics.listRowHeight,
                dayLabel = selectedLabel,
                onClearDay = { selectedDay = null },
                modifier =
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
            )
            if (groups) GroupPendingColumn(Modifier.weight(1f))
        }
    }
}

/** Columna "Mis pendientes y eventos": título, recuento y filas del día. */
@Composable
private fun PendingListColumn(
    tasks: List<AcademicTask>?,
    shownTasks: List<AcademicTask>,
    loading: Boolean,
    counts: String,
    partial: Boolean,
    courses: List<CourseSummary>,
    classRow: AcademicClass?,
    now: Instant,
    rowHeight: Dp,
    modifier: Modifier = Modifier,
    /** Etiqueta del día filtrado ("VIE 22"); null muestra la semana completa. */
    dayLabel: String? = null,
    onClearDay: (() -> Unit)? = null,
) {
    val palette = LocalGlassPalette.current
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DashSectionTitle("Mis pendientes y eventos", Modifier.weight(1f))
            if (dayLabel != null && onClearDay != null) {
                // Vuelve a la lista de toda la semana sin salir de la tarjeta.
                DashChip(
                    modifier =
                        Modifier.clickable(role = Role.Button, onClick = onClearDay).semantics {
                            contentDescription = "Ver toda la semana"
                        },
                    verticalPadding = 4.dp,
                ) {
                    DashChipText("Ver toda la semana")
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            counts,
            color = palette.muted,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(10.dp))
        when {
            loading -> {
                LoadingRows(if (classRow == null) 2 else 1)
                if (classRow != null) ClassAgendaRow(classRow, now, rowHeight)
            }
            tasks == null -> {
                DesktopEmpty("Las tareas aún no están disponibles.")
                if (classRow != null) ClassAgendaRow(classRow, now, rowHeight)
            }
            shownTasks.isEmpty() ->
                DesktopEmpty(
                    when {
                        dayLabel != null -> "Sin pendientes para ${dayLabel.lowercase()}."
                        partial -> "No se pudo confirmar la lista completa."
                        else -> "No hay tareas pendientes."
                    }
                )
            else ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    shownTasks.forEachIndexed { index, task ->
                        PendingRow(
                            task = task,
                            course = courses.firstOrNull { it.id == task.courseId },
                            now = now,
                            accent =
                                when {
                                    task.dueAtEpochSeconds?.let { it <= now.epochSeconds } ==
                                        true -> palette.warning
                                    else -> desktopCourseAccent(index)
                                },
                            height = rowHeight,
                        )
                    }
                    if (classRow != null) {
                        ClassAgendaRow(classRow, now, rowHeight)
                    }
                }
        }
    }
}

@Composable
private fun GroupPendingColumn(modifier: Modifier = Modifier) {
    val palette = LocalGlassPalette.current
    // En el volcado la columna es un contenedor de 412 x 252 sin relleno: el
    // título arranca 6 px por debajo del de la izquierda y el cuerpo a 26.
    Column(modifier.padding(top = 6.dp)) {
        Text(
            "Pendientes grupales",
            color = palette.strong,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "0 por coordinar",
            color = palette.muted,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            maxLines = 1,
        )
        Spacer(Modifier.height(26.dp))
        DesktopEmpty("Sin equipos conectados. Este panel no recibe trabajo en equipo todavía.")
    }
}

/* ------------------------------ Franja de la semana ---------------------------- */

/** Un día de la franja: 113 x 100, radio 16, padding vertical 8 y gap interno 2. */
internal data class WeekDayCell(
    val date: String,
    val label: String,
    val day: String,
    val caption: String,
    val activities: Int,
    val isToday: Boolean,
    val isWeekend: Boolean,
)

@Composable
private fun WeekStrip(
    days: List<WeekDayCell>,
    selectedDate: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth().height(100.dp)) {
        // Si la franja no da para 76 dp por día (p. ej. "Tu semana" a media
        // anchura), la tarjeta se compacta: sin subtítulo y con cifra menor.
        val perDay =
            (maxWidth - 9.dp * (days.size - 1).coerceAtLeast(0)) / days.size.coerceAtLeast(1)
        val compact = perDay < 76.dp
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            days.forEach { day ->
                WeekDayCard(
                    day = day,
                    // El día de hoy se marca si no hay otro filtro; el elegido, siempre.
                    active = day.date == selectedDate || (selectedDate == null && day.isToday),
                    onSelect = { onSelect(day.date) },
                    compact = compact,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

/** Tarjeta de día pulsable: no navega, filtra "Mis pendientes y eventos" al día con [onSelect]. */
@Composable
private fun WeekDayCard(
    day: WeekDayCell,
    active: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val palette = LocalGlassPalette.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(16.dp)
    val background =
        when {
            active -> SolidColor(palette.accent)
            day.activities > 0 ->
                Brush.verticalGradient(listOf(palette.accentSoft, palette.cardBottom))
            else -> SolidColor(palette.base)
        }
    val labelColor =
        when {
            active -> palette.onAccent
            day.isWeekend && day.activities == 0 -> palette.faint
            else -> palette.muted
        }
    val numberColor =
        when {
            active -> palette.onAccent
            day.isWeekend && day.activities == 0 -> palette.faint
            else -> palette.strong
        }
    val captionColor =
        when {
            active -> palette.onAccent
            day.activities == 0 -> palette.faint
            else -> palette.muted
        }
    Box(
        modifier
            .clip(shape)
            .background(background)
            .hoverable(interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = "Filtrar pendientes del día",
                onClick = onSelect,
            )
            .semantics {
                contentDescription =
                    "${day.label} ${day.day}, ${day.caption}. " +
                        "Filtrar los pendientes de este día"
                selected = active
            }
    ) {
        if (hovered || pressed) {
            Box(
                Modifier.matchParentSize()
                    .background(Color.White.copy(alpha = if (pressed) 0.16f else 0.07f))
            )
        }
        Column(
            Modifier.fillMaxSize().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                day.label,
                color = labelColor,
                fontSize = if (compact) 10.sp else 12.sp,
                lineHeight = if (compact) 13.sp else 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            Text(
                day.day,
                color = numberColor,
                fontSize = if (compact) 18.sp else 24.sp,
                lineHeight = if (compact) 22.sp else 32.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            if (day.activities > 0) {
                Box(
                    Modifier.size(5.dp)
                        .clip(CircleShape)
                        .background(if (active) palette.onAccent else palette.info)
                )
            }
            if (!compact) {
                Text(
                    day.caption,
                    color = captionColor,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                )
            }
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
    height: Dp = 56.dp,
) {
    val palette = LocalGlassPalette.current
    Row(
        Modifier.fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.accentSoft)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.width(4.dp).height(30.dp).clip(RoundedCornerShape(2.dp)).background(accent))
        Text(
            task.dueAtEpochSeconds?.let { shortInstitutionDate(it) } ?: "—",
            Modifier.width(44.dp),
            color = palette.muted,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        Column(Modifier.weight(1f)) {
            Text(
                task.name,
                color = palette.strong,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${course?.let { compactCourseLabel(it.name) } ?: "Aula virtual"} · ${dueLabel(task, now)}",
                color = palette.muted,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(2.dp))
        SourceChip("Moodle")
    }
}

@Composable
internal fun ClassAgendaRow(row: AcademicClass, now: Instant, height: Dp = 56.dp) {
    val palette = LocalGlassPalette.current
    Row(
        Modifier.fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.track.copy(alpha = 0.30f))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.width(4.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(palette.info)
        )
        Text(
            shortInstitutionDate(now.epochSeconds),
            Modifier.width(44.dp),
            color = palette.muted,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        Column(Modifier.weight(1f)) {
            Text(
                courseDisplayName(row.course),
                color = palette.strong,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(
                        "${row.startTime} – ${row.endTime}",
                        row.detail.takeIf { it.isNotBlank() },
                    )
                    .joinToString(" · "),
                color = palette.muted,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                maxLines = 1,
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

private val weekDayLabels = listOf("LUN", "MAR", "MIÉ", "JUE", "VIE", "SÁB", "DOM")
private val monthNames =
    listOf(
        "enero",
        "febrero",
        "marzo",
        "abril",
        "mayo",
        "junio",
        "julio",
        "agosto",
        "septiembre",
        "octubre",
        "noviembre",
        "diciembre",
    )

/** Lunes de la semana civil de [today], restando el índice del día (0 = lunes). */
private fun weekStart(today: String): String {
    val epoch =
        runCatching { Instant.parse("${today}T00:00:00Z").epochSeconds }.getOrNull() ?: return today
    val mondayIndex = (((epoch / 86_400L + 3) % 7 + 7) % 7)
    return Instant.fromEpochSeconds(epoch - mondayIndex * 86_400L).toString().take(10)
}

/**
 * Los 7 días de la semana actual derivados de [today]: se cuentan las clases del horario y las
 * tareas pendientes por fecha civil de la institución. Sin horario ni tareas el día queda en "Sin
 * pendientes"; no se rellenan datos.
 */
internal fun weeklyAgenda(
    classes: List<AcademicClass>?,
    tasks: List<AcademicTask>?,
    courses: List<CourseSummary>,
    today: String,
): List<WeekDayCell> {
    val start =
        runCatching { Instant.parse("${weekStart(today)}T00:00:00Z").epochSeconds }.getOrNull()
            ?: return emptyList()
    val dueDates =
        tasks
            .orEmpty()
            .filter { it.pending == true }
            .mapNotNull { task -> task.dueAtEpochSeconds?.let(::institutionDate) }
    return (0..6).map { offset ->
        val date = Instant.fromEpochSeconds(start + offset * 86_400L).toString().take(10)
        val classCount = if (classes == null) 0 else classesForDate(classes, courses, date).size
        val taskCount = if (tasks == null) 0 else dueDates.count { it == date }
        val total = classCount + taskCount
        WeekDayCell(
            date = date,
            label = weekDayLabels[offset],
            day = date.takeLast(2).trimStart('0').ifEmpty { "0" },
            caption =
                when (total) {
                    0 -> "Sin pendientes"
                    1 -> "1 actividad"
                    else -> "$total actividades"
                },
            activities = total,
            isToday = date == today,
            isWeekend = offset >= 5,
        )
    }
}

/** Rango del diseño ("9-15 de noviembre"); cambia de mes cuando la semana lo cruza. */
internal fun weekRangeLabel(days: List<WeekDayCell>): String? {
    val first = days.firstOrNull()?.date ?: return null
    val last = days.lastOrNull()?.date ?: return null
    val from = CalendarMonth.containing(first)
    val to = CalendarMonth.containing(last)
    val fromDay = first.takeLast(2).toInt()
    val toDay = last.takeLast(2).toInt()
    return if (from.year == to.year && from.month == to.month) {
        "$fromDay-$toDay de ${monthNames[from.month - 1]}"
    } else {
        "$fromDay de ${monthNames[from.month - 1]} - $toDay de ${monthNames[to.month - 1]}"
    }
}

private fun classesForDate(
    rows: List<AcademicClass>?,
    courses: List<CourseSummary>,
    date: String,
): List<AcademicClass> =
    rows
        .orEmpty()
        .filter { row -> row.startIso.take(10) == date }
        .filter { row -> courses.count { matchesAcademicCourse(it, row.course) } == 1 }
        .sortedWith(compareBy({ it.startTime }, { it.endTime }))

private fun hasBothUnits(detail: CourseGradeDetail): Boolean =
    gradeValue(detail.units.getOrNull(0)?.total) != null &&
        gradeValue(detail.units.getOrNull(1)?.total) != null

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
        return listOfNotNull(if (word.length <= 9) word else word.take(7) + ".", suffix)
            .joinToString(" ")
    }
    val first = main.first()
    val second = main[1]
    val head =
        if (second.length <= 4) "${first.take(3)}. $second" else "${first.first()}${second.first()}"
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
