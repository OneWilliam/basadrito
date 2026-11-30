package org.basadrito.app.feature.dashboard

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.time.Clock
import kotlinx.coroutines.delay
import org.basadrito.app.designsystem.*
import org.basadrito.app.domain.academic.AcademicClass
import org.basadrito.app.domain.academic.CourseGradeDetail
import org.basadrito.app.domain.academic.CreditProgress
import org.basadrito.app.domain.academic.matchesAcademicCourse
import org.basadrito.app.domain.auth.AccessMode
import org.basadrito.app.domain.auth.PortalAccess
import org.basadrito.app.domain.calendar.institutionDate
import org.basadrito.app.domain.courses.CourseSummary

/**
 * Dashboard de Inicio: escritorio y móvil dibujan las mismas tarjetas del diseño. En móvil cada
 * tarjeta ocupa el ancho completo dentro de una columna con scroll; los cursos siguen perteneciendo
 * a Cursos.
 */
@Composable
fun HomeRoute(
    access: PortalAccess,
    createViewModel: () -> DashboardViewModel,
    onCourses: () -> Unit,
    onCalendar: () -> Unit = onCourses,
) {
    val model: DashboardViewModel = viewModel { createViewModel() }
    val state by model.state.collectAsStateWithLifecycle()
    val academic by model.academicState.collectAsStateWithLifecycle()
    val grades by model.grades.collectAsStateWithLifecycle()
    val scroll = rememberScrollState()
    // Observa solo el cambio de cabecera, no cada píxel del scroll.
    val scrolled by remember { derivedStateOf { scroll.value > 0 } }
    var now by remember { mutableStateOf(Clock.System.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            now = Clock.System.now()
        }
    }
    val name =
        access.student.fullName
            .trim()
            .substringBefore(' ')
            .lowercase()
            .replaceFirstChar { it.uppercase() }
            .ifBlank { "estudiante" }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Las notas alimentan el bloque de rendimiento en los dos tamaños.
        LaunchedEffect(state.courses, state.updatedAtMillis, academic.isRefreshing) {
            if (!academic.isRefreshing) model.loadGrades(state.courses)
        }
        // En escritorio manda la plataforma, no el ancho: Windows/macOS/Linux siempre
        // usan riel + topbar de escritorio. El umbral solo aplica en móvil/tablet.
        if (isDesktopPlatform || maxWidth >= 840.dp) {
            val palette = LocalGlassPalette.current
            Column(Modifier.fillMaxSize()) {
                if (
                    state.errorMessage != null ||
                        state.refreshFailed ||
                        access.mode == AccessMode.LOCAL_ONLY
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            state.errorMessage
                                ?: if (access.mode == AccessMode.LOCAL_ONLY)
                                    "Sin conexión · lectura local de esta cuenta"
                                else "No se pudo actualizar · mostrando datos guardados",
                            Modifier.weight(1f),
                            color =
                                if (access.mode == AccessMode.LOCAL_ONLY) palette.muted
                                else palette.warning,
                            fontSize = 12.sp,
                        )
                        if (access.mode != AccessMode.LOCAL_ONLY)
                            TextButton({ model.loadCourses() }, enabled = !state.isLoading) {
                                Text("Reintentar", color = palette.muted, fontSize = 12.sp)
                            }
                    }
                }
                HomeDesktop(
                    modifier = Modifier.weight(1f),
                    name = name,
                    feed = academic,
                    courses = state.courses,
                    grades = grades,
                    now = now,
                    onCourses = onCourses,
                    onCalendar = onCalendar,
                    onRefresh = { model.loadCourses() },
                    canRefresh = access.mode != AccessMode.LOCAL_ONLY,
                )
            }
        } else {
            // Compacto (<600) y medio (600-840) comparten la columna apilada; cambian las
            // medidas de la tabla del diseño (altos, tipografía y barras).
            val metrics = if (maxWidth < 600.dp) DashMetrics.Compact else DashMetrics.Medium
            val palette = LocalGlassPalette.current
            val date = institutionDate(now.epochSeconds)
            val week =
                remember(state.courses, now) { academicWeek(state.courses, now.epochSeconds) }
            val period =
                remember(state.courses) {
                    state.courses.mapNotNull(::coursePeriod).distinct().singleOrNull()
                }
            val gradeList = grades?.getOrNull().orEmpty()
            val average = remember(gradeList) { weightedAverage(gradeList) }
            val points = remember(gradeList) { unitPerformance(gradeList) }
            val unitOneAverage = remember(gradeList) { weightedUnitAverage(gradeList, 0) }
            val unitTwoAverage = remember(gradeList) { weightedUnitAverage(gradeList, 1) }
            val delta = average.value?.let { total -> unitOneAverage?.let { total - it } }
            val todayClasses =
                remember(state.courses, academic.snapshot.classes, date) {
                    classesOnDate(academic.snapshot.classes, state.courses, date)
                }
            val focusClass =
                remember(todayClasses, now) {
                    // En curso o por empezar; si el día ya terminó, la última clase.
                    todayClasses.firstOrNull { row ->
                        civilClassInstant(row.endIso)?.let { it > now } ?: true
                    } ?: todayClasses.lastOrNull()
                }
            val attendanceRows = academic.snapshot.attendance
            // Sin registros de Intranet la tarjeta lista los cursos del período con "—".
            val attendance =
                remember(attendanceRows, state.courses) {
                    attendanceSummaries(attendanceRows, limit = 5, courses = state.courses)
                }
            val globalPercent = remember(attendanceRows) { globalAttendance(attendanceRows) }
            val pending =
                remember(academic.snapshot.tasks) {
                    academic.snapshot.tasks
                        ?.filter { it.pending == true }
                        ?.sortedBy { it.dueAtEpochSeconds ?: Long.MAX_VALUE }
                }
            val weekDays =
                remember(state.courses, academic.snapshot.classes, academic.snapshot.tasks, date) {
                    weeklyAgenda(
                        academic.snapshot.classes,
                        academic.snapshot.tasks,
                        state.courses,
                        date,
                    )
                }
            val unitOneClosed = week?.let { it.first > it.second / 2 } ?: false
            val unitTwoClosed = week?.let { it.first >= it.second } ?: false
            FeatureScreen(
                "Hola, $name",
                subtitle = institutionDateLabel(date),
                scrolled = scrolled,
                home = true,
            ) {
                Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                    // El velo y el hueco de 95 dp dejan la primera tarjeta bajo el saludo
                    // de la cabecera del shell: aquí no se dibuja cabecera ni campana.
                    Box(Modifier.fillMaxWidth()) {
                        FeatureBackdrop(Modifier.matchParentSize(), home = true)
                        Column(
                            Modifier.widthIn(max = 720.dp)
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                                .padding(start = 20.dp, end = 20.dp, top = 95.dp, bottom = 4.dp)
                        ) {
                            WeekCard(
                                week,
                                period,
                                metrics,
                                Modifier.fillMaxWidth().height(metrics.rowOneHeight),
                            )
                        }
                    }
                    Column(
                        Modifier.widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .align(Alignment.CenterHorizontally)
                            .padding(horizontal = 20.dp)
                            .padding(top = 16.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(metrics.gap),
                    ) {
                        if (
                            state.errorMessage != null ||
                                state.refreshFailed ||
                                access.mode == AccessMode.LOCAL_ONLY
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    state.errorMessage
                                        ?: if (access.mode == AccessMode.LOCAL_ONLY)
                                            "Sin conexión · lectura local de esta cuenta"
                                        else "No se pudo actualizar · mostrando datos guardados",
                                    Modifier.weight(1f),
                                    color =
                                        if (access.mode == AccessMode.LOCAL_ONLY) palette.muted
                                        else palette.warning,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                )
                                if (access.mode != AccessMode.LOCAL_ONLY) {
                                    TextButton(
                                        { model.loadCourses() },
                                        enabled = !state.isLoading,
                                    ) {
                                        Text("Reintentar", color = palette.muted, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                        AttendanceCard(
                            rows = attendance,
                            global = globalPercent,
                            hasData = attendanceRows != null,
                            modifier = Modifier.fillMaxWidth().height(metrics.attendanceHeight),
                            metrics = metrics,
                        )
                        PendingCard(
                            tasks = pending,
                            tasksKnown = academic.snapshot.tasks != null,
                            partial = academic.tasksPartial || academic.hasUnknownTaskStatus,
                            courses = state.courses,
                            classRow = focusClass,
                            now = now,
                            onCalendar = onCalendar,
                            modifier = Modifier.fillMaxWidth().height(metrics.rowTwoHeight),
                            weekDays = weekDays,
                            weekRange = weekRangeLabel(weekDays),
                            metrics = metrics,
                        )
                        TodayClassesCard(
                            date = date,
                            period = period,
                            classes = todayClasses,
                            hasSchedule = academic.snapshot.classes != null,
                            focus = focusClass,
                            now = now,
                            modifier = Modifier.fillMaxWidth().height(metrics.todayHeight),
                            metrics = metrics,
                        )
                        PerformanceSection(
                            average = average.value,
                            unitOneAverage = unitOneAverage,
                            unitTwoAverage = unitTwoAverage,
                            delta = delta,
                            grades = grades,
                            points = points,
                            period = period,
                            credits = academic.snapshot.credits,
                            comparison = points.take(5),
                            unitOneClosed = unitOneClosed,
                            unitTwoClosed = unitTwoClosed,
                            metrics = metrics,
                        )
                        RecentPeopleCard(
                            metrics,
                            Modifier.fillMaxWidth().height(metrics.peopleHeight),
                        )
                        if (access.mode != AccessMode.LOCAL_ONLY) {
                            TextButton(
                                { model.loadCourses() },
                                enabled = !state.isLoading && !academic.isRefreshing,
                            ) {
                                Text("Actualizar datos", fontSize = 12.sp)
                            }
                        }
                        PersonalTasks(model)
                    }
                }
            }
        }
    }
}

/**
 * Bloque "Rendimiento académico" del nodo móvil: promedio, notas por curso, avance curricular y
 * banda de unidades dentro de una sola tarjeta, en el mismo orden que la rejilla compacta de
 * [HomeDesktop]. Los cuatro bloques son los internal de HomeDesktop; el contenedor se compone aquí
 * porque la tarjeta equivalente de escritorio no se expone fuera de su archivo.
 */
@Composable
private fun PerformanceSection(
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
    val palette = LocalGlassPalette.current
    DesktopCard(modifier.fillMaxWidth(), radius = 24.dp, padding = metrics.padding) {
        Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Rendimiento académico",
                Modifier.weight(1f),
                color = palette.strong,
                fontSize = metrics.cardTitle,
                lineHeight = metrics.cardTitleLine,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            period?.let {
                Text(
                    "Semestre $it",
                    color = palette.muted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(metrics.gap))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(metrics.gap)) {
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
            CreditCard(credits, Modifier.fillMaxWidth().height(metrics.creditHeight), metrics)
        }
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

/** Clases del horario de [date]; HomeDesktop la mantiene privada en su archivo. */
private fun classesOnDate(
    rows: List<AcademicClass>?,
    courses: List<CourseSummary>,
    date: String,
): List<AcademicClass> =
    rows
        .orEmpty()
        .filter { row -> row.startIso.take(10) == date }
        .filter { row -> courses.count { matchesAcademicCourse(it, row.course) } == 1 }
        .sortedWith(compareBy({ it.startTime }, { it.endTime }))

/** Nota media de una unidad ponderada por créditos, igual que en escritorio. */
private fun weightedUnitAverage(grades: List<CourseGradeDetail>, unitIndex: Int): Double? {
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
