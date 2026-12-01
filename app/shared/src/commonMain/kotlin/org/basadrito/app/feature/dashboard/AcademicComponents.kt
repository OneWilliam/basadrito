package org.basadrito.app.feature.dashboard

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import org.basadrito.app.domain.academic.*
import org.basadrito.app.domain.courses.CourseSummary

internal fun academicNumber(value: Double) =
    if (value % 1.0 == 0.0) value.toLong().toString()
    else ((value * 100).roundToInt() / 100.0).toString()

@Composable
internal fun AcademicWarnings(feed: AcademicFeed, showLoading: Boolean = true) {
    if (showLoading && feed.isRefreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
}

@Composable
internal fun PendingTasks(feed: AcademicFeed, courses: List<CourseSummary>) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Text(
        "Tareas pendientes",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )
    val tasks = feed.snapshot.tasks
    val available =
        tasks?.filter { it.pending == true }?.sortedBy { it.dueAtEpochSeconds ?: Long.MAX_VALUE }
    when {
        tasks == null ->
            Text("Las tareas aún no están disponibles.", style = MaterialTheme.typography.bodySmall)
        available.isNullOrEmpty() && tasks.any { it.pending == null } ->
            Text("No se pudo comprobar el estado de las entregas.")
        available.isNullOrEmpty() && AcademicSection.TASKS in feed.failedSections ->
            Text("No se pudo comprobar si hay más tareas pendientes.")
        available.isNullOrEmpty() -> Text("No hay tareas pendientes.")
        else ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border =
                    androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                    ),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    (if (expanded) available else available.take(5)).forEach { task ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(task.name, fontWeight = FontWeight.SemiBold)
                            Text(
                                courses.firstOrNull { it.id == task.courseId }?.name
                                    ?: "Aula virtual",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            task.dueAtEpochSeconds?.let {
                                Text(
                                    "Entrega: ${(Instant.fromEpochSeconds(it) - 5.hours).toString().take(16).replace('T', ' ')}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (available.size > 5)
                        TextButton({ expanded = !expanded }) {
                            Text(if (expanded) "Ver menos" else "Ver todas (${available.size})")
                        }
                }
            }
    }
}
