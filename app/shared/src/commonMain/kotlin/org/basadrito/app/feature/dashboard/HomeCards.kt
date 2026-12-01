package org.basadrito.app.feature.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.time.Instant
import org.basadrito.app.designsystem.*
import org.basadrito.app.domain.academic.*
import org.basadrito.app.domain.courses.CourseSummary

@Composable
internal fun HomeChevron(expanded: Boolean, description: String) {
    val ink =
        if (org.basadrito.app.designsystem.LocalDarkAppearance.current) Color.White
        else MaterialTheme.colorScheme.onBackground
    Canvas(Modifier.size(22.dp).semantics { contentDescription = description }) {
        val y = if (expanded) .6f else .4f
        drawPath(
            Path().apply {
                moveTo(size.width * .25f, size.height * y)
                lineTo(size.width * .5f, size.height * (1f - y))
                lineTo(size.width * .75f, size.height * y)
            },
            ink,
            style = Stroke(2.dp.toPx()),
        )
    }
}

@Composable
internal fun HomeClock(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Canvas(modifier.size(12.dp)) {
        drawCircle(color, radius = size.minDimension * .42f, style = Stroke(1.4.dp.toPx()))
        drawLine(color, center, Offset(center.x, size.height * .22f), 1.4.dp.toPx())
        drawLine(color, center, Offset(size.width * .72f, size.height * .62f), 1.4.dp.toPx())
    }
}

@Composable
internal fun CompactAcademicOverview(feed: AcademicFeed, courses: List<CourseSummary>) {
    val credits = feed.snapshot.credits
    val progress = academicWeek(courses, kotlin.time.Clock.System.now().epochSeconds)
    val palette = LocalGlassPalette.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 116.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Column(
            Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Avance curricular", fontSize = 11.sp, lineHeight = 14.sp, color = palette.faint)
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                val track = palette.track.copy(alpha = 0.55f)
                val ink = palette.accent
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(
                        track,
                        radius = size.minDimension / 2 - 2.dp.toPx(),
                        style = Stroke(3.dp.toPx()),
                    )
                    credits?.let {
                        drawArc(
                            ink,
                            -90f,
                            it.fraction.toFloat() * 360f,
                            false,
                            style = Stroke(3.dp.toPx()),
                        )
                    }
                }
                Text(
                    credits?.let { "${academicNumber(it.fraction * 100)} %" } ?: "—",
                    fontSize = 9.sp,
                    lineHeight = 14.sp,
                    color = palette.strong,
                )
            }
            Text(
                credits?.let {
                    "${academicNumber(it.approved)} / ${academicNumber(it.total)} créditos"
                } ?: if (feed.isRefreshing) "Consultando créditos" else "Créditos sin datos",
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                color = palette.strong,
            )
            Text("Aprobados / malla", fontSize = 9.sp, lineHeight = 12.sp, color = palette.faint)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Semana académica", fontSize = 11.sp, lineHeight = 14.sp, color = palette.faint)
            Text(
                progress?.let { "Semana ${it.first}" } ?: "Por confirmar",
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
                color = palette.strong,
            )
            LinearProgressIndicator(
                progress = { progress?.let { it.first.toFloat() / it.second } ?: 0f },
                modifier = Modifier.fillMaxWidth().height(16.dp),
                color = palette.info,
                trackColor = palette.track,
                drawStopIndicator = {},
            )
            Text(
                progress?.let {
                    "Progreso: ${(it.first * 100.0 / it.second).roundToInt()} %\n${it.first} de ${it.second} semanas"
                } ?: "Fechas del período\nno disponibles",
                fontSize = 9.sp,
                lineHeight = 16.sp,
                color = palette.faint,
            )
        }
    }
}

internal fun academicWeek(courses: List<CourseSummary>, now: Long): Pair<Int, Int>? {
    val names =
        courses
            .map {
                Regex("^(\\d{2})-(I{1,2})\\s").find(it.name.trim())?.let { match ->
                    "20${match.groupValues[1]}-${match.groupValues[2]}"
                }
            }
            .distinct()
    // No se elige el período de la primera matrícula cuando hay varios.
    if (names.size > 1) return null
    val term = InstitutionalAcademicCalendar.terms.singleOrNull { it.id == names.singleOrNull() }
    return if (term != null) term.weekOn(org.basadrito.app.domain.calendar.institutionDate(now))
    else courseWeek(courses, now)
}

