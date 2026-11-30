package org.basadrito.app.feature.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.time.Clock
import kotlin.time.Instant
import org.basadrito.app.designsystem.*
import org.basadrito.app.domain.calendar.*
import org.basadrito.app.feature.agenda.PersonalItemEditor
import org.basadrito.app.feature.dashboard.institutionDateLabel

@Composable
fun CalendarRoute(createViewModel: () -> CalendarViewModel, onBack: () -> Unit) {
    val model: CalendarViewModel = viewModel { createViewModel() }
    val month by model.month.collectAsStateWithLifecycle()
    val state by model.state.collectAsStateWithLifecycle()
    val own by model.personalItems.collectAsStateWithLifecycle()
    val error by model.errorMessage.collectAsStateWithLifecycle()
    val notifications = LocalNotificationCenter.current
    val warnings = buildList {
        if (state.scheduleRefreshFailed)
            add(
                HomeNotice(
                    "calendar:schedule",
                    "No se pudo actualizar el horario",
                    "Se conserva la información disponible.",
                    false,
                )
            )
        if (state.tasksRefreshFailed && !state.tasksPartial)
            add(
                HomeNotice(
                    "calendar:tasks",
                    "No se pudieron actualizar las tareas",
                    "Se conserva la información disponible.",
                    false,
                )
            )
        if (state.tasksPartial)
            add(
                HomeNotice(
                    "sync:tasks-partial",
                    "Algunas actividades no están disponibles",
                    "Se muestran las tareas accesibles; algunas guardadas podrían estar desactualizadas.",
                    false,
                )
            )
        if (state.refreshFailed && !state.scheduleRefreshFailed && !state.tasksRefreshFailed)
            add(
                HomeNotice(
                    "calendar:refresh",
                    "No se pudo actualizar el calendario",
                    "Se conserva la información disponible.",
                    false,
                )
            )
        if (state.storageFailed)
            add(
                HomeNotice(
                    "calendar:storage",
                    "No se pudo actualizar la agenda guardada",
                    "Parte de la información no pudo leerse o guardarse.",
                    false,
                )
            )
        error?.let {
            add(HomeNotice("calendar:personal", "No se pudo actualizar la agenda", it, false))
        }
    }
    LaunchedEffect(warnings, notifications) { notifications?.publish("calendar", warnings) }
    val today = institutionToday()
    var day by
        rememberSaveable(month.key) {
            mutableStateOf(today.takeIf { it.startsWith(month.key) } ?: month.firstDate)
        }
    var filter by rememberSaveable { mutableStateOf("Todo") }
    // Las fuentes solo filtran la vista de escritorio. Universidad todavía no tiene datos.
    var sourceMoodle by rememberSaveable { mutableStateOf(true) }
    var sourceIntranet by rememberSaveable { mutableStateOf(true) }
    var sourcePersonal by rememberSaveable { mutableStateOf(true) }
    var edit by remember { mutableStateOf<PersonalItem?>(null) }
    var detail by remember { mutableStateOf<CalendarEvent?>(null) }
    var filtersOpen by remember { mutableStateOf(false) }
    edit?.let { PersonalItemEditor(it, { edit = null }, model::save, model::delete) }
    detail?.let { event ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(event.title) },
            text = {
                Text(
                    "${event.date} ${event.time.orEmpty()}\n${event.origin.label()}\n${event.detail}"
                )
            },
            confirmButton = { TextButton({ detail = null }) { Text("Cerrar") } },
        )
    }
    if (filtersOpen)
        AlertDialog(
            onDismissRequest = { filtersOpen = false },
            title = { Text("Fuentes del calendario") },
            text = {
                Text(
                    "Académico reúne clases y entregas. Mis eventos incluye tus tareas, eventos y exámenes. Los eventos institucionales aún no están disponibles."
                )
            },
            confirmButton = {
                TextButton({
                    model.reload(includeTasks = true)
                    filtersOpen = false
                }) {
                    Text("Actualizar agenda")
                }
            },
            dismissButton = { TextButton({ filtersOpen = false }) { Text("Cerrar") } },
        )
    val scroll = rememberLazyListState()
    val scrolled by remember {
        derivedStateOf {
            scroll.firstVisibleItemIndex > 0 || scroll.firstVisibleItemScrollOffset > 0
        }
    }
    // Indexa una vez por actualización en lugar de recorrer el mes entero por celda.
    val byDate = remember(state.events) { state.events.groupBy { it.date } }
    val events =
        remember(byDate, day, filter) {
            byDate[day].orEmpty().filter {
                when (filter) {
                    "Académico" ->
                        it.origin == CalendarOrigin.CLASS || it.origin == CalendarOrigin.MOODLE
                    "Universidad" -> false
                    "Mis eventos" ->
                        it.origin != CalendarOrigin.CLASS && it.origin != CalendarOrigin.MOODLE
                    else -> true
                }
            }
        }
    val weekEvents =
        remember(state.events, today) {
            val current = CalendarMonth.containing(today)
            val offset = (current.mondayOffset + today.takeLast(2).toInt() - 1) % 7
            val start = Instant.parse("${today}T00:00:00Z").epochSeconds - offset * 86400L
            state.events.filter {
                Instant.parse("${it.date}T00:00:00Z").epochSeconds in start until start + 7 * 86400L
            }
        }
    val deliveries = weekEvents.count {
        it.origin == CalendarOrigin.MOODLE || it.origin == CalendarOrigin.PERSONAL_TASK
    }
    val exams = weekEvents.count { it.origin == CalendarOrigin.PERSONAL_EXAM }
    val personalEvents = weekEvents.count { it.origin == CalendarOrigin.PERSONAL_EVENT }
    val current = CalendarMonth.containing(today)
    val monday =
        today.takeLast(2).toInt() - (current.mondayOffset + today.takeLast(2).toInt() - 1) % 7
    val summary =
        if (month != current || monday < 1 || monday + 6 > current.days)
            "${state.events.size} actividades disponibles este mes"
        else
            "Esta semana: ${if (state.hasTasks) "$deliveries ${if (deliveries == 1) "entrega" else "entregas"}" else "entregas sin datos"} · $exams ${if (exams == 1) "examen" else "exámenes"} · $personalEvents ${if (personalEvents == 1) "evento" else "eventos"}"
    val openEvent = { event: CalendarEvent ->
        if (event.id.startsWith("personal:"))
            edit = own.firstOrNull { it.id == event.id.removePrefix("personal:") }
        else detail = event
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 840.dp) {
            CalendarDesktop(
                month = month,
                today = today,
                day = day,
                onDay = { day = it },
                allEvents = state.events,
                summary = summary,
                isRefreshing = state.isRefreshing,
                hasSchedule = state.hasSchedule,
                hasTasks = state.hasTasks,
                filter = filter,
                onFilter = { filter = it },
                moodle = sourceMoodle,
                intranet = sourceIntranet,
                personal = sourcePersonal,
                onMoodle = { sourceMoodle = it },
                onIntranet = { sourceIntranet = it },
                onPersonal = { sourcePersonal = it },
                onPrevious = { model.moveMonth(-1) },
                onNext = { model.moveMonth(1) },
                onFilters = { filtersOpen = true },
                onAdd = { edit = PersonalItem("", "", kind = PersonalKind.EVENT, date = day) },
                onOpenEvent = openEvent,
            )
        } else {
            FeatureScreen("Calendario", onBack, scrolled = scrolled) {
                Column(
                    Modifier.fillMaxSize()
                        .background(
                            if (LocalDarkAppearance.current) MaterialTheme.colorScheme.background
                            else Color(0xFFF3F3F5)
                        )
                ) {
                    LazyColumn(
                        Modifier.weight(1f),
                        state = scroll,
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item(key = "month") {
                            Box(Modifier.fillMaxWidth()) {
                                FeatureBackdrop(Modifier.matchParentSize())
                                Column(
                                    Modifier.padding(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = 76.dp,
                                        bottom = 12.dp,
                                    )
                                ) {
                                    Text(
                                        summary,
                                        fontSize = 12.sp,
                                        color =
                                            if (LocalDarkAppearance.current) Color.White
                                            else BasadritoColors.ink,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                    ) {
                                        Column(Modifier.padding(10.dp)) {
                                            MonthHeader(
                                                month,
                                                { model.moveMonth(-1) },
                                                { model.moveMonth(1) },
                                            )
                                            WeekdayRow()
                                            MonthCells(month, byDate, day, { day = it })
                                        }
                                    }
                                }
                            }
                        }
                        item(key = "filters") {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    listOf("Todo", "Académico", "Universidad", "Mis eventos")
                                        .forEach { option ->
                                            FilterChip(
                                                selected = filter == option,
                                                enabled = option != "Universidad",
                                                onClick = { filter = option },
                                                shape = RoundedCornerShape(20.dp),
                                                border = null,
                                                colors =
                                                    FilterChipDefaults.filterChipColors(
                                                        selectedContainerColor =
                                                            MaterialTheme.colorScheme.onSurface,
                                                        selectedLabelColor =
                                                            MaterialTheme.colorScheme.surface,
                                                        containerColor =
                                                            MaterialTheme.colorScheme.surface,
                                                    ),
                                                label = { Text(option, fontSize = 11.sp) },
                                            )
                                        }
                                }
                                IconButton(
                                    { filtersOpen = true },
                                    Modifier.size(32.dp).semantics {
                                        contentDescription = "Filtros del calendario"
                                    },
                                ) {
                                    Text("☷", fontSize = 20.sp)
                                }
                            }
                        }
                        item(key = "status") {
                            Column(
                                Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (state.isRefreshing)
                                    LinearProgressIndicator(Modifier.fillMaxWidth())
                                if (!state.hasSchedule || !state.hasTasks)
                                    Text(
                                        "${if (!state.hasSchedule) "Horario no disponible. " else ""}${if (!state.hasTasks) "Entregas no disponibles." else ""}",
                                        fontSize = 11.sp,
                                    )
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        (if (day == today) "Hoy · " else "") +
                                            institutionDateLabel(day).replaceFirstChar {
                                                it.lowercase()
                                            },
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        "${events.size} ${if (events.size == 1) "actividad" else "actividades"}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (events.isEmpty())
                                    Text(
                                        "No hay actividades para este día y filtro.",
                                        fontSize = 12.sp,
                                    )
                            }
                        }
                        items(events, key = { it.id }) { event ->
                            Surface(
                                onClick = { openEvent(event) },
                                modifier = Modifier.padding(horizontal = 16.dp),
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        Modifier.size(32.dp)
                                            .background(
                                                event.origin.dotColor().copy(alpha = .12f),
                                                RoundedCornerShape(10.dp),
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            when (event.origin) {
                                                CalendarOrigin.CLASS -> "◇"
                                                CalendarOrigin.MOODLE -> "▤"
                                                else -> "✎"
                                            },
                                            color = event.origin.dotColor(),
                                            fontSize = 20.sp,
                                        )
                                    }
                                    Column(
                                        Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            event.title,
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            listOf(
                                                    event.detail,
                                                    event.time.orEmpty(),
                                                    if (event.completed == true) "Completada"
                                                    else "",
                                                )
                                                .filter { it.isNotBlank() }
                                                .joinToString(" · "),
                                            fontSize = 11.sp,
                                            lineHeight = 14.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = event.origin.dotColor().copy(alpha = .12f),
                                    ) {
                                        Text(
                                            if (event.origin == CalendarOrigin.CLASS) "Clase"
                                            else if (event.origin == CalendarOrigin.MOODLE) "Moodle"
                                            else "Agregado por ti",
                                            Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            fontSize = 9.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Button(
                        { edit = PersonalItem("", "", kind = PersonalKind.EVENT, date = day) },
                        Modifier.fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .height(48.dp),
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.onSurface,
                                contentColor = MaterialTheme.colorScheme.surface,
                            ),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("+  Agregar evento", fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

/* ---------------------------- Escritorio ---------------------------- */

@Composable
private fun CalendarDesktop(
    month: CalendarMonth,
    today: String,
    day: String,
    onDay: (String) -> Unit,
    allEvents: List<CalendarEvent>,
    summary: String,
    isRefreshing: Boolean,
    hasSchedule: Boolean,
    hasTasks: Boolean,
    filter: String,
    onFilter: (String) -> Unit,
    moodle: Boolean,
    intranet: Boolean,
    personal: Boolean,
    onMoodle: (Boolean) -> Unit,
    onIntranet: (Boolean) -> Unit,
    onPersonal: (Boolean) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onFilters: () -> Unit,
    onAdd: () -> Unit,
    onOpenEvent: (CalendarEvent) -> Unit,
) {
    val palette = LocalGlassPalette.current
    val nowTime = remember { institutionTime(Clock.System.now().epochSeconds) }
    val visible =
        remember(allEvents, filter, moodle, intranet, personal) {
            allEvents.filter { it.matchesDesktopFilter(filter, moodle, intranet, personal) }
        }
    val byDate =
        remember(visible) {
            visible
                .groupBy { it.date }
                .mapValues { (_, values) ->
                    values.sortedWith(compareBy({ it.time ?: "99:99" }, { it.title }))
                }
        }
    val dayEvents = byDate[day].orEmpty()
    val activeSources = listOf(moodle, intranet, personal).count { it }
    val activeFilters =
        (if (filter != "Todo") 1 else 0) + listOf(moodle, intranet, personal).count { !it }
    Column(Modifier.fillMaxSize()) {
        DesktopPageHeader("Calendario", summary)
        Spacer(Modifier.height(14.dp))
        DesktopCalendarFilters(filter, onFilter, activeFilters, onFilters)
        if (isRefreshing) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                Modifier.fillMaxWidth(),
                color = palette.accent,
                trackColor = palette.track,
            )
        }
        if (!hasSchedule || !hasTasks) {
            Spacer(Modifier.height(6.dp))
            Text(
                "${if (!hasSchedule) "Horario no disponible. " else ""}${if (!hasTasks) "Entregas no disponibles." else ""}",
                color = palette.warning,
                fontSize = 11.sp,
            )
        }
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            DesktopPanel(Modifier.weight(1.3f).fillMaxHeight(), padding = 20.dp) {
                DesktopMonthPanel(
                    month,
                    byDate,
                    day,
                    today,
                    onDay,
                    onPrevious,
                    onNext,
                    Modifier.fillMaxSize(),
                )
            }
            Column(
                Modifier.weight(0.85f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                DesktopDayCard(dayEvents, day, today, nowTime, onOpenEvent, Modifier.weight(1f))
                DesktopSourcesCard(
                    activeSources,
                    moodle,
                    intranet,
                    personal,
                    onMoodle,
                    onIntranet,
                    onPersonal,
                )
                DesktopAddEventButton(onAdd)
            }
        }
    }
}

@Composable
private fun DesktopCalendarFilters(
    filter: String,
    onFilter: (String) -> Unit,
    activeCount: Int,
    onFilters: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DesktopPill("Todo", selected = filter == "Todo", onClick = { onFilter("Todo") })
        DesktopPill(
            "Académico",
            selected = filter == "Académico",
            onClick = { onFilter("Académico") },
            leading = { SourceDot(desktopMoodleColor) },
        )
        DesktopPill(
            "Universidad",
            selected = false,
            enabled = false,
            onClick = {},
            leading = { SourceDot(desktopUniversityColor.copy(alpha = .45f)) },
        )
        DesktopPill(
            "Mis eventos",
            selected = filter == "Mis eventos",
            onClick = { onFilter("Mis eventos") },
            leading = { SourceDot(desktopPersonalColor) },
        )
        val shape = RoundedCornerShape(50)
        Row(
            Modifier.height(36.dp)
                .clip(shape)
                .background(palette.card)
                .border(BorderStroke(1.dp, palette.cardBorder), shape)
                .clickable(
                    onClickLabel = "Abrir filtros del calendario",
                    role = Role.Button,
                    onClick = onFilters,
                )
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DeskIcon(DeskIconKind.LAYERS, Modifier.size(15.dp), palette.muted)
            Text(
                "Filtros",
                color = palette.strong,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            if (activeCount > 0)
                DesktopBadge("$activeCount", color = Color.White, background = palette.accent)
        }
    }
}

@Composable
private fun SourceDot(color: Color) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(color))
}

@Composable
private fun DesktopMonthPanel(
    month: CalendarMonth,
    byDate: Map<String, List<CalendarEvent>>,
    day: String,
    today: String,
    onDay: (String) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DesktopIconCircle("Mes anterior", onPrevious, size = 32.dp, background = palette.card) {
                DeskIcon(
                    DeskIconKind.CHEVRON_RIGHT,
                    Modifier.size(15.dp).rotate(180f),
                    palette.muted,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                "${monthNames[month.month - 1]} ${month.year}",
                color = palette.strong,
                fontSize = 20.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Spacer(Modifier.width(8.dp))
            DesktopIconCircle("Mes siguiente", onNext, size = 32.dp, background = palette.card) {
                DeskIcon(DeskIconKind.CHEVRON_RIGHT, Modifier.size(15.dp), palette.muted)
            }
            Spacer(Modifier.weight(1f))
            DesktopViewSwitch()
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("LUN", "MAR", "MIÉ", "JUE", "VIE", "SÁB", "DOM").forEach { label ->
                Text(
                    label,
                    Modifier.weight(1f).padding(start = 8.dp),
                    color = palette.faint,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        DesktopMonthGrid(month, byDate, day, today, onDay, Modifier.weight(1f).fillMaxWidth())
    }
}

/** Mes está implementado; Semana y Agenda se muestran deshabilitadas para no simular datos. */
@Composable
private fun DesktopViewSwitch() {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.clip(shape).background(palette.card).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        listOf("Mes" to true, "Semana" to false, "Agenda" to false).forEach { (label, enabled) ->
            val isCurrent = label == "Mes"
            Box(
                Modifier.height(28.dp)
                    .clip(shape)
                    .background(if (isCurrent) palette.strong else Color.Transparent)
                    .then(
                        if (enabled)
                            Modifier.clickable(
                                enabled = !isCurrent,
                                role = Role.Button,
                                onClick = {},
                            )
                        else Modifier
                    )
                    .semantics {
                        contentDescription =
                            if (enabled) "Vista $label"
                            else "Vista $label no disponible en esta versión"
                        selected = isCurrent
                    }
                    .padding(horizontal = 11.dp)
                    .alpha(if (enabled) 1f else .5f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (isCurrent) palette.base else palette.muted,
                    fontSize = 11.sp,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun DesktopMonthGrid(
    month: CalendarMonth,
    byDate: Map<String, List<CalendarEvent>>,
    day: String,
    today: String,
    onDay: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = (month.mondayOffset + month.days + 6) / 7
    val spacing = 4.dp
    BoxWithConstraints(modifier) {
        val cellHeight =
            maxOf(
                88.dp,
                (maxHeight - spacing * (rows.coerceAtLeast(1) - 1)) / rows.coerceAtLeast(1),
            )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(spacing),
        ) {
            repeat(rows) { row ->
                Row(
                    Modifier.fillMaxWidth().height(cellHeight),
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                ) {
                    repeat(7) { column ->
                        val value = row * 7 + column - month.mondayOffset + 1
                        val inMonth = value in 1..month.days
                        val date = if (inMonth) month.date(value) else null
                        val label =
                            when {
                                value < 1 -> (month.shift(-1).days + value).toString()
                                value > month.days -> (value - month.days).toString()
                                else -> value.toString()
                            }
                        DesktopDayCell(
                            label = label,
                            date = date,
                            events = date?.let { byDate[it].orEmpty() }.orEmpty(),
                            isSelected = date != null && date == day,
                            isToday = date != null && date == today,
                            onDay = onDay,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopDayCell(
    label: String,
    date: String?,
    events: List<CalendarEvent>,
    isSelected: Boolean,
    isToday: Boolean,
    onDay: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(9.dp)
    val background =
        when {
            isSelected -> palette.accentSoft
            date != null -> palette.card
            else -> Color.Transparent
        }
    val border =
        when {
            isSelected -> BorderStroke(1.5.dp, palette.accent)
            date != null -> BorderStroke(1.dp, palette.cardBorder.copy(alpha = .45f))
            else -> null
        }
    Column(
        modifier
            .clip(shape)
            .background(background)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .then(
                if (date != null) Modifier.clickable(role = Role.Button) { onDay(date) }
                else Modifier
            )
            .semantics {
                selected = isSelected
                contentDescription =
                    if (date == null) "Día fuera del mes"
                    else
                        "${institutionDateLabel(date)}" +
                            if (events.isEmpty()) ""
                            else
                                ", ${events.size} ${if (events.size == 1) "actividad" else "actividades"}"
            }
            .padding(5.dp)
    ) {
        Box(
            Modifier.size(22.dp)
                .clip(CircleShape)
                .background(
                    if (isSelected) palette.accent
                    else if (isToday) palette.accentSoft else Color.Transparent
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                color =
                    when {
                        isSelected -> palette.onAccent
                        date == null -> palette.faint.copy(alpha = .45f)
                        isToday -> palette.accent
                        else -> palette.strong
                    },
                fontSize = 11.sp,
                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
            )
        }
        if (events.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                events.take(2).forEach { event -> DesktopEventChip(event) }
                if (events.size > 2)
                    Text(
                        "+${events.size - 2}",
                        color = palette.faint,
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(start = 3.dp),
                    )
            }
        }
    }
}

@Composable
private fun DesktopEventChip(event: CalendarEvent) {
    val color = event.origin.desktopColor()
    Box(
        Modifier.fillMaxWidth()
            .height(17.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(color.copy(alpha = .14f))
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            event.title,
            color = color,
            fontSize = 9.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DesktopDayCard(
    events: List<CalendarEvent>,
    day: String,
    today: String,
    nowTime: String,
    onOpenEvent: (CalendarEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    DesktopCard(modifier.fillMaxWidth(), padding = 20.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (day == today) "Hoy" else "Día seleccionado",
                    color = palette.strong,
                    fontSize = 17.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    institutionDateLabel(day).replaceFirstChar { it.uppercase() },
                    color = palette.faint,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            DesktopBadge(
                "${events.size} ${if (events.size == 1) "actividad" else "actividades"}",
                color = palette.muted,
                background = palette.card,
            )
        }
        Spacer(Modifier.height(12.dp))
        if (events.isEmpty()) {
            DesktopEmpty("No hay actividades para este día con las fuentes y el filtro activos.")
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(events, key = { it.id }) { event ->
                    DesktopAgendaRow(event, today, nowTime) { onOpenEvent(event) }
                }
            }
        }
    }
}

@Composable
private fun DesktopAgendaRow(
    event: CalendarEvent,
    today: String,
    nowTime: String,
    onClick: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val color = event.origin.desktopColor()
    val (status, statusColor) = event.desktopStatus(today, nowTime)
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(palette.card)
            .border(BorderStroke(1.dp, palette.cardBorder), shape)
            .clickable(onClickLabel = "Abrir actividad", role = Role.Button, onClick = onClick)
            .padding(9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            Modifier.size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(color.copy(alpha = .16f)),
            contentAlignment = Alignment.Center,
        ) {
            DeskIcon(event.origin.deskIcon(), Modifier.size(17.dp), color)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                event.title,
                color = palette.strong,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOf(event.detail, event.time.orEmpty())
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                    .ifBlank { event.origin.label() },
                color = palette.faint,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DesktopBadge(status, color = statusColor)
    }
}

@Composable
private fun DesktopSourcesCard(
    active: Int,
    moodle: Boolean,
    intranet: Boolean,
    personal: Boolean,
    onMoodle: (Boolean) -> Unit,
    onIntranet: (Boolean) -> Unit,
    onPersonal: (Boolean) -> Unit,
) {
    val palette = LocalGlassPalette.current
    DesktopCard(Modifier.fillMaxWidth(), padding = 20.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Fuentes del calendario",
                Modifier.weight(1f),
                color = palette.strong,
                fontSize = 15.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            DesktopBadge(
                "$active ${if (active == 1) "activa" else "activas"}",
                color = palette.muted,
                background = palette.card,
            )
        }
        Spacer(Modifier.height(12.dp))
        DesktopSourceRow("Moodle", "Tareas y exámenes", desktopMoodleColor, moodle, true, onMoodle)
        DesktopSourceRow(
            "Intranet UNJBG",
            "Notas y horarios",
            desktopIntranetColor,
            intranet,
            true,
            onIntranet,
        )
        DesktopSourceRow(
            "Universidad",
            "Aniversarios y eventos · aún no disponible",
            desktopUniversityColor,
            false,
            false,
        ) {}
        DesktopSourceRow(
            "Mis eventos",
            "Tus recordatorios",
            desktopPersonalColor,
            personal,
            true,
            onPersonal,
        )
    }
}

@Composable
private fun DesktopSourceRow(
    name: String,
    detail: String,
    color: Color,
    checked: Boolean,
    enabled: Boolean,
    onChecked: (Boolean) -> Unit,
) {
    val palette = LocalGlassPalette.current
    Row(Modifier.fillMaxWidth().height(38.dp), verticalAlignment = Alignment.CenterVertically) {
        SourceDot(if (enabled) color else color.copy(alpha = .45f))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                name,
                color = if (enabled) palette.strong else palette.muted,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                detail,
                color = palette.faint,
                fontSize = 9.5.sp,
                lineHeight = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        GlassSwitch(
            checked,
            enabled,
            color,
            onChecked,
            "$name: ${if (checked) "activado" else "desactivado"}",
        )
    }
}

@Composable
private fun DesktopAddEventButton(onAdd: () -> Unit) {
    val palette = LocalGlassPalette.current
    Row(
        Modifier.fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(50))
            .background(palette.strong)
            .clickable(onClickLabel = "Agregar evento", role = Role.Button, onClick = onAdd)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DeskIcon(DeskIconKind.PLUS, Modifier.size(17.dp), palette.base)
        Spacer(Modifier.width(8.dp))
        Text(
            "Agregar evento",
            color = palette.base,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

private fun CalendarEvent.matchesDesktopFilter(
    filter: String,
    moodle: Boolean,
    intranet: Boolean,
    personal: Boolean,
): Boolean {
    val sourceVisible =
        when (origin) {
            CalendarOrigin.MOODLE -> moodle
            CalendarOrigin.CLASS -> intranet
            else -> personal
        }
    if (!sourceVisible) return false
    return when (filter) {
        "Académico" -> origin == CalendarOrigin.CLASS || origin == CalendarOrigin.MOODLE
        "Universidad" -> false
        "Mis eventos" ->
            origin == CalendarOrigin.PERSONAL_TASK ||
                origin == CalendarOrigin.PERSONAL_EVENT ||
                origin == CalendarOrigin.PERSONAL_EXAM
        else -> true
    }
}

private fun CalendarEvent.desktopStatus(today: String, nowTime: String): Pair<String, Color> {
    if (completed == true) return "Finalizada" to desktopDoneColor
    if (origin == CalendarOrigin.CLASS) return "Clase" to desktopIntranetColor
    val dueTime = time
    val upcoming =
        when {
            date > today -> true
            date < today -> false
            dueTime == null -> true
            else -> dueTime >= nowTime
        }
    return if (upcoming) "Próxima" to desktopSoonColor else "Finalizada" to desktopDoneColor
}

private fun CalendarOrigin.desktopColor(): Color =
    when (this) {
        CalendarOrigin.MOODLE -> desktopMoodleColor
        CalendarOrigin.CLASS -> desktopIntranetColor
        CalendarOrigin.PERSONAL_TASK -> desktopTaskColor
        CalendarOrigin.PERSONAL_EXAM -> desktopUniversityColor
        CalendarOrigin.PERSONAL_EVENT -> desktopPersonalColor
    }

private fun CalendarOrigin.deskIcon(): DeskIconKind =
    when (this) {
        CalendarOrigin.CLASS -> DeskIconKind.BOOK
        CalendarOrigin.MOODLE -> DeskIconKind.FILE_TEXT
        CalendarOrigin.PERSONAL_TASK -> DeskIconKind.LAYERS
        CalendarOrigin.PERSONAL_EXAM -> DeskIconKind.TARGET
        CalendarOrigin.PERSONAL_EVENT -> DeskIconKind.CALENDAR
    }

private val desktopMoodleColor = Color(0xFF3E72C9)
private val desktopIntranetColor = Color(0xFF177A58)
private val desktopUniversityColor = Color(0xFF9C5A0E)
private val desktopPersonalColor = Color(0xFF6656D9)
private val desktopTaskColor = Color(0xFFC63F5C)
private val desktopDoneColor = Color(0xFF177A58)
private val desktopSoonColor = Color(0xFFC63F5C)

/* ---------------------------- Móvil ---------------------------- */

@Composable
private fun MonthHeader(
    month: CalendarMonth,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    ink: Color = MaterialTheme.colorScheme.onSurface,
    muted: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(
            onPrevious,
            Modifier.size(32.dp).semantics { contentDescription = "Mes anterior" },
        ) {
            Text("‹", fontSize = 24.sp, color = muted)
        }
        Text(
            "${monthNames[month.month - 1]} ${month.year}",
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = ink,
        )
        IconButton(
            onNext,
            Modifier.size(32.dp).semantics { contentDescription = "Mes siguiente" },
        ) {
            Text("›", fontSize = 24.sp, color = muted)
        }
    }
}

@Composable
private fun WeekdayRow(color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Row(Modifier.padding(vertical = 6.dp)) {
        listOf("L", "M", "X", "J", "V", "S", "D").forEach {
            Text(it, Modifier.weight(1f).wrapContentWidth(), fontSize = 10.sp, color = color)
        }
    }
}

@Composable
private fun MonthCells(
    month: CalendarMonth,
    byDate: Map<String, List<CalendarEvent>>,
    day: String,
    onDay: (String) -> Unit,
    accent: Color = MaterialTheme.colorScheme.onSurface,
    base: Color = MaterialTheme.colorScheme.surface,
    muted: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    card: Color = Color.Transparent,
) {
    repeat((month.mondayOffset + month.days + 6) / 7) { row ->
        Row {
            repeat(7) { column ->
                val value = row * 7 + column - month.mondayOffset + 1
                Box(Modifier.weight(1f).height(42.dp), contentAlignment = Alignment.TopCenter) {
                    if (value in 1..month.days) {
                        val date = month.date(value)
                        val selected = day == date
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier.size(32.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) accent else card)
                                    .clickable { onDay(date) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    value.toString(),
                                    fontSize = 12.sp,
                                    color = if (selected) base else muted,
                                    fontWeight =
                                        if (selected) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                byDate[date]
                                    .orEmpty()
                                    .map { it.origin.dotColor() }
                                    .distinct()
                                    .take(3)
                                    .forEach { color ->
                                        Box(Modifier.size(4.dp).background(color, CircleShape))
                                    }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val monthNames =
    listOf(
        "Enero",
        "Febrero",
        "Marzo",
        "Abril",
        "Mayo",
        "Junio",
        "Julio",
        "Agosto",
        "Septiembre",
        "Octubre",
        "Noviembre",
        "Diciembre",
    )

private fun CalendarOrigin.dotColor(): Color =
    when (this) {
        CalendarOrigin.CLASS -> Color(0xFF4C86E9)
        CalendarOrigin.MOODLE,
        CalendarOrigin.PERSONAL_TASK -> Color(0xFFF25D7D)
        CalendarOrigin.PERSONAL_EVENT -> Color(0xFF29AD80)
        CalendarOrigin.PERSONAL_EXAM -> Color(0xFFF29B45)
    }

private fun CalendarOrigin.label(): String =
    when (this) {
        CalendarOrigin.CLASS -> "Clase · Intranet"
        CalendarOrigin.MOODLE -> "Moodle"
        CalendarOrigin.PERSONAL_TASK -> "Mi tarea"
        CalendarOrigin.PERSONAL_EVENT -> "Mi evento"
        CalendarOrigin.PERSONAL_EXAM -> "Mi examen"
    }
