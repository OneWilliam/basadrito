package org.basadrito.app.feature.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.basadrito.app.domain.academic.AcademicFeed
import org.basadrito.app.domain.academic.AcademicSection
import org.basadrito.app.domain.courses.CourseSummary
import kotlin.time.Instant
import org.basadrito.app.designsystem.HomeNotice
internal fun homeNotices(feed: AcademicFeed, courses: List<CourseSummary>, now: Instant): List<HomeNotice> {
    val tasks = feed.snapshot.tasks.orEmpty().filter { it.pending == true && it.dueAtEpochSeconds?.let { due ->
        due >= now.epochSeconds && due - now.epochSeconds <= 172800 } == true }.map {
        HomeNotice("task:${it.id}:${it.dueAtEpochSeconds}", "Tarea vence ${deadlineText(it.dueAtEpochSeconds, now.epochSeconds).lowercase()}",
            it.name + " · " + (courses.firstOrNull { course -> course.id == it.courseId }?.let { course -> courseDisplayName(course.name) } ?: "Aula virtual"), true)
    }
    val classes = courses.mapNotNull { course -> nextClass(course, courses, feed.snapshot.classes, now)?.let { row ->
        civilClassInstant(row.startIso)?.let { start ->
            val seconds = start.epochSeconds - now.epochSeconds
            if (seconds !in 1..3600) null else HomeNotice("class:${course.id}:${row.startIso}",
                "Tu clase empieza en ${(seconds + 59) / 60} min", "${courseDisplayName(course.name)} · ${row.startTime} – ${row.endTime} · ${row.detail}", false)
        }
    } }
    val issues = buildList {
        if (feed.tasksPartial) add(HomeNotice("sync:tasks-partial", "Algunas actividades no están disponibles",
            "Se muestran las tareas accesibles; algunas guardadas podrían estar desactualizadas.", false))
        if (feed.hasUnknownTaskStatus) add(HomeNotice("sync:task-status", "No se pudo confirmar el estado de algunas tareas",
            "Los pendientes pueden estar incompletos. Actualiza cuando haya conexión.", false))
        (if (feed.tasksPartial) feed.failedSections - AcademicSection.TASKS else feed.failedSections).forEach { section ->
            val name = when (section) {
                AcademicSection.CREDITS -> "créditos"; AcademicSection.SCHEDULE -> "horario"
                AcademicSection.ATTENDANCE -> "asistencia"; AcademicSection.TEACHERS -> "docentes"; AcademicSection.TASKS -> "tareas"
            }
            add(HomeNotice("sync:academic:$section", "No se pudo actualizar $name", "Se conserva la información disponible.", false))
        }
        if (feed.storageFailed) add(HomeNotice("sync:academic-storage", "No se pudo actualizar la copia sin conexión", "Parte de los datos no pudo leerse o guardarse.", false))
    }
    return issues + classes + tasks
}

/** In-app upcoming notices use available academic data; this is not a push delivery history. */
@Composable internal fun HomeNotifications(notices: List<HomeNotice>, read: List<String>, onRead: (List<String>) -> Unit, onDismiss: () -> Unit) {
    var filter by rememberSaveable { mutableStateOf("Todas") }
    val unread = notices.count { it.id !in read }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 420.dp, max = 636.dp), shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Column(Modifier.padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Notificaciones", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    FilledTonalIconButton(onDismiss, modifier = Modifier.size(44.dp).semantics { contentDescription = "Cerrar notificaciones" }) { Text("×", fontSize = 26.sp) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("$unread sin leer", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton({ onRead((read + notices.map { it.id }).distinct()) }, enabled = unread > 0) { Text("Marcar todas como leídas", fontSize = 11.sp) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("Todas", "Tareas", "Avisos").forEach { name ->
                        FilterChip(filter == name, { filter = name }, label = { Text(if (name == "Todas") "Todas $unread" else name, fontSize = 12.sp) })
                    }
                }
                val shown = notices.filter { filter == "Todas" || (filter == "Tareas") == it.task }
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Avisos", fontSize = 12.sp, modifier = Modifier.padding(vertical = 10.dp))
                    if (shown.isEmpty()) Text("No hay notificaciones disponibles.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 24.dp))
                    shown.forEach { notice ->
                        Surface(onClick = { onRead((read + notice.id).distinct()) }, shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), color = MaterialTheme.colorScheme.surface) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                                    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { HomeClock(Modifier.size(22.dp)) }
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(notice.title, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text(notice.detail, fontSize = 11.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (notice.id !in read) Badge(Modifier.size(8.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
