package org.basadrito.app.feature.averages

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.basadrito.app.designsystem.DeskIcon
import org.basadrito.app.designsystem.DeskIconKind
import org.basadrito.app.designsystem.DesktopAccentCard
import org.basadrito.app.designsystem.DesktopBadge
import org.basadrito.app.designsystem.DesktopCard
import org.basadrito.app.designsystem.DesktopDivider
import org.basadrito.app.designsystem.DesktopEmpty
import org.basadrito.app.designsystem.DesktopOutlinePill
import org.basadrito.app.designsystem.DesktopPageHeader
import org.basadrito.app.designsystem.DesktopPanel
import org.basadrito.app.designsystem.DesktopPill
import org.basadrito.app.designsystem.DesktopSectionTitle
import org.basadrito.app.designsystem.DesktopStat
import org.basadrito.app.designsystem.FeatureScreen
import org.basadrito.app.designsystem.GlassStatusChip
import org.basadrito.app.designsystem.LocalDarkAppearance
import org.basadrito.app.designsystem.LocalGlassPalette
import org.basadrito.app.designsystem.LocalShellBackAvailable
import org.basadrito.app.designsystem.compactText
import org.basadrito.app.designsystem.decimalText
import org.basadrito.app.designsystem.fixedText
import org.basadrito.app.designsystem.successColor
import org.basadrito.app.domain.academic.CourseGradeDetail
import org.basadrito.app.domain.academic.CourseGradeUnit
import org.basadrito.app.domain.academic.uniqueCourseMatch
import org.basadrito.app.domain.courses.CourseSummary
import org.basadrito.app.feature.dashboard.CourseGlyph
import org.basadrito.app.feature.dashboard.WeightedAverage
import org.basadrito.app.feature.dashboard.courseDisplayName
import org.basadrito.app.feature.dashboard.gradeFromPortalText
import org.basadrito.app.feature.dashboard.gradeValue
import org.basadrito.app.feature.dashboard.publishedCourseGrades
import org.basadrito.app.feature.dashboard.weightedAverage

/**
 * Pantallas de escritorio del diseño "05.1 - Promedios": inicio con la simulación por curso y el
 * detalle de meta automática de un curso. Todos los valores salen de [courses] y [grades]; cuando
 * falta un dato se muestra "—".
 */
private val goalOptions = listOf(12.0, 14.0, 16.0)
private val otherGoalOptions = listOf(PASSING_GOAL, 12.0, 14.0, 16.0)
private val evidenceNames = listOf("Conocimiento", "Desempeño", "Producto")
private val evidenceCodes = listOf("EC", "ED", "EP")

// --- Pantalla 1: Promedios · Inicio -----------------------------------------

@Composable
fun AveragesScreen(
    courses: List<CourseSummary>,
    grades: Result<List<CourseGradeDetail>>?,
    onBack: () -> Unit,
    onCourseTarget: (Int) -> Unit,
) {
    val palette = LocalGlassPalette.current
    val gradeList = grades?.getOrNull().orEmpty()
    val average = weightedAverage(gradeList)
    val rows = courses.map { course ->
        CourseAverageRow(
            course = course,
            detail = uniqueCourseMatch(course, courses, gradeList) { it.courseName },
        )
    }
    var choosing by rememberSaveable { mutableStateOf(false) }
    if (choosing) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text("Elige un curso") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    courses.forEach { course ->
                        Row(Modifier.fillMaxWidth().clickable {
                            choosing = false
                            onCourseTarget(course.id)
                        }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            CourseGlyph(course, 32.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(courseDisplayName(course.name))
                        }
                    }
                }
            },
            confirmButton = { androidx.compose.material3.TextButton({ choosing = false }) { Text("Cancelar") } },
        )
    }
    val scroll = rememberScrollState()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 840.dp) {
            Box(Modifier.fillMaxSize()) {
                Column(
                    Modifier.align(Alignment.TopCenter)
                        .widthIn(max = 1260.dp)
                        .fillMaxWidth()
                        .verticalScroll(scroll)
                        .padding(horizontal = 24.dp, vertical = 18.dp)
                ) {
                    BreadcrumbRow("Más herramientas", onBack)
                    Spacer(Modifier.height(18.dp))
                    DesktopPageHeader(
                        title = "Promedios",
                        subtitle =
                            "Simula tus notas curso por curso o define una meta para todo el semestre.",
                    )
                    Spacer(Modifier.height(20.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        DesktopPanel(Modifier.weight(1f)) {
                            SimulatePanel(rows, grades, onCourseTarget)
                        }
                        Column(
                            Modifier.width(420.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            MiniStatsRow(average, courses.size)
                            SemesterAverageCard(average)
                            SemesterGoalCard(average, enabled = courses.isNotEmpty()) {
                                choosing = true
                            }
                        }
                    }
                    if (grades?.isFailure == true) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "No se pudieron consultar las notas del período.",
                            color = palette.warning,
                            fontSize = 11.sp,
                        )
                    }
                }
            }
        } else {
            FeatureScreen(
                "Promedios",
                onBack = onBack,
                scrolled = scroll.value > 0,
            ) {
                Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = 92.dp)) {
                    Spacer(Modifier.height(84.dp))
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        MiniStatsRow(average, courses.size)
                        SemesterAverageCard(average)
                        SemesterGoalCard(average, enabled = courses.isNotEmpty()) {
                            choosing = true
                        }
                        DesktopPanel { SimulatePanel(rows, grades, onCourseTarget) }
                        if (grades?.isFailure == true) {
                            Text(
                                "No se pudieron consultar las notas del período.",
                                color = palette.warning,
                                fontSize = 11.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class CourseAverageRow(
    val course: CourseSummary,
    val detail: CourseGradeDetail?,
) {
    val credits: String? = detail?.credits?.trim()?.takeIf { it.isNotEmpty() }
    val unitMarks = detail?.units.orEmpty()
        .mapIndexed { index, unit ->
            (unit.name.trim().ifEmpty { "Unidad ${index + 1}" }) to gradeFromPortalText(unit.total)
        }
        .ifEmpty { listOf("Unidad 1" to null, "Unidad 2" to null) }
    val publishedMarks = publishedCourseGrades(detail)
}

@Composable
private fun BreadcrumbRow(
    backLabel: String,
    onBack: () -> Unit,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val palette = LocalGlassPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (!LocalShellBackAvailable.current) {
            DesktopOutlinePill(
                label = backLabel,
                onClick = onBack,
                leading = {
                    DeskIcon(DeskIconKind.ARROW_LEFT, Modifier.size(13.dp), color = palette.strong)
                },
            )
        }
        Spacer(Modifier.weight(1f))
        trailing?.invoke(this)
    }
}

@Composable
private fun SimulatePanel(
    rows: List<CourseAverageRow>,
    grades: Result<List<CourseGradeDetail>>?,
    onCourseTarget: (Int) -> Unit,
) {
    val palette = LocalGlassPalette.current
    DesktopSectionTitle("Notas por curso")
    Spacer(Modifier.height(3.dp))
    Text(
        "Revisa las notas publicadas en Intranet y simula una meta por curso.",
        color = palette.muted,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    )
    Spacer(Modifier.height(16.dp))
    when {
        rows.isEmpty() -> DesktopEmpty("No hay cursos matriculados en este período.")
        else ->
            rows.forEachIndexed { index, row ->
                if (index > 0) DesktopDivider()
                CourseSimulationRow(row) { onCourseTarget(row.course.id) }
            }
    }
    when {
        grades == null -> {
            Spacer(Modifier.height(10.dp))
            Text("Consultando calificaciones…", color = palette.muted, fontSize = 11.sp)
        }
        grades.isFailure -> {
            Spacer(Modifier.height(10.dp))
            Text(
                "No se pudieron consultar las notas del período.",
                color = palette.warning,
                fontSize = 11.sp,
            )
        }
    }
    Spacer(Modifier.height(16.dp))
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.indigo.copy(alpha = 0.10f))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DeskIcon(DeskIconKind.SPARKLES, Modifier.size(14.dp), color = palette.indigo)
        Text(
            "También puedes entrar desde Cursos › Notas con el botón “Simular”.",
            color = palette.muted,
            fontSize = 11.sp,
            lineHeight = 15.sp,
        )
    }
}