/** A course interval is only a fallback when every enrolled course agrees on both boundaries. */
internal fun courseWeek(courses: List<CourseSummary>, now: Long): Pair<Int, Int>? {
    val ranges =
        courses
            .map {
                (it.startsAtEpochSeconds ?: return null) to (it.endsAtEpochSeconds ?: return null)
            }
            .distinct()
    val range = ranges.singleOrNull() ?: return null
    if (range.second <= range.first || now !in range.first until range.second) return null
    val weeks = ceil((range.second - range.first) / 604800.0).toInt()
    if (weeks !in 1..60) return null
    return ((now - range.first) / 604800).toInt() + 1 to weeks
}

@Composable
internal fun HomeCourseCard(
    course: CourseSummary,
    allCourses: List<CourseSummary>,
    academic: AcademicSnapshot,
    now: Instant,
    onOpen: () -> Unit,
) {
    val next = nextClass(course, allCourses, academic.classes, now)
    val start = next?.let { civilClassInstant(it.startIso) }
    val minutes = start?.let { ((it.epochSeconds - now.epochSeconds + 59) / 60).coerceAtLeast(0) }
    val nextLabel =
        when {
            minutes == null -> null
            minutes == 0L -> "En curso"
            minutes < 60 -> "En $minutes min"
            minutes < 1440 -> "En ${(minutes + 59) / 60} h"
            else -> next.day.takeIf { it.isNotBlank() } ?: "Próximamente"
        }
    Surface(
        onClick = onOpen,
        modifier = Modifier.width(172.dp).testTag("home-course-${course.id}"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 3.dp,
    ) {
        Column(
            Modifier.heightIn(min = 112.dp).padding(6.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (minutes != null)
                    Surface(
                        color = MaterialTheme.colorScheme.onSurface,
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            HomeClock(color = MaterialTheme.colorScheme.surface)
                            Text(
                                nextLabel.orEmpty(),
                                fontSize = 9.sp,
                                lineHeight = 12.sp,
                                color = MaterialTheme.colorScheme.surface,
                            )
                        }
                    }
                Text(
                    if (next != null) "Próxima clase"
                    else if (academic.classes == null) "Horario no disponible"
                    else "Sin próxima clase",
                    fontSize = 9.sp,
                    lineHeight = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                courseDisplayName(course.name).lowercase().replaceFirstChar { it.uppercase() },
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                HomeClock()
                Text(
                    next?.let { "${it.startTime} – ${it.endTime}" } ?: "Sin fecha próxima",
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                next
                    ?.detail
                    ?.takeIf { it.isNotBlank() }
                    ?.let {
                        Text(
                            "· $it",
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
            }
        }
    }
}

@Composable
internal fun CompactPendingTasks(
    feed: AcademicFeed,
    courses: List<CourseSummary>,
    now: Instant,
    heading: String = "Tareas pendientes",
    compact: Boolean = false,
    onOpen: (() -> Unit)? = null,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val tasks =
        feed.snapshot.tasks
            ?.filter { it.pending == true }
            ?.sortedBy { it.dueAtEpochSeconds ?: Long.MAX_VALUE }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            heading,
            fontSize = if (compact) 12.sp else 16.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (onOpen != null)
            TextButton(
                onOpen,
                modifier = Modifier.height(28.dp),
                contentPadding = PaddingValues(0.dp),
            ) {
                Text("Ver calendario", fontSize = 10.sp)
            }
        else if (tasks != null && tasks.size > 2)
            TextButton(
                { expanded = !expanded },
                modifier = Modifier.height(28.dp),
                contentPadding = PaddingValues(2.dp),
            ) {
                Text(if (expanded) "Ver menos" else "Ver todas (${tasks.size})", fontSize = 12.sp)
            }
    }
    when {
        tasks == null -> Text("Las tareas aún no están disponibles.", fontSize = 12.sp)
        tasks.isEmpty() ->
            Text(
                if (feed.tasksPartial || feed.snapshot.tasks?.any { it.pending == null } == true)
                    "No se pudo confirmar la lista completa."
                else "No hay tareas pendientes.",
                fontSize = 12.sp,
            )
        else ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border =
                    if (compact) null
                    else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    Modifier.fillMaxWidth()
                        .padding(horizontal = if (compact) 0.dp else 12.dp, vertical = 4.dp)
                ) {
                    (if (expanded) tasks else tasks.take(2)).forEach { task ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    task.name,
                                    fontSize = if (compact) 12.sp else 14.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    courses
                                        .firstOrNull { it.id == task.courseId }
                                        ?.let { courseDisplayName(it.name) } ?: "Aula virtual",
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            val urgent =
                                task.dueAtEpochSeconds?.let { it - now.epochSeconds <= 86400 } ==
                                    true
                            Surface(
                                shape = RoundedCornerShape(30.dp),
                                color =
                                    if (urgent) MaterialTheme.colorScheme.errorContainer
                                    else MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    HomeClock(
                                        color =
                                            if (urgent) MaterialTheme.colorScheme.onErrorContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        deadlineText(task.dueAtEpochSeconds, now.epochSeconds),
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        color =
                                            if (urgent) MaterialTheme.colorScheme.onErrorContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
    }
}

@Composable
internal fun DesktopAcademicOverview(
    feed: AcademicFeed,
    courses: List<CourseSummary>,
    now: Instant,
) {
    val credits = feed.snapshot.credits
    val week = academicWeek(courses, now.epochSeconds)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Avance curricular",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                credits?.let { "${academicNumber(it.approved)} / ${academicNumber(it.total)}" }
                    ?: "—",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                credits?.let { "${academicNumber(it.fraction * 100)} % de créditos aprobados" }
                    ?: "Créditos sin datos",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LinearProgressIndicator(
                progress = { credits?.fraction?.toFloat() ?: 0f },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                drawStopIndicator = {},
            )
            Text(
                credits?.let { "Restantes ${academicNumber(it.total - it.approved)} · En curso —" }
                    ?: "Pendiente de confirmar",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Semana académica",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                week?.let { "${it.first} de ${it.second}" } ?: "—",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                week?.let { "${(it.first * 100.0 / it.second).roundToInt()} % del período" }
                    ?: "Fechas por confirmar",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LinearProgressIndicator(
                progress = { week?.let { it.first.toFloat() / it.second } ?: 0f },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                color = Color(0xFF6FBBE3),
                drawStopIndicator = {},
            )
        }
    }
}

@Composable
internal fun ExpandedAcademicOverview(
    feed: AcademicFeed,
    courses: List<CourseSummary>,
    now: Instant,
    onCourses: () -> Unit,
    onCalendar: () -> Unit,
    showCredits: Boolean = true,
) {
    Spacer(Modifier.height(12.dp))
    HorizontalDivider()
    Spacer(Modifier.height(12.dp))
    if (showCredits) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Créditos", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            TextButton(
                {},
                enabled = false,
                modifier = Modifier.height(28.dp),
                contentPadding = PaddingValues(0.dp),
            ) {
                Text("Ver malla", fontSize = 10.sp)
            }
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { feed.snapshot.credits?.fraction?.toFloat() ?: 0f },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            drawStopIndicator = {},
        )
        Text(
            feed.snapshot.credits?.let {
                "Aprobados ${academicNumber(it.approved)} · En curso — · Restantes ${academicNumber(it.total - it.approved)}"
            } ?: "Créditos pendientes de confirmar",
            fontSize = 9.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        HorizontalDivider()
        Spacer(Modifier.height(12.dp))
    }
    Text("Promedio ponderado", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("—", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Button(
            {},
            enabled = false,
            modifier = Modifier.height(32.dp),
            shape = RoundedCornerShape(24.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
        ) {
            Text("Simular nota", fontSize = 11.sp)
        }
    }
    Text(
        "Sin calificaciones finales del período.",
        fontSize = 11.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(12.dp))
    HorizontalDivider()
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Asistencias", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        TextButton(
            onCourses,
            modifier = Modifier.height(28.dp),
            contentPadding = PaddingValues(0.dp),
        ) {
            Text("Ver todas", fontSize = 10.sp)
        }
    }
    val attendance = feed.snapshot.attendance
    if (attendance.isNullOrEmpty())
        Text(
            "Asistencias sin datos",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    else
        attendance.take(4).chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { row ->
                    Column(Modifier.weight(1f).padding(bottom = 8.dp)) {
                        Row {
                            Text(
                                courseDisplayName(row.course),
                                Modifier.weight(1f),
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                row.percentage?.let { "${academicNumber(it)} %" } ?: "—",
                                fontSize = 10.sp,
                            )
                        }
                        row.percentage?.let {
                            LinearProgressIndicator(
                                progress = { it.toFloat() / 100 },
                                modifier = Modifier.fillMaxWidth().height(4.dp),
                                color = Color(0xFF6FBBE3),
                                drawStopIndicator = {},
                            )
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    HorizontalDivider()
    Spacer(Modifier.height(4.dp))
    CompactPendingTasks(
        feed,
        courses,
        now,
        "Próximas evaluaciones",
        compact = true,
        onOpen = onCalendar,
    )
}
