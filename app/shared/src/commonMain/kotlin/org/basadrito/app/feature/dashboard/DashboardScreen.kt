package org.basadrito.app.feature.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.time.Clock
import org.basadrito.app.designsystem.*
import org.basadrito.app.domain.academic.*
import org.basadrito.app.domain.calendar.institutionToday
import org.basadrito.app.domain.courses.CourseSource
import org.basadrito.app.domain.courses.CourseSummary

@Composable
fun DashboardScreen(
    courses: List<CourseSummary>,
    isLoading: Boolean,
    errorMessage: String?,
    onRetry: () -> Unit,
    sessionRemembered: Boolean = true,
    onBack: () -> Unit = {},
    snapshotState: DashboardUiState = DashboardUiState(),
    localOnly: Boolean = false,
    academic: AcademicFeed = AcademicFeed(),
    grades: Result<List<CourseGradeDetail>>? = null,
    onCourse: (Int) -> Unit = {},
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("Todos") }
    var gridView by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(academic.tasksPartial, academic.hasUnknownTaskStatus) {
        if ((academic.tasksPartial || academic.hasUnknownTaskStatus) && filter == "Con pendientes")
            filter = "Todos"
    }
    val today = institutionToday()
    val todayIds =
        remember(courses, academic.snapshot.classes, today) {
            courses
                .filter { course ->
                    matchingCourseClasses(course, courses, academic.snapshot.classes)?.any {
                        it.startIso.take(10) == today
                    } == true
                }
                .map { it.id }
                .toSet()
        }
    val pendingIds =
        remember(academic.snapshot.tasks) {
            academic.snapshot.tasks
                .orEmpty()
                .filter { it.pending == true }
                .map { it.courseId }
                .toSet()
        }
    val filtered =
        remember(courses, query, academic.snapshot.teachers, filter, todayIds, pendingIds) {
            courses
                .filter {
                    it.name.contains(query, ignoreCase = true) ||
                        it.shortName.contains(query, ignoreCase = true) ||
                        academic.snapshot.teachers
                            ?.get(it.id)
                            ?.contains(query, ignoreCase = true) == true
                }
                .filter {
                    when (filter) {
                        "Hoy" -> it.id in todayIds
                        "Con pendientes" -> it.id in pendingIds
                        else -> true
                    }
                }
        }
    val scroll = rememberLazyListState()
    val scrolled by remember {
        derivedStateOf {
            scroll.firstVisibleItemIndex > 0 || scroll.firstVisibleItemScrollOffset > 0
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 840.dp) {
            CoursesDesktop(
                courses = courses,
                filtered = filtered,
                query = query,
                onQuery = { query = it },
                filter = filter,
                onFilter = { filter = it },
                todayCount = todayIds.size,
                pendingCount = pendingIds.size,
                isLoading = isLoading,
                errorMessage = errorMessage,
                onRetry = onRetry,
                sessionRemembered = sessionRemembered,
                snapshotState = snapshotState,
                localOnly = localOnly,
                academic = academic,
                onCourse = onCourse,
                gridView = gridView,
                onGridView = { gridView = it },
                wide = maxWidth >= 1100.dp,
                grades = grades?.getOrNull().orEmpty(),
            )
        } else {
            FeatureScreen("Cursos", onBack, scrolled = scrolled) {
                LazyColumn(
                    Modifier.fillMaxSize()
                        .background(
                            if (LocalDarkAppearance.current) MaterialTheme.colorScheme.background
                            else Color(0xFFF3F3F5)
                        ),
                    state = scroll,
                    contentPadding = PaddingValues(top = 76.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "course-header") {
                        Box(Modifier.fillMaxWidth().height(112.dp)) {
                            FeatureBackdrop(
                                Modifier.fillMaxWidth()
                                    .wrapContentHeight(Alignment.Bottom, unbounded = true)
                                    .height(200.dp)
                            )
                            Column(
                                Modifier.fillMaxWidth()
                                    .padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(24.dp),
                            ) {
                                // El resumen "Semestre · N cursos · Semana" sobraba: el título ya
                                // dice
                                // Cursos y la semana vive en el dashboard.
                                Surface(
                                    shape = RoundedCornerShape(28.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                ) {
                                    BasicTextField(
                                        query,
                                        { query = it },
                                        singleLine = true,
                                        textStyle =
                                            TextStyle(
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontSize = 12.sp,
                                            ),
                                        modifier =
                                            Modifier.fillMaxWidth()
                                                .height(44.dp)
                                                .padding(horizontal = 14.dp),
                                        decorationBox = { field ->
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Text(
                                                    "⌕",
                                                    fontSize = 22.sp,
                                                    color =
                                                        MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Box(Modifier.weight(1f)) {
                                                    if (query.isEmpty())
                                                        Text(
                                                            "Buscar curso o docente",
                                                            fontSize = 12.sp,
                                                            color =
                                                                MaterialTheme.colorScheme
                                                                    .onSurfaceVariant,
                                                        )
                                                    field()
                                                }
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                    item(key = "course-status") {
                        val palette = LocalGlassPalette.current
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf("Todos", "Hoy", "Con pendientes").forEach { option ->
                                    val available =
                                        when (option) {
                                            "Hoy" -> academic.snapshot.classes != null
                                            "Con pendientes" ->
                                                academic.snapshot.tasks != null &&
                                                    !academic.tasksPartial &&
                                                    !academic.hasUnknownTaskStatus
                                            else -> true
                                        }
                                    val count =
                                        when (option) {
                                            "Hoy" -> todayIds.size
                                            "Con pendientes" -> pendingIds.size
                                            else -> courses.size
                                        }
                                    FilterChip(
                                        selected = filter == option,
                                        onClick = { filter = option },
                                        enabled = available,
                                        shape = RoundedCornerShape(20.dp),
                                        // Con la paleta nueva los chips tenían fondo igual al de la
                                        // tarjeta
                                        // y solo se veía el texto: se les da relleno y contorno
                                        // propios.
                                        border =
                                            BorderStroke(
                                                1.dp,
                                                if (filter == option) palette.accent
                                                else palette.cardBorder,
                                            ),
                                        colors =
                                            FilterChipDefaults.filterChipColors(
                                                containerColor = palette.card,
                                                labelColor = palette.muted,
                                                selectedContainerColor = palette.accent,
                                                selectedLabelColor = palette.onAccent,
                                                disabledContainerColor = palette.card,
                                                disabledLabelColor = palette.faint,
                                            ),
                                        label = {
                                            Text(
                                                "$option ${if (available) count else "—"}",
                                                fontSize = 11.sp,
                                            )
                                        },
                                    )
                                }
                            }
                            if (!sessionRemembered)
                                Text(
                                    "No se pudo recordar el acceso. Al volver a abrir la app tendrás que iniciar sesión.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                            AcademicDataStatus(snapshotState, localOnly)
                            AcademicWarnings(academic)
                            if (isLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                            if (errorMessage != null) {
                                TextButton(onRetry, enabled = !isLoading) { Text("Reintentar") }
                            }
                            if (!isLoading && errorMessage == null && filtered.isEmpty())
                                Text(
                                    if (query.isBlank())
                                        "No hay cursos disponibles en el aula virtual."
                                    else "No se encontraron cursos.",
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                        }
                    }
                    itemsIndexed(filtered, key = { _, course -> course.id }) { index, course ->
                        Box(Modifier.padding(horizontal = 16.dp)) {
                            CourseCard(
                                course,
                                index,
                                academic.snapshot,
                                courses,
                                onClick = { onCourse(course.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoursesDesktop(
    courses: List<CourseSummary>,
    filtered: List<CourseSummary>,
    query: String,
    onQuery: (String) -> Unit,
    filter: String,
    onFilter: (String) -> Unit,
    todayCount: Int,
    pendingCount: Int,
    isLoading: Boolean,
    errorMessage: String?,
    onRetry: () -> Unit,
    sessionRemembered: Boolean,
    snapshotState: DashboardUiState,
    localOnly: Boolean,
    academic: AcademicFeed,
    onCourse: (Int) -> Unit,
    gridView: Boolean,
    onGridView: (Boolean) -> Unit,
    wide: Boolean,
    grades: List<CourseGradeDetail>,
) {
    val palette = LocalGlassPalette.current
    val gradeList = grades
    val subtitle =
        if (isLoading && snapshotState.source == null) "Consultando cursos…"
        else courseSubtitle(courses, academic.snapshot.credits)
    Column(Modifier.fillMaxSize()) {
        DesktopPageHeader(
            title = "Mis cursos",
            subtitle = subtitle,
            actions = {
                ViewModeToggle(grid = gridView, onGrid = onGridView)
            },
        )
        Spacer(Modifier.height(18.dp))
        if (wide) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                DesktopSearchField(
                    query = query,
                    onQuery = onQuery,
                    placeholder = "Buscar curso o docente",
                    modifier =
                        Modifier.width(320.dp).semantics {
                            contentDescription = "Buscar curso o docente"
                        },
                    leading = { SearchIcon(Modifier.size(16.dp), palette.faint) },
                )
                Spacer(Modifier.width(14.dp))
                FilterPills(courses.size, todayCount, pendingCount, academic, filter, onFilter)
            }
        } else {
            DesktopSearchField(
                query = query,
                onQuery = onQuery,
                placeholder = "Buscar curso o docente",
                modifier =
                    Modifier.fillMaxWidth().semantics {
                        contentDescription = "Buscar curso o docente"
                    },
                leading = { SearchIcon(Modifier.size(16.dp), palette.faint) },
            )
            Spacer(Modifier.height(10.dp))
            FilterPills(courses.size, todayCount, pendingCount, academic, filter, onFilter)
        }
        Spacer(Modifier.height(12.dp))
        if (!sessionRemembered)
            DesktopNotice(
                "No se pudo recordar el acceso. Al volver a abrir la app tendrás que iniciar sesión.",
                palette.warning,
            )
        if (localOnly) DesktopNotice("Sin conexión · lectura local de esta cuenta", palette.muted)
        if (isLoading)
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = palette.accent,
                trackColor = palette.track,
            )
        if (errorMessage != null)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(errorMessage, Modifier.weight(1f), color = palette.warning, fontSize = 12.sp)
                TextButton(onRetry, enabled = !isLoading) {
                    Text("Reintentar", color = palette.muted, fontSize = 12.sp)
                }
            }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                !isLoading && filtered.isEmpty() -> EmptyCourses(query)
                gridView ->
                    CourseGrid(filtered, courses, academic, gradeList, wide) { onCourse(it) }
                else -> CourseList(filtered, courses, academic, gradeList) { onCourse(it) }
            }
        }
    }
}

@Composable
private fun FilterPills(
    total: Int,
    todayCount: Int,
    pendingCount: Int,
    academic: AcademicFeed,
    filter: String,
    onFilter: (String) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf("Todos", "Hoy", "Con pendientes").forEach { option ->
            val available =
                when (option) {
                    "Hoy" -> academic.snapshot.classes != null
                    "Con pendientes" ->
                        academic.snapshot.tasks != null &&
                            !academic.tasksPartial &&
                            !academic.hasUnknownTaskStatus
                    else -> true
                }
            val count =
                when (option) {
                    "Hoy" -> todayCount
                    "Con pendientes" -> pendingCount
                    else -> total
                }
            DesktopPill(
                label = "$option ${if (available) count else "—"}",
                selected = filter == option,
                enabled = available,
                height = 38.dp,
                onClick = { onFilter(option) },
            )
        }
    }
}

@Composable
private fun ViewModeToggle(grid: Boolean, onGrid: (Boolean) -> Unit) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.clip(shape)
            .background(palette.card)
            .border(BorderStroke(1.dp, palette.cardBorder), shape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ViewModeButton("Cuadrícula", DeskIconKind.GRID, active = grid) { onGrid(true) }
        ViewModeButton("Lista", DeskIconKind.LAYERS, active = !grid) { onGrid(false) }
    }
}

@Composable
private fun ViewModeButton(
    label: String,
    icon: DeskIconKind,
    active: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(50)
    val ink = if (active) palette.base else palette.muted
    Row(
        Modifier.height(32.dp)
            .clip(shape)
            .background(if (active) palette.strong else Color.Transparent)
            .clickable(onClick = onClick)
            .semantics {
                this.selected = active
                contentDescription = "$label${if (active) ", activada" else ""}"
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        DeskIcon(icon, Modifier.size(14.dp), ink)
        Text(
            label,
            color = ink,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun EmptyCourses(query: String) {
    val palette = LocalGlassPalette.current
    DesktopCard(Modifier.fillMaxWidth(), padding = 28.dp) {
        Text(
            if (query.isBlank()) "No hay cursos disponibles en el aula virtual."
            else "No se encontraron cursos.",
            color = palette.muted,
            fontSize = 13.sp,
        )
    }
}

/* ------------------------------- Cuadrícula ------------------------------- */

@Composable
private fun CourseGrid(
    filtered: List<CourseSummary>,
    allCourses: List<CourseSummary>,
    academic: AcademicFeed,
    grades: List<CourseGradeDetail>,
    wide: Boolean,
    onCourse: (Int) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = if (wide) 3 else (((maxWidth + 16.dp) / 316.dp).toInt()).coerceAtLeast(1)
        val free = (columns - filtered.size % columns) % columns
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            gridItemsIndexed(filtered, key = { _, course -> course.id }) { index, course ->
                CourseGridCard(course, index, allCourses, academic, grades) { onCourse(course.id) }
            }
            if (free in 1..2) {
                item(key = "semester-summary") {
                    SemesterSummary(
                        grades,
                        academic.snapshot,
                        modifier = Modifier.heightIn(min = 250.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CourseGridCard(
    course: CourseSummary,
    index: Int,
    allCourses: List<CourseSummary>,
    academic: AcademicFeed,
    grades: List<CourseGradeDetail>,
    onClick: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val accent = desktopCourseAccent(index)
    val classes =
        remember(course, academic.snapshot.classes, allCourses) {
            matchingCourseClasses(course, allCourses, academic.snapshot.classes)
        }
    val attendance =
        remember(course, academic.snapshot.attendance, allCourses) {
            uniqueCourseMatch(course, allCourses, academic.snapshot.attendance) { it.course }
        }
    val tasks =
        remember(course.id, academic.snapshot.tasks) {
            academic.snapshot.tasks?.filter { it.courseId == course.id }
        }
    val pending =
        remember(tasks, academic.tasksPartial) {
            if (academic.tasksPartial || tasks == null || tasks.any { it.pending == null }) null
            else tasks.count { it.pending == true }
        }
    val absences =
        attendance
            ?.takeIf { it.dictated > 0 && it.attended in 0..it.dictated }
            ?.let { it.dictated - it.attended }
    val cells = remember(course, grades, allCourses) { gradeCells(grades, course, allCourses) }
    val marks = remember(classes) { classes?.map { it.day }?.toSet().orEmpty() }
    GlassCard(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        radius = 22.dp,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                DesktopCourseGlyph(index, size = 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        courseDisplayName(course.name),
                        color = palette.strong,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        PinIcon(Modifier.size(11.dp), palette.faint)
                        Text(
                            courseMeta(course, classes, academic.snapshot),
                            color = palette.faint,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                DesktopIconCircle(
                    description = "Abrir ${courseDisplayName(course.name)}",
                    onClick = onClick,
                    size = 30.dp,
                    background = palette.card,
                ) {
                    DeskIcon(DeskIconKind.ARROW_UP_RIGHT, Modifier.size(14.dp), palette.muted)
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (classes != null) DesktopDayMarks(marks, accent)
                Spacer(Modifier.weight(1f))
                DeskIcon(DeskIconKind.CLOCK, Modifier.size(12.dp), palette.faint)
                Spacer(Modifier.width(4.dp))
                Text(
                    scheduleLabel(classes),
                    color = palette.muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NoteTile("Unidad 1", cells.unit1, accent, Modifier.weight(1f))
                NoteTile("Unidad 2", cells.unit2, accent, Modifier.weight(1f))
                NoteTile("Promedio", cells.average, accent, Modifier.weight(1f), emphasized = true)
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (pending != null) {
                    if (pending > 0)
                        StatusChip(
                            countLabel(pending, "pendiente", "pendientes"),
                            ChipTone.NEGATIVE,
                            DeskIconKind.CLOCK,
                        )
                    else StatusChip("Al día", ChipTone.POSITIVE, DeskIconKind.CHECK_CIRCLE)
                }
                if (absences != null)
                    StatusChip(countLabel(absences, "falta", "faltas"), ChipTone.NEUTRAL)
                if (pending == null && absences == null) StatusChip("Sin datos", ChipTone.NEUTRAL)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Asistencia", color = palette.faint, fontSize = 11.sp)
                Spacer(Modifier.width(10.dp))
                val percentage = attendance?.percentage
                DesktopProgress(
                    fraction = percentage?.toFloat()?.div(100f) ?: 0f,
                    color = attendanceTint(percentage),
                    modifier = Modifier.weight(1f),
                    height = 6.dp,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    percentage?.let { "${decimalText(it, 0)} %" } ?: "—",
                    color = palette.muted,
                    fontSize = 11.sp,
                )
            }
        }
    }
}

@Composable
private fun NoteTile(
    label: String,
    value: String?,
    accent: Color,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
) {
    val palette = LocalGlassPalette.current
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = if (emphasized) 0.17f else 0.09f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, color = palette.faint, fontSize = 10.sp, lineHeight = 13.sp, maxLines = 1)
        Text(
            value ?: "—",
            color = palette.strong,
            fontSize = 19.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/* ---------------------------------- Lista --------------------------------- */

@Composable
private fun CourseList(
    filtered: List<CourseSummary>,
    allCourses: List<CourseSummary>,
    academic: AcademicFeed,
    grades: List<CourseGradeDetail>,
    onCourse: (Int) -> Unit,
) {
    DesktopPanel(Modifier.fillMaxSize(), padding = 10.dp) {
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item(key = "course-columns") { CourseListHeader() }
            itemsIndexed(filtered, key = { _, course -> course.id }) { index, course ->
                CourseListRow(course, index, allCourses, academic, grades) { onCourse(course.id) }
            }
            item(key = "semester-summary") {
                SemesterSummary(
                    grades,
                    academic.snapshot,
                    wide = true,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun CourseListHeader() {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(2.6f)) { DesktopLabel("Curso") }
        Box(Modifier.weight(1.7f)) { DesktopLabel("Horario") }
        Box(Modifier.weight(0.7f), contentAlignment = Alignment.Center) { DesktopLabel("Unidad 1") }
        Box(Modifier.weight(0.7f), contentAlignment = Alignment.Center) { DesktopLabel("Unidad 2") }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { DesktopLabel("Promedio") }
        Box(Modifier.weight(1.8f)) { DesktopLabel("Asistencia") }
        Box(Modifier.weight(1.5f)) { DesktopLabel("Estado") }
        Spacer(Modifier.width(32.dp))
    }
}

@Composable
private fun CourseListRow(
    course: CourseSummary,
    index: Int,
    allCourses: List<CourseSummary>,
    academic: AcademicFeed,
    grades: List<CourseGradeDetail>,
    onClick: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val accent = desktopCourseAccent(index)
    val classes =
        remember(course, academic.snapshot.classes, allCourses) {
            matchingCourseClasses(course, allCourses, academic.snapshot.classes)
        }
    val attendance =
        remember(course, academic.snapshot.attendance, allCourses) {
            uniqueCourseMatch(course, allCourses, academic.snapshot.attendance) { it.course }
        }
    val tasks =
        remember(course.id, academic.snapshot.tasks) {
            academic.snapshot.tasks?.filter { it.courseId == course.id }
        }
    val pending =
        remember(tasks, academic.tasksPartial) {
            if (academic.tasksPartial || tasks == null || tasks.any { it.pending == null }) null
            else tasks.count { it.pending == true }
        }
    val absences =
        attendance
            ?.takeIf { it.dictated > 0 && it.attended in 0..it.dictated }
            ?.let { it.dictated - it.attended }
    val percentage = attendance?.percentage
    val cells = remember(course, grades, allCourses) { gradeCells(grades, course, allCourses) }
    val marks = remember(classes) { classes?.map { it.day }?.toSet().orEmpty() }
    GlassCard(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        radius = 18.dp,
        color = palette.pill,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(2.6f), verticalAlignment = Alignment.CenterVertically) {
                DesktopCourseGlyph(index, size = 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        courseDisplayName(course.name),
                        color = palette.strong,
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        courseMeta(course, classes, academic.snapshot),
                        color = palette.faint,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(Modifier.weight(1.7f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    scheduleLabel(classes),
                    color = palette.strong,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (classes != null) DesktopDayMarks(marks, accent)
            }
            Box(Modifier.weight(0.7f), contentAlignment = Alignment.Center) {
                Text(
                    cells.unit1 ?: "—",
                    color = palette.strong,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Box(Modifier.weight(0.7f), contentAlignment = Alignment.Center) {
                Text(
                    cells.unit2 ?: "—",
                    color = palette.strong,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.clip(RoundedCornerShape(8.dp))
                        .background(accent.copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        cells.average ?: "—",
                        color = palette.strong,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Column(Modifier.weight(1.8f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DesktopProgress(
                        fraction = percentage?.toFloat()?.div(100f) ?: 0f,
                        color = attendanceTint(percentage),
                        modifier = Modifier.weight(1f),
                        height = 6.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        percentage?.let { "${decimalText(it, 0)} %" } ?: "—",
                        color = palette.strong,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Text(
                    absences?.let { countLabel(it, "falta", "faltas") } ?: "Faltas sin datos",
                    color = palette.faint,
                    fontSize = 10.sp,
                    maxLines = 1,
                )
            }
            Box(Modifier.weight(1.5f)) {
                when {
                    pending != null && pending > 0 ->
                        StatusChip(
                            countLabel(pending, "pendiente", "pendientes"),
                            ChipTone.NEGATIVE,
                            DeskIconKind.CLOCK,
                        )
                    pending != null ->
                        StatusChip("Al día", ChipTone.POSITIVE, DeskIconKind.CHECK_CIRCLE)
                    absences != null ->
                        StatusChip(countLabel(absences, "falta", "faltas"), ChipTone.NEUTRAL)
                    else -> StatusChip("Sin datos", ChipTone.NEUTRAL)
                }
            }
            DesktopIconCircle(
                description = "Abrir ${courseDisplayName(course.name)}",
                onClick = onClick,
                size = 32.dp,
                background = palette.card,
            ) {
                DeskIcon(DeskIconKind.ARROW_UP_RIGHT, Modifier.size(14.dp), palette.muted)
            }
        }
    }
}

/* ------------------------------ Resumen semestre --------------------------- */

@Composable
private fun SemesterSummary(
    grades: List<CourseGradeDetail>,
    academic: AcademicSnapshot,
    modifier: Modifier = Modifier,
    wide: Boolean = false,
) {
    val average = remember(grades) { weightedAverage(grades) }
    val unit1Average =
        remember(grades) {
            grades
                .mapNotNull { gradeValue(it.units.getOrNull(0)?.total) }
                .average()
                .takeIf { !it.isNaN() }
        }
    val difference = average.value?.let { value -> unit1Average?.let { value - it } }
    val attendance = remember(academic.attendance) { globalAttendance(academic.attendance) }
    val pending =
        remember(academic.tasks, academic.tasksPartial) {
            pendingTotal(academic.tasks, academic.tasksPartial)
        }
    val attendanceText = attendance?.let { "${decimalText(it, 1)} %" } ?: "—"
    val creditsText = academic.credits?.let { wholeText(it.total) } ?: "—"
    val pendingText = pending?.toString() ?: "—"
    val averageText = average.value?.let { decimalText(it) } ?: "—"

    DesktopAccentCard(modifier.fillMaxWidth()) {
        if (wide) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Promedio ponderado del semestre",
                        color = Color.White.copy(alpha = 0.76f),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            averageText,
                            color = Color.White,
                            fontSize = 34.sp,
                            lineHeight = 40.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        when {
                            difference != null -> DifferenceChip(difference)
                            average.value == null ->
                                Text(
                                    "Sin calificaciones finales",
                                    color = Color.White.copy(alpha = 0.66f),
                                    fontSize = 11.sp,
                                )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SummaryStat("Asistencia global", attendanceText, Modifier.width(132.dp))
                    SummaryStat("Créditos en curso", creditsText, Modifier.width(132.dp))
                    SummaryStat("Pendientes", pendingText, Modifier.width(104.dp))
                }
            }
        } else {
            Text(
                "Promedio ponderado del semestre",
                color = Color.White.copy(alpha = 0.76f),
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                averageText,
                color = Color.White,
                fontSize = 44.sp,
                lineHeight = 50.sp,
                fontWeight = FontWeight.Bold,
            )
            when {
                difference != null -> {
                    Spacer(Modifier.height(6.dp))
                    DifferenceChip(difference)
                }
                average.value == null ->
                    Text(
                        "Sin calificaciones finales",
                        color = Color.White.copy(alpha = 0.66f),
                        fontSize = 11.sp,
                    )
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SummaryStat("Asistencia global", attendanceText, Modifier.weight(1f))
                SummaryStat("Créditos en curso", creditsText, Modifier.weight(1f))
                SummaryStat("Pendientes", pendingText, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun DifferenceChip(difference: Double) {
    Row(
        Modifier.clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.22f))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            "${if (difference >= 0) "↑" else "↓"} ${decimalText(abs(difference))} vs. Unidad 1",
            color = Color.White,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun SummaryStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.16f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            label,
            color = Color.White.copy(alpha = 0.78f),
            fontSize = 10.sp,
            lineHeight = 13.sp,
            maxLines = 1,
        )
        Text(
            value,
            color = Color.White,
            fontSize = 18.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/* ---------------------------------- Varios --------------------------------- */

private data class CourseGradeCells(val unit1: String?, val unit2: String?, val average: String?)

/** Notas reales cuando el período las reporta; cualquier hueco queda en "—". */
private fun gradeCells(
    grades: List<CourseGradeDetail>,
    course: CourseSummary,
    allCourses: List<CourseSummary>,
): CourseGradeCells {
    val detail =
        uniqueCourseMatch(course, allCourses, grades) { it.courseName }
            ?: return CourseGradeCells(null, null, null)
    val unit1 = gradeValue(detail.units.getOrNull(0)?.total)
    val unit2 = gradeValue(detail.units.getOrNull(1)?.total)
    val known = listOfNotNull(unit1, unit2)
    val average = known.takeIf { it.isNotEmpty() }?.average() ?: gradeValue(detail.finalGrade)
    return CourseGradeCells(
        unit1 = unit1?.let { decimalText(it, 1) },
        unit2 = unit2?.let { decimalText(it, 1) },
        average = average?.let { decimalText(it, 1) },
    )
}

private fun courseMeta(
    course: CourseSummary,
    classes: List<AcademicClass>?,
    academic: AcademicSnapshot,
): String {
    val room =
        classes
            ?.map { it.detail }
            ?.filter(String::isNotBlank)
            ?.distinct()
            ?.joinToString(" · ")
            ?.takeIf { it.isNotBlank() }
    val teacher = academic.teachers?.get(course.id)?.takeIf { it.isNotBlank() }
    return listOfNotNull(room, teacher).joinToString(" · ").ifBlank { "Aula y docente sin datos" }
}

private fun scheduleLabel(classes: List<AcademicClass>?): String {
    val first = classes?.firstOrNull() ?: return "Horario sin datos"
    val day =
        when (first.day.trim().lowercase()) {
            "lunes" -> "Lun"
            "martes" -> "Mar"
            "miércoles",
            "miercoles" -> "Mié"
            "jueves" -> "Jue"
            "viernes" -> "Vie"
            "sábado",
            "sabado" -> "Sáb"
            else -> first.day.take(3)
        }
    return "$day ${first.startTime}-${first.endTime}"
}

private fun courseSubtitle(courses: List<CourseSummary>, credits: CreditProgress?): String {
    val period = courses.mapNotNull(::coursePeriod).distinct().singleOrNull()
    val week = academicWeek(courses, Clock.System.now().epochSeconds)
    val weekText = week?.let { "Semana ${it.first} de ${it.second}" } ?: "Semana por confirmar"
    return buildString {
        append(period?.let { "Semestre $it" } ?: "Semestre sin datos")
        append(" · ${courses.size} ${if (courses.size == 1) "curso" else "cursos"}")
        credits?.let { append(" · ${wholeText(it.total)} créditos") }
        append(" · $weekText")
    }
}

private fun pendingTotal(tasks: List<AcademicTask>?, partial: Boolean): Int? {
    if (partial || tasks == null || tasks.any { it.pending == null }) return null
    return tasks.count { it.pending == true }
}

private enum class ChipTone {
    POSITIVE,
    NEGATIVE,
    NEUTRAL,
}

@Composable
private fun StatusChip(text: String, tone: ChipTone, icon: DeskIconKind? = null) {
    val palette = LocalGlassPalette.current
    val foreground =
        when (tone) {
            ChipTone.POSITIVE -> positiveColor()
            ChipTone.NEGATIVE -> palette.accent
            ChipTone.NEUTRAL -> palette.muted
        }
    val background =
        when (tone) {
            ChipTone.POSITIVE -> positiveColor().copy(alpha = 0.14f)
            ChipTone.NEGATIVE -> palette.accentSoft
            ChipTone.NEUTRAL -> palette.card
        }
    GlassStatusChip(text, foreground, icon, background = background)
}

@Composable
private fun DesktopNotice(text: String, color: Color) {
    Text(text, color = color, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
}

@Composable
internal fun AcademicDataStatus(state: DashboardUiState, localOnly: Boolean) {
    if (!localOnly) return
    val status =
        when {
            localOnly -> "Sin conexión · lectura local de esta cuenta"
            state.refreshFailed -> "No se pudo actualizar · mostrando cursos guardados"
            state.source == CourseSource.CACHE -> "Cursos guardados en este dispositivo"
            else -> "Cursos actualizados desde Moodle"
        }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (state.source != null || localOnly)
            Text(
                status,
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.bodySmall,
            )
    }
}
