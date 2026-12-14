package org.basadrito.app.feature.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.Clock
import org.basadrito.app.designsystem.DeskIcon
import org.basadrito.app.designsystem.DeskIconKind
import org.basadrito.app.domain.academic.*
import org.basadrito.app.domain.courses.CourseSummary

internal fun courseHeaderLabel(courses: List<CourseSummary>): String {
    val periods =
        courses
            .map {
                Regex("^(\\d{2})-(I{1,2})\\s").find(it.name.trim())?.let { m ->
                    "20${m.groupValues[1]}-${m.groupValues[2]}"
                }
            }
            .distinct()
    val period = periods.singleOrNull()
    val week = academicWeek(courses, Clock.System.now().epochSeconds)?.first
    return (period?.let { "Semestre $it · " } ?: "") +
        "${courses.size} cursos" +
        (week?.let { " · Semana $it" } ?: "")
}

@Composable
internal fun CourseCard(
    course: CourseSummary,
    index: Int,
    academic: AcademicSnapshot = AcademicSnapshot(),
    allCourses: List<CourseSummary> = listOf(course),
    onClick: () -> Unit = {},
) {
    val accent = MaterialTheme.colorScheme.primary
    val classes =
        remember(course, academic.classes, allCourses) {
            matchingCourseClasses(course, allCourses, academic.classes)
        }
    val attendance =
        remember(course, academic.attendance, allCourses) {
            uniqueCourseMatch(course, allCourses, academic.attendance) { it.course }?.percentage
        }
    val tasks =
        remember(course.id, academic.tasks) { academic.tasks?.filter { it.courseId == course.id } }
    val known = !academic.tasksPartial && tasks != null && tasks.none { it.pending == null }
    val pending = if (known) tasks.count { it.pending == true } else null
    val overdue =
        if (known)
            tasks.count {
                it.pending == true &&
                    it.dueAtEpochSeconds?.let { due -> due < Clock.System.now().epochSeconds } ==
                        true
            }
        else null
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 1.dp,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CourseGlyph(course, 38.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    courseDisplayName(course.name),
                    Modifier.weight(1f),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                    Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                        DeskIcon(
                            DeskIconKind.CHEVRON_RIGHT,
                            Modifier.size(15.dp),
                            MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        academic.teachers?.get(course.id) ?: "Docente sin datos",
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        classes
                            ?.map { it.detail }
                            ?.filter(String::isNotBlank)
                            ?.distinct()
                            ?.joinToString(" · ")
                            ?.takeIf { it.isNotBlank() } ?: "Ubicación sin datos",
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val days = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado")
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        days.forEachIndexed { dayIndex, day ->
                            val active =
                                classes?.any { it.day.equals(day, ignoreCase = true) } == true
                            Box(
                                Modifier.size(20.dp)
                                    .background(
                                        if (active) accent
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                        CircleShape,
                                    )
                                    .semantics {
                                        selected = active
                                        contentDescription =
                                            "$day: ${if (classes == null) "horario sin datos" else if (active) "con clase" else "sin clase"}"
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    listOf("L", "M", "X", "J", "V", "S")[dayIndex],
                                    style =
                                        MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            lineHeight = 10.sp,
                                            lineHeightStyle =
                                                LineHeightStyle(
                                                    LineHeightStyle.Alignment.Center,
                                                    LineHeightStyle.Trim.Both,
                                                ),
                                        ),
                                    color =
                                        if (active) Color(0xFF141416)
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                CountTile(pending, "Pendientes")
                CountTile(overdue, "Sin entregar", overdue != null && overdue > 0)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Asistencia",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LinearProgressIndicator(
                    progress = { attendance?.toFloat()?.div(100) ?: 0f },
                    modifier = Modifier.weight(1f).height(4.dp),
                    color = accent,
                    trackColor = MaterialTheme.colorScheme.outlineVariant,
                    drawStopIndicator = {},
                )
                Text(attendance?.let { "${academicNumber(it)} %" } ?: "—", fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun CountTile(value: Int?, label: String, overdue: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color =
            if (overdue) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            Modifier.width(62.dp).padding(vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                value?.toString() ?: "—",
                fontSize = 20.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                label,
                fontSize = 9.sp,
                lineHeight = 12.sp,
                color =
                    if (overdue) MaterialTheme.colorScheme.onErrorContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
