package org.basadrito.app.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.basadrito.app.designsystem.*
import org.basadrito.app.domain.calendar.*
import org.basadrito.app.feature.agenda.PersonalItemEditor
import org.basadrito.app.feature.dashboard.institutionDateLabel
import kotlin.time.Instant

@Composable
fun CalendarRoute(createViewModel: () -> CalendarViewModel, onBack: () -> Unit) {
    val model: CalendarViewModel = viewModel { createViewModel() }
    val month by model.month.collectAsStateWithLifecycle()
    val state by model.state.collectAsStateWithLifecycle()
    val own by model.personalItems.collectAsStateWithLifecycle()
    val error by model.errorMessage.collectAsStateWithLifecycle()
    val notifications = LocalNotificationCenter.current
    val warnings = buildList {
        if (state.scheduleRefreshFailed) add(HomeNotice("calendar:schedule", "No se pudo actualizar el horario", "Se conserva la información disponible.", false))
        if (state.tasksRefreshFailed && !state.tasksPartial) add(HomeNotice("calendar:tasks", "No se pudieron actualizar las tareas", "Se conserva la información disponible.", false))
        if (state.tasksPartial) add(HomeNotice("sync:tasks-partial", "Algunas actividades no están disponibles", "Se muestran las tareas accesibles; algunas guardadas podrían estar desactualizadas.", false))
        if (state.refreshFailed && !state.scheduleRefreshFailed && !state.tasksRefreshFailed) add(HomeNotice("calendar:refresh", "No se pudo actualizar el calendario", "Se conserva la información disponible.", false))
        if (state.storageFailed) add(HomeNotice("calendar:storage", "No se pudo actualizar la agenda guardada", "Parte de la información no pudo leerse o guardarse.", false))
        error?.let { add(HomeNotice("calendar:personal", "No se pudo actualizar la agenda", it, false)) }
    }
    LaunchedEffect(warnings, notifications) { notifications?.publish("calendar", warnings) }
    val today = institutionToday()
    var day by rememberSaveable(month.key) { mutableStateOf(today.takeIf { it.startsWith(month.key) } ?: month.firstDate) }
    var filter by rememberSaveable { mutableStateOf("Todo") }
    var edit by remember { mutableStateOf<PersonalItem?>(null) }
    var detail by remember { mutableStateOf<CalendarEvent?>(null) }
    var filtersOpen by remember { mutableStateOf(false) }
    edit?.let { PersonalItemEditor(it, { edit = null }, model::save, model::delete) }
    detail?.let { event -> AlertDialog(onDismissRequest = { detail = null }, title = { Text(event.title) },
        text = { Text("${event.date} ${event.time.orEmpty()}\n${event.origin.label()}\n${event.detail}") },
        confirmButton = { TextButton({ detail = null }) { Text("Cerrar") } }) }
    if (filtersOpen) AlertDialog(onDismissRequest = { filtersOpen = false }, title = { Text("Fuentes del calendario") },
        text = { Text("Académico reúne clases y entregas. Mis eventos incluye tus tareas, eventos y exámenes. Los eventos institucionales aún no están disponibles.") },
        confirmButton = { TextButton({ model.reload(includeTasks = true); filtersOpen = false }) { Text("Actualizar agenda") } },
        dismissButton = { TextButton({ filtersOpen = false }) { Text("Cerrar") } })
    val scroll = rememberLazyListState()
    val scrolled by remember { derivedStateOf { scroll.firstVisibleItemIndex > 0 || scroll.firstVisibleItemScrollOffset > 0 } }
    // Index once per feed update instead of searching the entire month for every cell.
    val byDate = remember(state.events) { state.events.groupBy { it.date } }
    val events = remember(byDate, day, filter) { byDate[day].orEmpty().filter {
        when (filter) {
            "Académico" -> it.origin == CalendarOrigin.CLASS || it.origin == CalendarOrigin.MOODLE
            "Universidad" -> false
            "Mis eventos" -> it.origin != CalendarOrigin.CLASS && it.origin != CalendarOrigin.MOODLE
            else -> true
        }
    } }
    val weekEvents = remember(state.events, today) {
        val current = CalendarMonth.containing(today)
        val offset = (current.mondayOffset + today.takeLast(2).toInt() - 1) % 7
        val start = Instant.parse("${today}T00:00:00Z").epochSeconds - offset * 86400L
        state.events.filter { Instant.parse("${it.date}T00:00:00Z").epochSeconds in start until start + 7 * 86400L }
    }
    val deliveries = weekEvents.count { it.origin == CalendarOrigin.MOODLE || it.origin == CalendarOrigin.PERSONAL_TASK }
    val exams = weekEvents.count { it.origin == CalendarOrigin.PERSONAL_EXAM }
    val personalEvents = weekEvents.count { it.origin == CalendarOrigin.PERSONAL_EVENT }
    val current = CalendarMonth.containing(today)
    val monday = today.takeLast(2).toInt() - (current.mondayOffset + today.takeLast(2).toInt() - 1) % 7
    val summary = if (month != current || monday < 1 || monday + 6 > current.days)
        "${state.events.size} actividades disponibles este mes"
    else "Esta semana: ${if (state.hasTasks) "$deliveries ${if (deliveries == 1) "entrega" else "entregas"}" else "entregas sin datos"} · $exams ${if (exams == 1) "examen" else "exámenes"} · $personalEvents ${if (personalEvents == 1) "evento" else "eventos"}"
    FeatureScreen("Calendario", onBack, scrolled = scrolled) {
        Column(Modifier.fillMaxSize().background(if (LocalDarkAppearance.current) MaterialTheme.colorScheme.background else Color(0xFFF3F3F5))) {
            LazyColumn(Modifier.weight(1f), state = scroll, contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "month") {
                    Box(Modifier.fillMaxWidth()) {
                        FeatureBackdrop(Modifier.matchParentSize())
                        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 76.dp, bottom = 12.dp)) {
                            Text(summary,
                                fontSize = 12.sp, color = if (LocalDarkAppearance.current) Color.White else BasadritoColors.ink)
                            Spacer(Modifier.height(8.dp))
                            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
                                Column(Modifier.padding(10.dp)) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                        IconButton({ model.moveMonth(-1) }, Modifier.size(32.dp).semantics { contentDescription = "Mes anterior" }) { Text("‹", fontSize = 24.sp) }
                                        Text("${monthNames[month.month - 1]} ${month.year}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                        IconButton({ model.moveMonth(1) }, Modifier.size(32.dp).semantics { contentDescription = "Mes siguiente" }) { Text("›", fontSize = 24.sp) }
                                    }
                                    Row(Modifier.padding(vertical = 6.dp)) { listOf("L", "M", "X", "J", "V", "S", "D").forEach {
                                        Text(it, Modifier.weight(1f).wrapContentWidth(), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    } }
                                    repeat((month.mondayOffset + month.days + 6) / 7) { row -> Row {
                                        repeat(7) { column ->
                                            val value = row * 7 + column - month.mondayOffset + 1
                                            Box(Modifier.weight(1f).height(42.dp), contentAlignment = Alignment.TopCenter) {
                                                if (value in 1..month.days) {
                                                    val date = month.date(value)
                                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                        TextButton({ day = date }, modifier = Modifier.size(32.dp), contentPadding = PaddingValues(0.dp),
                                                            colors = ButtonDefaults.textButtonColors(containerColor = if (day == date) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                                                contentColor = if (day == date) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface)) { Text(value.toString(), fontSize = 12.sp) }
                                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                            byDate[date].orEmpty().map { it.origin.dotColor() }.distinct().take(3).forEach { color ->
                                                                Box(Modifier.size(4.dp).background(color, CircleShape))
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    } }
                                }
                            }
                        }
                    }
                }
                item(key = "filters") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                      Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Todo", "Académico", "Universidad", "Mis eventos").forEach { option ->
                            FilterChip(selected = filter == option, enabled = option != "Universidad", onClick = { filter = option },
                                shape = RoundedCornerShape(20.dp), border = null,
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.onSurface,
                                    selectedLabelColor = MaterialTheme.colorScheme.surface, containerColor = MaterialTheme.colorScheme.surface),
                                label = { Text(option, fontSize = 11.sp) })
                        }
                      }
                        IconButton({ filtersOpen = true }, Modifier.size(32.dp).semantics { contentDescription = "Filtros del calendario" }) { Text("☷", fontSize = 20.sp) }
                    }
                }
                item(key = "status") {
                    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (state.isRefreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
                        if (!state.hasSchedule || !state.hasTasks) Text("${if (!state.hasSchedule) "Horario no disponible. " else ""}${if (!state.hasTasks) "Entregas no disponibles." else ""}", fontSize = 11.sp)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text((if (day == today) "Hoy · " else "") + institutionDateLabel(day).replaceFirstChar { it.lowercase() }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("${events.size} ${if (events.size == 1) "actividad" else "actividades"}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (events.isEmpty()) Text("No hay actividades para este día y filtro.", fontSize = 12.sp)
                    }
                }
                items(events, key = { it.id }) { event ->
                    Surface(onClick = {
                        if (event.id.startsWith("personal:")) edit = own.firstOrNull { it.id == event.id.removePrefix("personal:") }
                        else detail = event
                    }, modifier = Modifier.padding(horizontal = 16.dp), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface) {
                        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(32.dp).background(event.origin.dotColor().copy(alpha = .12f), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                                Text(when(event.origin) { CalendarOrigin.CLASS -> "◇"; CalendarOrigin.MOODLE -> "▤"; else -> "✎" }, color = event.origin.dotColor(), fontSize = 20.sp)
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(event.title, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(listOf(event.detail, event.time.orEmpty(), if (event.completed == true) "Completada" else "").filter { it.isNotBlank() }.joinToString(" · "),
                                    fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Surface(shape = RoundedCornerShape(12.dp), color = event.origin.dotColor().copy(alpha = .12f)) {
                                Text(if (event.origin == CalendarOrigin.CLASS) "Clase" else if (event.origin == CalendarOrigin.MOODLE) "Moodle" else "Agregado por ti",
                                    Modifier.padding(horizontal = 8.dp, vertical = 3.dp), fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
            Button({ edit = PersonalItem("", "", kind = PersonalKind.EVENT, date = day) }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onSurface, contentColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp)) { Text("+  Agregar evento", fontSize = 14.sp) }
        }
    }
}

private val monthNames = listOf("Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre")
private fun CalendarOrigin.dotColor(): Color = when (this) {
    CalendarOrigin.CLASS -> Color(0xFF4C86E9)
    CalendarOrigin.MOODLE, CalendarOrigin.PERSONAL_TASK -> Color(0xFFF25D7D)
    CalendarOrigin.PERSONAL_EVENT -> Color(0xFF29AD80)
    CalendarOrigin.PERSONAL_EXAM -> Color(0xFFF29B45)
}
private fun CalendarOrigin.label(): String = when (this) {
    CalendarOrigin.CLASS -> "Clase · Intranet"; CalendarOrigin.MOODLE -> "Moodle"
    CalendarOrigin.PERSONAL_TASK -> "Mi tarea"; CalendarOrigin.PERSONAL_EVENT -> "Mi evento"; CalendarOrigin.PERSONAL_EXAM -> "Mi examen"
}