@Composable
private fun CourseSimulationRow(row: CourseAverageRow, onSimulate: () -> Unit) {
    val palette = LocalGlassPalette.current
    Column(Modifier.fillMaxWidth().padding(vertical = 11.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CourseGlyph(row.course, 32.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    courseDisplayName(row.course.name),
                    color = palette.strong,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                row.credits?.let { credits ->
                    Text("$credits créditos", color = palette.faint, fontSize = 11.sp, lineHeight = 15.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(palette.indigo.copy(alpha = 0.08f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            row.unitMarks.forEach { (label, value) -> CoursePublishedMark(label, value) }
            DesktopDivider(Modifier.padding(vertical = 2.dp))
            if (row.publishedMarks.isEmpty()) CoursePublishedMark("Nota del portal", null)
            else row.publishedMarks.forEach { (label, value) -> CoursePublishedMark(label, value) }
        }
        Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.CenterEnd) {
            DarkButton(
                "Simular",
                onSimulate,
                height = 44.dp,
                icon = DeskIconKind.CALCULATOR,
                iconSize = 13.dp,
            )
        }
    }
}

@Composable
private fun CoursePublishedMark(label: String, value: String?) {
    val palette = LocalGlassPalette.current
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, Modifier.weight(1f), color = palette.muted, fontSize = 12.sp)
        Text(
            value ?: "—",
            color = if (value == null) palette.muted else palette.strong,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun MiniStatsRow(average: WeightedAverage, courseCount: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MiniStat(
            Modifier.weight(1f),
            value = average.value?.let { fixedText(it, 2) } ?: "—",
            unit = "/ 20",
            label = "Promedio actual",
        )
        MiniStat(
            Modifier.weight(1f),
            value = fixedText(REFERENCE_GOAL, 0),
            unit = null,
            label = "Meta",
        )
        MiniStat(Modifier.weight(1f), value = courseCount.toString(), unit = null, label = "Cursos")
    }
}

@Composable
private fun MiniStat(modifier: Modifier, value: String, unit: String?, label: String) {
    DesktopCard(modifier, radius = 16.dp, padding = 12.dp) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                value,
                color = LocalGlassPalette.current.strong,
                fontSize = 22.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            if (unit != null)
                Text(
                    unit,
                    color = LocalGlassPalette.current.faint,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(start = 3.dp, bottom = 3.dp),
                )
        }
        Text(
            label,
            Modifier.fillMaxWidth(),
            color = LocalGlassPalette.current.faint,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SemesterAverageCard(average: WeightedAverage) {
    val value = average.value
    DesktopAccentCard(Modifier.fillMaxWidth()) {
        Text(
            "Promedio ponderado del semestre",
            color = Color.White.copy(alpha = 0.88f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                value?.let { fixedText(it, 2) } ?: "—",
                color = Color.White,
                fontSize = 46.sp,
                lineHeight = 48.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "/ 20",
                color = Color.White.copy(alpha = 0.70f),
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        MarkerBar(
            fraction = value?.div(20.0)?.toFloat(),
            marker = (REFERENCE_GOAL / 20.0).toFloat(),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            if (value == null)
                "Aún no hay notas finales suficientes para calcular el promedio ponderado."
            else "La marca indica tu meta de referencia de ${fixedText(REFERENCE_GOAL, 0)}.",
            color = Color.White.copy(alpha = 0.78f),
            fontSize = 11.sp,
            lineHeight = 15.sp,
        )
    }
}

@Composable
private fun MarkerBar(fraction: Float?, marker: Float) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.28f))
        )
        if (fraction != null) {
            Box(
                Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .height(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White)
            )
        }
        Box(
            Modifier.offset(x = (maxWidth * marker.coerceIn(0f, 1f)) - 1.5.dp)
                .width(3.dp)
                .height(16.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White)
        )
    }
}

@Composable
private fun SemesterGoalCard(average: WeightedAverage, enabled: Boolean, onSimulate: () -> Unit) {
    val palette = LocalGlassPalette.current
    val value = average.value
    DesktopCard(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(palette.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                DeskIcon(
                    DeskIconKind.TARGET,
                    Modifier.size(20.dp),
                    color = palette.accent,
                    description = "Meta del semestre",
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    "Meta del semestre",
                    color = palette.strong,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Meta de referencia de ${fixedText(REFERENCE_GOAL, 0)} para el próximo ciclo.",
                    color = palette.muted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        when {
            value == null -> DesktopEmpty("Sin promedio disponible: aún no hay notas finales.")
            value > REFERENCE_GOAL -> {
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(successColor().copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    DeskIcon(
                        DeskIconKind.CHECK_CIRCLE,
                        Modifier.size(13.dp),
                        color = successColor(),
                    )
                    Text(
                        "Vas ${fixedText(value - REFERENCE_GOAL, 2)} por encima de la meta",
                        color = palette.strong,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            value == REFERENCE_GOAL ->
                Text(
                    "Estás justo en la meta del semestre.",
                    color = palette.muted,
                    fontSize = 11.sp,
                )
            else ->
                Text(
                    "Te faltan ${fixedText(REFERENCE_GOAL - value, 2)} para la meta del semestre.",
                    color = palette.muted,
                    fontSize = 11.sp,
                )
        }
        Spacer(Modifier.height(12.dp))
        DarkButton(
            "Simular meta del semestre",
            onSimulate,
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            icon = DeskIconKind.TREND,
        )
    }
}

// --- Pantalla 2: Promedios · Curso · Meta automática ------------------------

@Composable
fun CourseTargetScreen(
    courseId: Int,
    courses: List<CourseSummary>,
    grades: Result<List<CourseGradeDetail>>?,
    onBack: () -> Unit,
    onOpenCourse: (Int) -> Unit,
) {
    val palette = LocalGlassPalette.current
    val course = courses.firstOrNull { it.id == courseId }
    val detail = course?.let {
        uniqueCourseMatch(it, courses, grades?.getOrNull()) { row -> row.courseName }
    }
    val units = detail?.units.orEmpty()
    val hasTwoUnits = units.size >= 2
    val targetUnit = units.getOrNull(if (hasTwoUnits) 1 else 0)
    val firstUnitScore = unitScore(units.getOrNull(0))
    val currentU1 = if (hasTwoUnits) firstUnitScore else null
    val targetTitle =
        if (hasTwoUnits) "Unidad 2"
        else (targetUnit?.name?.takeIf { it.isNotBlank() } ?: "Unidad 1")
    val targetShort = if (hasTwoUnits) "U2" else "U1"

    var tab by rememberSaveable(courseId) { mutableIntStateOf(0) }
    var selectedGoal by rememberSaveable(courseId) { mutableStateOf(PASSING_GOAL) }
    var customOpen by rememberSaveable(courseId) { mutableStateOf(false) }
    var customText by rememberSaveable(courseId) { mutableStateOf("") }
    var modeName by rememberSaveable(courseId) { mutableStateOf(EffortMode.EQUILIBRADO.name) }
    var savedKey by rememberSaveable(courseId) { mutableStateOf("") }
    var ecText by rememberSaveable(courseId) { mutableStateOf("") }
    var edText by rememberSaveable(courseId) { mutableStateOf("") }
    var epText by rememberSaveable(courseId) { mutableStateOf("") }

    val manual = tab == 1
    val ec =
        if (manual) gradeValue(ecText) ?: gradeValue(targetUnit?.ec) else gradeValue(targetUnit?.ec)
    val ed =
        if (manual) gradeValue(edText) ?: gradeValue(targetUnit?.ed) else gradeValue(targetUnit?.ed)
    val ep =
        if (manual) gradeValue(epText) ?: gradeValue(targetUnit?.ep) else gradeValue(targetUnit?.ep)
    val values = listOf(ec, ed, ep)
    val percents =
        listOf(targetUnit?.ecPercent ?: 0, targetUnit?.edPercent ?: 0, targetUnit?.epPercent ?: 0)
    val goal = if (customOpen) gradeValue(customText)?.takeIf { it in 0.0..20.0 } else selectedGoal
    val mode = EffortMode.entries.firstOrNull { it.name == modeName } ?: EffortMode.EQUILIBRADO
    val requirement =
        remember(currentU1, goal, hasTwoUnits, targetUnit) {
            if (targetUnit == null) UnitRequirement(null, false)
            else requiredUnit2(currentU1, goal, hasTwoUnits)
        }
    val evidence =
        if (targetUnit == null || !requirement.reachable) null
        else
            remember(requirement.required, values, percents, mode) {
                requiredEvidence(requirement.required, values, percents, mode)
            }
    val targetScore =
        if (targetUnit != null && values.all { it != null }) {
            weightedScore(values, percents)
        } else null
    val achievedCourse =
        when {
            targetScore == null -> null
            hasTwoUnits -> firstUnitScore?.let { (it + targetScore) / 2.0 }
            else -> targetScore
        }
    val currentKey = "${goal ?: "sin-meta"}|$modeName"
    val saved = savedKey == currentKey
    val scroll = rememberScrollState()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 840.dp) {
            Box(Modifier.fillMaxSize()) {
                Column(
                    Modifier.align(Alignment.TopCenter)
                        .widthIn(max = 1260.dp)
                        .fillMaxWidth()
                        .verticalScroll(scroll)
                        .padding(horizontal = 24.dp, vertical = 18.dp)
                ) {
                    BreadcrumbRow("Promedios", onBack) {
                        if (course != null) {
                            DesktopOutlinePill(
                                label = "Abrir curso",
                                onClick = { onOpenCourse(course.id) },
                                leading = {
                                    DeskIcon(
                                        DeskIconKind.BOOK,
                                        Modifier.size(13.dp),
                                        color = palette.strong,
                                    )
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                course?.let { courseDisplayName(it.name) } ?: "Curso no disponible",
                                color = palette.strong,
                                fontSize = 32.sp,
                                lineHeight = 38.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                when {
                                    course == null -> "No encontramos este curso en tu matrícula."
                                    detail == null && grades == null ->
                                        "Consultando las notas del curso…"
                                    detail == null -> "Simulador de nota · sin notas registradas"
                                    hasTwoUnits ->
                                        "Simulador de nota · Unidad 1 cerrada con " +
                                            (firstUnitScore?.let { compactText(it) } ?: "—")
                                    else -> "Simulador de nota · $targetTitle en curso"
                                },
                                color = palette.muted,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                            )
                            if (course != null)
                                CourseInfoChips(detail, units, hasTwoUnits, targetTitle)
                        }
                        if (course != null) {
                            SummaryCard(
                                firstUnitScore = firstUnitScore,
                                required = requirement,
                                targetShort = targetShort,
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier.clip(RoundedCornerShape(50))
                            .background(palette.card)
                            .border(BorderStroke(1.dp, palette.cardBorder), RoundedCornerShape(50))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        listOf("Meta automática", "Ingresar notas").forEachIndexed { index, title ->
                            DesktopPill(
                                title,
                                selected = tab == index,
                                height = 34.dp,
                                onClick = { tab = index },
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        DesktopPanel(Modifier.weight(1f)) {
                            TargetGoalPanel(
                                course = course,
                                detail = detail,
                                grades = grades,
                                units = units,
                                hasTwoUnits = hasTwoUnits,
                                targetTitle = targetTitle,
                                targetUnit = targetUnit,
                                values = values,
                                percents = percents,
                                requirement = requirement,
                                evidence = evidence,
                                targetScore = targetScore,
                                achievedCourse = achievedCourse,
                                selectedGoal = selectedGoal,
                                customOpen = customOpen,
                                customText = customText,
                                manual = manual,
                                mode = mode,
                                saved = saved,
                                ecText = ecText,
                                edText = edText,
                                epText = epText,
                                onSelectGoal = {
                                    customOpen = false
                                    selectedGoal = it
                                },
                                onCustomGoal = { customOpen = true },
                                onCustomText = { customText = numericFilter(it) },
                                onEc = { ecText = numericFilter(it) },
                                onEd = { edText = numericFilter(it) },
                                onEp = { epText = numericFilter(it) },
                                onMode = { modeName = it.name },
                                onSave = { savedKey = currentKey },
                            )
                        }
                        if (course != null) {
                            Column(
                                Modifier.width(420.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                RequiredCard(
                                    requirement = requirement,
                                    currentU1 = firstUnitScore,
                                    hasTwoUnits = hasTwoUnits,
                                    targetTitle = targetTitle,
                                )
                                if (detail != null) {
                                    OtherGoalsCard(currentU1, hasTwoUnits, targetShort)
                                    if (hasTwoUnits && targetUnit != null) {
                                        RepartoCard(
                                            currentU1 = currentU1,
                                            currentEC = ec,
                                            goal = goal,
                                            unit = targetUnit,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            FeatureScreen(
                "Simulador",
                onBack = onBack,
                scrolled = scroll.value > 0,
            ) {
                Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = 92.dp)) {
                    Spacer(Modifier.height(84.dp))
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (course != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CourseGlyph(course, 36.dp)
                                Text(
                                    courseDisplayName(course.name),
                                    color = palette.strong,
                                    fontSize = 18.sp,
                                    lineHeight = 23.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Text(
                            when {
                                course == null -> "No encontramos este curso en tu matrícula."
                                detail == null && grades == null ->
                                    "Consultando las notas del curso…"
                                detail == null -> "Sin notas registradas"
                                hasTwoUnits ->
                                    "Unidad 1 cerrada con " +
                                        (firstUnitScore?.let { compactText(it) } ?: "—")
                                else -> "$targetTitle en curso"
                            },
                            color = palette.muted,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                        )
                        if (course != null) {
                            CourseInfoChips(detail, units, hasTwoUnits, targetTitle)
                            SummaryCard(firstUnitScore, requirement, targetShort)
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(50))
                                    .background(palette.card)
                                    .border(
                                        BorderStroke(1.dp, palette.cardBorder),
                                        RoundedCornerShape(50),
                                    )
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                listOf("Meta automática", "Ingresar notas").forEachIndexed {
                                    index,
                                    title ->
                                    DesktopPill(
                                        title,
                                        selected = tab == index,
                                        height = 34.dp,
                                        onClick = { tab = index },
                                    )
                                }
                            }
                            DesktopPanel {
                                TargetGoalPanel(
                                    course = course,
                                    detail = detail,
                                    grades = grades,
                                    units = units,
                                    hasTwoUnits = hasTwoUnits,
                                    targetTitle = targetTitle,
                                    targetUnit = targetUnit,
                                    values = values,
                                    percents = percents,
                                    requirement = requirement,
                                    evidence = evidence,
                                    targetScore = targetScore,
                                    achievedCourse = achievedCourse,
                                    selectedGoal = selectedGoal,
                                    customOpen = customOpen,
                                    customText = customText,
                                    manual = manual,
                                    mode = mode,
                                    saved = saved,
                                    ecText = ecText,
                                    edText = edText,
                                    epText = epText,
                                    onSelectGoal = {
                                        customOpen = false
                                        selectedGoal = it
                                    },
                                    onCustomGoal = { customOpen = true },
                                    onCustomText = { customText = numericFilter(it) },
                                    onEc = { ecText = numericFilter(it) },
                                    onEd = { edText = numericFilter(it) },
                                    onEp = { epText = numericFilter(it) },
                                    onMode = { modeName = it.name },
                                    onSave = { savedKey = currentKey },
                                )
                            }
                            RequiredCard(
                                requirement = requirement,
                                currentU1 = firstUnitScore,
                                hasTwoUnits = hasTwoUnits,
                                targetTitle = targetTitle,
                            )
                            if (detail != null) {
                                OtherGoalsCard(currentU1, hasTwoUnits, targetShort)
                                if (hasTwoUnits && targetUnit != null) {
                                    RepartoCard(
                                        currentU1 = currentU1,
                                        currentEC = ec,
                                        goal = goal,
                                        unit = targetUnit,
                                    )
                                }
                            }
                            DesktopOutlinePill(
                                label = "Abrir curso",
                                onClick = { onOpenCourse(course.id) },
                                leading = {
                                    DeskIcon(
                                        DeskIconKind.BOOK,
                                        Modifier.size(13.dp),
                                        color = palette.strong,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TargetGoalPanel(
    course: CourseSummary?,
    detail: CourseGradeDetail?,
    grades: Result<List<CourseGradeDetail>>?,
    units: List<CourseGradeUnit>,
    hasTwoUnits: Boolean,
    targetTitle: String,
    targetUnit: CourseGradeUnit?,
    values: List<Double?>,
    percents: List<Int>,
    requirement: UnitRequirement,
    evidence: List<Double?>?,
    targetScore: Double?,
    achievedCourse: Double?,
    selectedGoal: Double,
    customOpen: Boolean,
    customText: String,
    manual: Boolean,
    mode: EffortMode,
    saved: Boolean,
    ecText: String,
    edText: String,
    epText: String,
    onSelectGoal: (Double) -> Unit,
    onCustomGoal: () -> Unit,
    onCustomText: (String) -> Unit,
    onEc: (String) -> Unit,
    onEd: (String) -> Unit,
    onEp: (String) -> Unit,
    onMode: (EffortMode) -> Unit,
    onSave: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val goal = if (customOpen) gradeValue(customText)?.takeIf { it in 0.0..20.0 } else selectedGoal
    Text(
        "¿Qué nota quieres en el curso?",
        color = palette.strong,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Bold,
    )
    Spacer(Modifier.height(3.dp))
    Text(
        "Elige tu meta y calculamos qué necesitas en la $targetTitle y en cada evidencia.",
        color = palette.muted,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    )
    Spacer(Modifier.height(14.dp))
    GoalChips(
        selectedGoal = selectedGoal,
        customOpen = customOpen,
        onSelect = { onSelectGoal(it) },
        onCustom = onCustomGoal,
    )
    if (customOpen) {
        Spacer(Modifier.height(10.dp))
        GradeField(
            value = customText,
            onValueChange = onCustomText,
            label = "Otra nota",
            placeholder = "Entre 0 y 20",
            modifier = Modifier.width(160.dp),
        )
        if (goal == null) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Escribe una nota entre 0 y 20 para calcular la meta.",
                color = palette.warning,
                fontSize = 10.sp,
            )
        }
    }
    if (manual && targetUnit != null) {
        Spacer(Modifier.height(14.dp))
        NotesForm(
            targetTitle = targetTitle,
            targetUnit = targetUnit,
            ecText = ecText,
            edText = edText,
            epText = epText,
            onEc = onEc,
            onEd = onEd,
            onEp = onEp,
        )
    }
    Spacer(Modifier.height(16.dp))
    when {
        course == null -> DesktopEmpty("No hay un curso para simular.")
        detail == null ->
            DesktopEmpty(
                when {
                    grades == null -> "Consultando las notas del curso…"
                    grades.isFailure -> "No se pudieron consultar las notas de este curso."
                    else -> "El curso no tiene notas registradas en Intranet."
                }
            )
        units.isEmpty() -> DesktopEmpty("El curso no reporta unidades todavía.")
        else -> {
            val firstUnit = units.getOrNull(0)
            UnitBlock(
                unit = firstUnit,
                title = firstUnit?.name?.takeIf { it.isNotBlank() } ?: "Unidad 1",
                closed = hasTwoUnits,
                values =
                    if (hasTwoUnits)
                        listOf(
                            gradeValue(firstUnit?.ec),
                            gradeValue(firstUnit?.ed),
                            gradeValue(firstUnit?.ep),
                        )
                    else values,
                percents =
                    listOf(
                        firstUnit?.ecPercent ?: 0,
                        firstUnit?.edPercent ?: 0,
                        firstUnit?.epPercent ?: 0,
                    ),
                requirements = if (hasTwoUnits) null else evidence,
                total =
                    when {
                        !hasTwoUnits && targetScore != null -> compactText(targetScore)
                        !hasTwoUnits && requirement.available -> requiredLabel(requirement)
                        else -> unitScore(firstUnit)?.let { compactText(it) } ?: "—"
                    },
                totalSuffix =
                    if (!hasTwoUnits && targetScore == null && requirement.available)
                        "/ 20 necesaria"
                    else "/ 20",
                accentTotal = !hasTwoUnits && targetScore == null && requirement.available,
            )
            if (hasTwoUnits && targetUnit != null) {
                Spacer(Modifier.height(16.dp))
                UnitBlock(
                    unit = targetUnit,
                    title = targetTitle,
                    closed = false,
                    values = values,
                    percents = percents,
                    requirements = evidence,
                    total = targetScore?.let { compactText(it) } ?: requiredLabel(requirement),
                    totalSuffix =
                        when {
                            targetScore != null -> "/ 20"
                            requirement.available -> "/ 20 necesaria"
                            else -> "/ 20"
                        },
                    accentTotal = targetScore == null && requirement.available,
                )
            }
            Spacer(Modifier.height(14.dp))
            EffortRow(mode, onMode)
            Spacer(Modifier.height(14.dp))
            ResultBand(
                goal = goal,
                requirement = requirement,
                evidence = evidence,
                values = values,
                achieved = achievedCourse,
                targetPhrase = if (hasTwoUnits) "la Unidad 2" else "la $targetTitle",
                saved = saved,
                canSave = requirement.available && goal != null,
                onSave = onSave,
            )
        }
    }
}

@Composable
private fun CourseInfoChips(
    detail: CourseGradeDetail?,
    units: List<CourseGradeUnit>,
    hasTwoUnits: Boolean,
    targetTitle: String,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        detail
            ?.section
            ?.takeIf { it.isNotBlank() }
            ?.let {
                InfoChip(if (it.startsWith("Sección", ignoreCase = true)) it else "Sección $it")
            }
        InfoChip(
            detail?.credits?.takeIf { it.isNotBlank() }?.let { "$it créditos" } ?: "Créditos —"
        )
        when {
            units.isEmpty() -> InfoChip("Sin unidades")
            hasTwoUnits -> {
                InfoChip("Unidad 1 cerrada")
                InfoChip("Unidad 2 en curso")
            }
            else -> InfoChip("$targetTitle en curso")
        }
    }
}

@Composable
private fun InfoChip(text: String) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.clip(shape)
            .background(palette.card)
            .border(BorderStroke(1.dp, palette.cardBorder), shape)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text,
            color = palette.muted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SummaryCard(firstUnitScore: Double?, required: UnitRequirement, targetShort: String) {
    val palette = LocalGlassPalette.current
    DesktopCard(Modifier.width(420.dp), padding = 14.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DesktopStat(
                value = firstUnitScore?.let { compactText(it) } ?: "—",
                label = "Unidad 1",
                unit = "/ 20",
                modifier = Modifier.weight(1f),
            )
            StatDivider()
            DesktopStat(
                value = fixedText(PASSING_GOAL, 1),
                label = "Meta · aprobar",
                modifier = Modifier.weight(1f),
            )
            StatDivider()
            DesktopStat(
                value = requiredLabel(required),
                label = "Necesitas en $targetShort",
                valueColor = palette.accent,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StatDivider() {
    Box(Modifier.width(1.dp).height(42.dp).background(LocalGlassPalette.current.cardBorder))
}

@Composable
private fun GoalChips(
    selectedGoal: Double,
    customOpen: Boolean,
    onSelect: (Double) -> Unit,
    onCustom: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val passingSelected = !customOpen && selectedGoal == PASSING_GOAL
        DesktopPill(
            label = "Aprobar · ${fixedText(PASSING_GOAL, 1)}",
            selected = passingSelected,
            height = 34.dp,
            onClick = { onSelect(PASSING_GOAL) },
            leading = {
                DeskIcon(
                    DeskIconKind.TARGET,
                    Modifier.size(13.dp),
                    color = if (passingSelected) palette.base else palette.muted,
                )
            },
        )
        goalOptions.forEach { option ->
            val selected = !customOpen && selectedGoal == option
            DesktopPill(
                label = fixedText(option, 0),
                selected = selected,
                height = 34.dp,
                onClick = { onSelect(option) },
            )
        }
        DesktopPill(
            label = "Otra nota",
            selected = customOpen,
            height = 34.dp,
            onClick = onCustom,
        )
    }
}

@Composable
private fun NotesForm(
    targetTitle: String,
    targetUnit: CourseGradeUnit,
    ecText: String,
    edText: String,
    epText: String,
    onEc: (String) -> Unit,
    onEd: (String) -> Unit,
    onEp: (String) -> Unit,
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(palette.card)
            .border(BorderStroke(1.dp, palette.cardBorder), shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            "Ingresar notas de la $targetTitle",
            color = palette.strong,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            "Escribe las notas que ya conoces. El cálculo se actualiza al instante y no se guarda.",
            color = palette.faint,
            fontSize = 10.sp,
            lineHeight = 14.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GradeField(
                ecText,
                onEc,
                "EC · Conocimiento",
                actualPlaceholder(targetUnit.ec),
                Modifier.weight(1f),
            )
            GradeField(
                edText,
                onEd,
                "ED · Desempeño",
                actualPlaceholder(targetUnit.ed),
                Modifier.weight(1f),
            )
            GradeField(
                epText,
                onEp,
                "EP · Producto",
                actualPlaceholder(targetUnit.ep),
                Modifier.weight(1f),
            )
        }
    }
}

private fun actualPlaceholder(raw: String?): String {
    val value = gradeValue(raw) ?: return "Sin nota"
    return "Actual: ${compactText(value)}"
}

@Composable
private fun GradeField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(10.dp)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            label,
            color = palette.muted,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            Modifier.fillMaxWidth()
                .height(36.dp)
                .clip(shape)
                .background(palette.card)
                .border(BorderStroke(1.dp, palette.cardBorder), shape)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.isEmpty()) {
                Text(
                    placeholder,
                    color = palette.faint,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = palette.strong, fontSize = 13.sp),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            )
        }
    }
}

@Composable
private fun UnitBlock(
    unit: CourseGradeUnit?,
    title: String,
    closed: Boolean,
    values: List<Double?>,
    percents: List<Int>,
    requirements: List<Double?>?,
    total: String,
    totalSuffix: String,
    accentTotal: Boolean,
) {
    val palette = LocalGlassPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                color = palette.strong,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(8.dp))
            GlassStatusChip(
                if (closed) "Cerrada" else "En curso",
                foreground = if (closed) palette.muted else palette.indigo,
            )
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    total,
                    color = if (accentTotal) palette.accent else palette.strong,
                    fontSize = 20.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    totalSuffix,
                    color = palette.faint,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(start = 3.dp, bottom = 3.dp),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            evidenceCodes.forEachIndexed { index, code ->
                EvidenceCard(
                    code = code,
                    name = evidenceNames[index],
                    percent = percents.getOrNull(index) ?: 0,
                    value = values.getOrNull(index),
                    required = requirements?.getOrNull(index),
                    closed = closed,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
    if (unit == null) DesktopEmpty("Unidad sin datos.")
}

@Composable
private fun EvidenceCard(
    code: String,
    name: String,
    percent: Int,
    value: Double?,
    required: Double?,
    closed: Boolean,
    modifier: Modifier,
) {
    val palette = LocalGlassPalette.current
    val needs = !closed && value == null && required != null
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier
            .clip(shape)
            .background(if (needs) palette.indigo.copy(alpha = 0.08f) else palette.card)
            .border(
                BorderStroke(
                    1.dp,
                    if (needs) palette.indigo.copy(alpha = 0.45f) else palette.cardBorder,
                ),
                shape,
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(code, color = palette.strong, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Text(
                "$name · $percent %",
                color = palette.faint,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            when {
                value != null -> fixedText(value, 1)
                needs -> "≥ ${fixedText(required, 1)}"
                else -> "—"
            },
            color = if (needs) palette.indigo else palette.strong,
            fontSize = 26.sp,
            lineHeight = 30.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            when {
                value != null -> {
                    DeskIcon(DeskIconKind.LOCK, Modifier.size(11.dp), color = palette.faint)
                    Text(
                        if (closed) "Cerrada" else "Registrada",
                        color = palette.faint,
                        fontSize = 10.sp,
                    )
                }
                needs -> {
                    DeskIcon(DeskIconKind.SPARKLES, Modifier.size(11.dp), color = palette.indigo)
                    Text(
                        "Necesitas",
                        color = palette.indigo,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                else -> Text("Sin registro", color = palette.faint, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun EffortRow(mode: EffortMode, onMode: (EffortMode) -> Unit) {
    val palette = LocalGlassPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Repartir el esfuerzo:", color = palette.muted, fontSize = 11.sp)
        Spacer(Modifier.width(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EffortMode.entries.forEach { option ->
                DesktopPill(
                    option.label,
                    selected = mode == option,
                    height = 29.dp,
                    onClick = { onMode(option) },
                )
            }
        }
    }
}

@Composable
private fun ResultBand(
    goal: Double?,
    requirement: UnitRequirement,
    evidence: List<Double?>?,
    values: List<Double?>,
    achieved: Double?,
    targetPhrase: String,
    saved: Boolean,
    canSave: Boolean,
    onSave: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val success = successColor()
    val shape = RoundedCornerShape(14.dp)
    val required = requirement.required
    val headline =
        when {
            goal == null -> "Escribe una meta entre 0 y 20."
            achieved != null && achieved >= goal ->
                "Meta cubierta: el promedio del curso queda en ${fixedText(achieved, 1)}."
            achieved != null ->
                "Con estas notas el promedio del curso queda en ${fixedText(achieved, 1)}; " +
                    "la meta es ${fixedText(goal, 1)}."
            !requirement.available || required == null ->
                "Faltan las notas de la Unidad 1 para calcular la meta."
            !requirement.reachable ->
                "La meta de ${fixedText(goal, 1)} no se alcanza: haría falta más de 20 en $targetPhrase."
            goal == PASSING_GOAL ->
                "Para aprobar con ${fixedText(PASSING_GOAL, 1)} necesitas al menos " +
                    "${fixedText(required, 1)} en $targetPhrase."
            else ->
                "Para llegar a ${fixedText(goal, 1)} necesitas al menos " +
                    "${fixedText(required, 1)} en $targetPhrase."
        }
    val detail =
        when {
            achieved != null -> null
            goal == null || !requirement.available || !requirement.reachable || evidence == null ->
                null
            else -> {
                val requiredParts =
                    evidence.indices.mapNotNull { index ->
                        evidence[index]
                            ?.takeIf { it > 0.0 }
                            ?.let { "${evidenceNames[index]} ${fixedText(it, 1)}" }
                    }
                val knownParts =
                    values.indices.mapNotNull { index ->
                        values[index]?.let {
                            "el ${evidenceNames[index]} ya lo tienes en ${compactText(it)}"
                        }
                    }
                when {
                    requiredParts.isEmpty() && knownParts.isEmpty() ->
                        "Sin notas registradas en $targetPhrase."
                    requiredParts.isEmpty() -> "Ya cumples la meta con las notas registradas."
                    knownParts.isEmpty() -> "${requiredParts.joinToString(" y ")}."
                    else ->
                        "${requiredParts.joinToString(" y ")}; ${knownParts.joinToString(" y ")}."
                }
            }
        }
    Row(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(success.copy(alpha = 0.14f))
            .border(BorderStroke(1.dp, success.copy(alpha = 0.32f)), shape)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                headline,
                color = palette.strong,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
            detail?.let {
                Text(it, color = palette.muted, fontSize = 10.sp, lineHeight = 14.sp)
            }
        }
        if (saved) {
            Spacer(Modifier.width(10.dp))
            DesktopBadge("Guardada en la sesión", color = success)
        }
        Spacer(Modifier.width(10.dp))
        DarkButton(
            "Guardar meta",
            onSave,
            enabled = canSave,
            icon = DeskIconKind.SAVE,
            iconSize = 13.dp,
        )
    }
}

@Composable
private fun RequiredCard(
    requirement: UnitRequirement,
    currentU1: Double?,
    hasTwoUnits: Boolean,
    targetTitle: String,
) {
    val value = requirement.required
    val fraction =
        when {
            value == null -> null
            !requirement.reachable -> 1f
            else -> (value / 20.0).toFloat()
        }
    DesktopAccentCard(Modifier.fillMaxWidth()) {
        Text(
            "Nota necesaria en la $targetTitle",
            color = Color.White.copy(alpha = 0.88f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                requiredLabel(requirement),
                color = Color.White,
                fontSize = 42.sp,
                lineHeight = 46.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "/ 20",
                color = Color.White.copy(alpha = 0.70f),
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier.fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.28f))
        ) {
            if (fraction != null) {
                Box(
                    Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(Color.White)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            formulaText(requirement, currentU1, hasTwoUnits),
            color = Color.White.copy(alpha = 0.78f),
            fontSize = 11.sp,
            lineHeight = 15.sp,
        )
    }
}

private fun formulaText(
    requirement: UnitRequirement,
    currentU1: Double?,
    hasTwoUnits: Boolean,
): String {
    val required = requirement.required ?: return "Faltan datos para calcular la nota necesaria."
    if (!hasTwoUnits)
        return "El curso solo reporta una unidad: la meta final es la nota de esa unidad."
    if (currentU1 == null) return "Faltan datos para calcular la nota necesaria."
    if (!requirement.reachable) {
        val max = (currentU1 + 20.0) / 2.0
        return "Máximo posible = (${compactText(currentU1)} + 20) / 2 = ${fixedText(max, 1)}. La meta no se alcanza."
    }
    val final = (currentU1 + required) / 2.0
    return "Promedio del curso = (${compactText(currentU1)} + ${fixedText(required, 1)}) / 2 = ${fixedText(final, 1)}"
}

@Composable
private fun OtherGoalsCard(currentU1: Double?, hasTwoUnits: Boolean, targetShort: String) {
    val palette = LocalGlassPalette.current
    DesktopCard(Modifier.fillMaxWidth(), padding = 16.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(
                "Otras metas para el curso",
                color = palette.strong,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.weight(1f))
            Text("Nota en $targetShort", color = palette.faint, fontSize = 10.sp)
        }
        Spacer(Modifier.height(8.dp))
        otherGoalOptions.forEach { option ->
            val optionRequirement = requiredUnit2(currentU1, option, hasTwoUnits)
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Meta ${compactText(option)}", color = palette.muted, fontSize = 11.sp)
                Spacer(Modifier.weight(1f))
                TierChip(targetTier(optionRequirement))
                Spacer(Modifier.width(8.dp))
                Text(
                    requiredLabel(optionRequirement),
                    color = palette.strong,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.widthIn(min = 38.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                )
            }
        }
    }
}

@Composable
private fun TierChip(tier: TargetTier) {
    val palette = LocalGlassPalette.current
    val color =
        when (tier) {
            TargetTier.SEGURO -> successColor()
            TargetTier.ALCANZABLE -> palette.info
            TargetTier.EXIGENTE ->
                if (LocalDarkAppearance.current) Color(0xFFF0B44C) else Color(0xFF8A6110)
            TargetTier.MUY_EXIGENTE -> palette.accent
            TargetTier.SIN_DATOS -> palette.faint
        }
    DesktopBadge(tier.label, color = color)
}

@Composable
private fun RepartoCard(
    currentU1: Double?,
    currentEC: Double?,
    goal: Double?,
    unit: CourseGradeUnit,
) {
    val palette = LocalGlassPalette.current
    val combinations =
        requiredOther(
            currentU1 = currentU1,
            currentEC = currentEC,
            goal = goal,
            ecPercent = unit.ecPercent,
            edPercent = unit.edPercent,
            epPercent = unit.epPercent,
        )
    DesktopCard(Modifier.fillMaxWidth(), padding = 16.dp) {
        Text(
            "Si cambias el reparto",
            color = palette.strong,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            if (currentEC == null) {
                "Registra el Conocimiento de la Unidad 2 para ver cuánto necesitas en Producto."
            } else {
                "Con Conocimiento en ${compactText(currentEC)}, esto necesitas en Producto según tu Desempeño:"
            },
            color = palette.muted,
            fontSize = 10.sp,
            lineHeight = 14.sp,
        )
        Spacer(Modifier.height(10.dp))
        if (currentEC == null || goal == null) {
            DesktopEmpty("Sin datos suficientes para comparar el reparto.")
        } else {
            combinations.forEach { combination ->
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.card)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Desempeño ${compactText(combination.ed)}",
                        color = palette.muted,
                        fontSize = 11.sp,
                    )
                    Spacer(Modifier.weight(1f))
                    DeskIcon(DeskIconKind.ARROW_RIGHT, Modifier.size(11.dp), color = palette.faint)
                    Spacer(Modifier.weight(1f))
                    Text(
                        combination.ep?.let { "Producto ≥ ${fixedText(it, 1)}" }
                            ?: "Producto sin datos",
                        color = if (combination.ep != null) palette.indigo else palette.faint,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

// --- Primitivas locales -----------------------------------------------------

@Composable
private fun DarkButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 38.dp,
    icon: DeskIconKind? = null,
    iconSize: Dp = 14.dp,
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .height(height)
            .clip(shape)
            .background(if (enabled) palette.strong else palette.track)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            DeskIcon(
                icon,
                Modifier.size(iconSize),
                color = if (enabled) palette.base else palette.faint,
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            label,
            color = if (enabled) palette.base else palette.faint,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun requiredLabel(requirement: UnitRequirement): String {
    val value = requirement.required ?: return "—"
    return if (!requirement.reachable) "> 20" else fixedText(value, 1)
}

/** Quita los ceros finales para notas enteras: 13.0 → "13". */
private fun compactText(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else decimalText(value, 1)

private fun numericFilter(raw: String): String =
    raw.filter { it.isDigit() || it == ',' || it == '.' }.take(5)
