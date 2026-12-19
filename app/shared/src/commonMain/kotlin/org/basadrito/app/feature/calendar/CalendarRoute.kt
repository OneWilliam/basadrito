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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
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
import org.basadrito.app.feature.dashboard.courseDisplayName
import org.basadrito.app.feature.dashboard.courseSymbol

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
        rememberSaveable {
            mutableStateOf(today.takeIf { it.startsWith(month.key) } ?: month.firstDate)
        }
    var selectedMode by rememberSaveable { mutableStateOf<String?>(null) }
    fun selectDay(value: String) {
        val target = CalendarMonth.containing(value)
        val delta = (target.year - month.year) * 12 + target.month - month.month
        day = value
        if (delta != 0) model.moveMonth(delta)
    }
    fun move(step: Int, mode: String) {
        val target = CalendarMonth.containing(day)
        selectDay(when (mode) {
            "Día" -> shiftDay(day, step)
            "Semana" -> shiftDay(day, step * 7)
            else -> target.shift(if (mode == "Año") step * 12 else step).let {
                it.date(day.takeLast(2).toInt().coerceAtMost(it.days))
            }
        })
    }
    var filter by rememberSaveable { mutableStateOf("Todo") }
    var sourceMoodle by rememberSaveable { mutableStateOf(true) }
    var sourceIntranet by rememberSaveable { mutableStateOf(true) }
    var sourcePersonal by rememberSaveable { mutableStateOf(true) }
    var edit by remember { mutableStateOf<PersonalItem?>(null) }
    var detail by remember { mutableStateOf<CalendarEvent?>(null) }
    var filtersOpen by remember { mutableStateOf(false) }
    var choosingItem by rememberSaveable { mutableStateOf(false) }
    if (choosingItem) {
        val undated = own.filter { it.date == null && it.kind == PersonalKind.TASK }
        AlertDialog(
            onDismissRequest = { choosingItem = false },
            title = { Text("Agregar a la agenda") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    listOf(PersonalKind.TASK to "Tarea", PersonalKind.EVENT to "Evento", PersonalKind.EXAM to "Examen")
                        .forEach { (kind, label) ->
                            TextButton(onClick = {
                                choosingItem = false
                                edit = PersonalItem("", "", kind = kind, date = day)
                            }, modifier = Modifier.fillMaxWidth()) {
                                Text(label)
                            }
                        }
                    if (undated.isNotEmpty()) {
                        HorizontalDivider()
                        Text("Tareas sin fecha", Modifier.padding(vertical = 10.dp))
                        undated.forEach { task ->
                            TextButton(onClick = {
                                choosingItem = false
                                edit = task.copy(date = day)
                            }) { Text(task.title) }
                        }
                    }
                }
            },
            confirmButton = { TextButton({ choosingItem = false }) { Text("Cancelar") } },
        )
    }
    edit?.let { PersonalItemEditor(it, { edit = null }, model::save, model::delete) }
    detail?.let { event ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(event.displayTitle()) },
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
    val byDate = remember(state.events, filter) {
        state.events.filter { it.matchesDesktopFilter(filter, true, true, true) }
            .groupBy { it.date }
    }
    val events = byDate[day].orEmpty()
    val openEvent = { event: CalendarEvent ->
        if (event.id.startsWith("personal:"))
            edit = own.firstOrNull { it.id == event.id.removePrefix("personal:") }
        else detail = event
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val mode = selectedMode ?: if (maxWidth >= 840.dp) "Mes" else "Semana"
        if (maxWidth >= 840.dp) {
            CalendarDesktop(
                month = month,
                today = today,
                day = day,
                onDay = ::selectDay,
                mode = mode,
                onMode = { selectedMode = it },
                allEvents = state.events,
                isRefreshing = state.isRefreshing,
                filter = filter,
                onFilter = { filter = it },
                moodle = sourceMoodle,
                intranet = sourceIntranet,
                personal = sourcePersonal,
                onMoodle = { sourceMoodle = it },
                onIntranet = { sourceIntranet = it },
                onPersonal = { sourcePersonal = it },
                onPrevious = { move(-1, mode) },
                onNext = { move(1, mode) },
                onFilters = { filtersOpen = true },
                onAdd = { choosingItem = true },
                onOpenEvent = openEvent,
            )
        } else {
            FeatureScreen("Calendario", onBack, scrolled = scrolled) {
                Column(Modifier.fillMaxSize()) {
                    LazyColumn(
                        Modifier.weight(1f),
                        state = scroll,
                        contentPadding = PaddingValues(bottom = 108.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item(key = "period") {
                            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 68.dp)) {
                                PeriodPanel(
                                    month, byDate, day, today, mode, { selectedMode = it },
                                    ::selectDay, { move(-1, mode) }, { move(1, mode) }, false,
                                )
                            }
                        }
                        item(key = "agenda") {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val weekday = institutionDateLabel(day).substringBefore(" de ")
                                Text(
                                    weekday.replaceFirstChar { it.uppercase() },
                                    Modifier.weight(1f),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                Box {
                                    var expanded by remember { mutableStateOf(false) }
                                    IconButton({ expanded = true }) {
                                        DeskIcon(DeskIconKind.LAYERS, Modifier.size(20.dp),
                                            if (filter == "Todo") MaterialTheme.colorScheme.onSurfaceVariant
                                            else MaterialTheme.colorScheme.primary,
                                            description = "Filtros del calendario · $filter")
                                    }
                                    DropdownMenu(expanded, { expanded = false }) {
                                        listOf("Todo", "Académico", "Mis eventos").forEach { option ->
                                            DropdownMenuItem(
                                                text = { Text(option) },
                                                modifier = Modifier.semantics { selected = filter == option },
                                                trailingIcon = {
                                                    if (filter == option) DeskIcon(DeskIconKind.CHECK_CIRCLE, Modifier.size(18.dp))
                                                },
                                                onClick = { filter = option; expanded = false },
                                            )
                                        }
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            text = { Text("Fuentes del calendario") },
                                            onClick = { expanded = false; filtersOpen = true },
                                        )
                                    }
                                }
                                FilledIconButton({ choosingItem = true }) {
                                    DeskIcon(DeskIconKind.PLUS, Modifier.size(20.dp), LocalContentColor.current,
                                        description = "Agregar tarea o evento")
                                }
                            }
                            if (state.isRefreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        items(events.sortedBy { it.time ?: "99:99" }, key = { it.id }) { event ->
                            val tint = event.tint()
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(Modifier.widthIn(min = 52.dp).padding(top = 12.dp)) {
                                    Text(
                                        event.time ?: "Todo el día",
                                        color = MaterialTheme.colorScheme.onSurface,
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                    event.endTime?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                }
                                Surface(onClick = { openEvent(event) }, modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
                                    Row(Modifier.background(tint.copy(alpha = .10f)).padding(14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        DeskIcon(event.symbol(), Modifier.size(20.dp), tint)
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(event.displayTitle(), style = MaterialTheme.typography.titleSmall)
                                            if (event.detail.isNotBlank()) Text(event.detail, maxLines = 2,
                                                overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                            Text(if (event.completed == true) "Completada" else event.origin.label(),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }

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
    mode: String,
    onMode: (String) -> Unit,
    onDay: (String) -> Unit,
    allEvents: List<CalendarEvent>,
    isRefreshing: Boolean,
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
        DesktopPageHeader("Calendario")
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
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            DesktopPanel(Modifier.weight(1.3f).fillMaxHeight(), padding = 20.dp) {
                Column {
                    PeriodPanel(month, byDate, day, today, mode, onMode, onDay, onPrevious, onNext, true)
                    if (mode == "Semana" || mode == "Día") {
                        val start = if (mode == "Día") day else shiftDay(day,
                            -((CalendarMonth.containing(day).mondayOffset + day.takeLast(2).toInt() - 1) % 7))
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            repeat(if (mode == "Día") 1 else 7) { index ->
                                val date = shiftDay(start, index)
                                item {
                                    TextButton({ onDay(date) }) { Text(institutionDateLabel(date)) }
                                }
                                items(byDate[date].orEmpty()) { event ->
                                    DesktopAgendaRow(event, today, nowTime) { onOpenEvent(event) }
                                }
                            }
                        }
                    }
                }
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
                events.take(2).forEach { event -> DesktopEventChip(event, background) }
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
private fun DesktopEventChip(event: CalendarEvent, dayBackground: Color) {
    val color = event.tint()
    val fill = color.copy(alpha = .14f)
    val ink = remember(color, dayBackground) {
        calendarReadableTint(color, fill.compositeOver(dayBackground))
    }
    Row(
        Modifier.fillMaxWidth()
            .height(17.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(fill)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        DeskIcon(event.symbol(), Modifier.size(11.dp), ink)
        Text(
            event.displayTitle(),
            color = ink,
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
        Text(
            institutionDateLabel(day).replaceFirstChar { it.uppercase() },
            color = palette.strong,
            style = MaterialTheme.typography.titleMedium,
        )
        if (events.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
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
    val color = event.tint()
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
            DeskIcon(event.symbol(), Modifier.size(17.dp), color)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                event.displayTitle(),
                color = palette.strong,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOf(listOfNotNull(event.time, event.endTime).joinToString(" – "), event.detail)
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
            .clickable(onClickLabel = "Agregar tarea o evento", role = Role.Button, onClick = onAdd)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DeskIcon(DeskIconKind.PLUS, Modifier.size(17.dp), palette.base)
        Spacer(Modifier.width(8.dp))
        Text(
            "Agregar tarea o evento",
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
        CalendarOrigin.PERSONAL_EXAM -> desktopExamColor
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
private val desktopExamColor = Color(0xFF9C5A0E)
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
    caption: String = monthNames[month.month - 1] + " " + month.year,
    period: String = "Mes",
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(
            onPrevious,
            Modifier.size(48.dp).semantics { contentDescription = "$period anterior" },
        ) {
            DeskIcon(DeskIconKind.CHEVRON_RIGHT, Modifier.size(20.dp).rotate(180f), muted)
        }
        Text(
            caption,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = ink,
        )
        IconButton(
            onNext,
            Modifier.size(48.dp).semantics { contentDescription = "$period siguiente" },
        ) {
            DeskIcon(DeskIconKind.CHEVRON_RIGHT, Modifier.size(20.dp), muted)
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
    ink: Color = MaterialTheme.colorScheme.onSurface,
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
                                    color = if (selected) base else ink,
                                    fontWeight =
                                        if (selected) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                byDate[date]
                                    .orEmpty()
                                    .map { it.tint() }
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

internal fun shiftDay(date: String, step: Int): String =
    Instant.fromEpochSeconds(Instant.parse(date + "T00:00:00Z").epochSeconds + step * 86400L)
        .toString().take(10)

private fun CalendarEvent.displayTitle() =
    if (origin == CalendarOrigin.CLASS) courseDisplayName(title) else title

private fun CalendarEvent.symbol() =
    if (origin == CalendarOrigin.CLASS) courseSymbol(displayTitle()) else origin.deskIcon()

private fun CalendarEvent.tint() =
    if (origin == CalendarOrigin.CLASS) {
        val name = displayTitle()
        desktopCourseAccent(when (courseSymbol(name)) {
            DeskIconKind.CALCULATOR -> 5
            DeskIconKind.GRID -> 3
            DeskIconKind.VIDEO -> 4
            DeskIconKind.IMAGE -> 1
            DeskIconKind.SEARCH -> 2
            else -> name.hashCode()
        })
    } else origin.desktopColor()

@Composable
private fun PeriodPanel(
    month: CalendarMonth,
    byDate: Map<String, List<CalendarEvent>>,
    day: String,
    today: String,
    mode: String,
    onMode: (String) -> Unit,
    onDay: (String) -> Unit,
    previous: () -> Unit,
    next: () -> Unit,
    desktop: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (desktop) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Día", "Semana", "Mes", "Año").forEach { option ->
                FilterChip(mode == option, { onMode(option) }, { Text(option) })
            }
            if (day != today) TextButton({ onDay(today) }) { Text("Hoy") }
        }
        if (!desktop) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    var menu by remember { mutableStateOf(false) }
                    val caption = if (mode == "Año") month.year.toString()
                        else monthNames[month.month - 1] + " " + month.year
                    Row(
                        Modifier.clip(MaterialTheme.shapes.medium)
                            .clickable(onClickLabel = "Cambiar vista") { menu = true }
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            caption,
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        DeskIcon(DeskIconKind.CHEVRON_RIGHT, Modifier.size(16.dp).rotate(90f),
                            description = "Vista de $mode")
                    }
                    DropdownMenu(menu, { menu = false }) {
                        listOf("Día", "Semana", "Mes", "Año").forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option) },
                                trailingIcon = {
                                    if (option == mode) DeskIcon(DeskIconKind.CHECK_CIRCLE, Modifier.size(18.dp))
                                },
                                onClick = { menu = false; onMode(option) },
                            )
                        }
                        DropdownMenuItem(text = { Text("Hoy") }, onClick = {
                            menu = false
                            onDay(today)
                            if (mode == "Año") onMode("Semana")
                        })
                    }
                }
                IconButton(previous) {
                    DeskIcon(DeskIconKind.CHEVRON_RIGHT, Modifier.size(18.dp).rotate(180f),
                        description = "$mode anterior")
                }
                IconButton(next) {
                    DeskIcon(DeskIconKind.CHEVRON_RIGHT, Modifier.size(18.dp), description = "$mode siguiente")
                }
            }
        }
        when (mode) {
            "Mes" -> if (desktop) {
                DesktopMonthPanel(month, byDate, day, today, onDay, previous, next, Modifier.fillMaxSize())
            } else {
                WeekdayRow()
                MonthCells(month, byDate, day, onDay)
            }
            "Año" -> {
                if (desktop) MonthHeader(month, previous, next, caption = month.year.toString(), period = mode)
                for (row in 0..3) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(3) { col ->
                            val index = row * 3 + col
                            val target = CalendarMonth(month.year, index + 1)
                            Surface(onClick = {
                                onDay(target.date(day.takeLast(2).toInt().coerceAtMost(target.days)))
                                onMode("Mes")
                            }, modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.medium,
                                color = if (month == target) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerHigh) {
                                Text(monthNames[index], Modifier.padding(10.dp), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
            "Día" -> if (desktop) MonthHeader(month, previous, next, caption = day.takeLast(2) + " de " +
                monthNames[month.month - 1] + " " + month.year, period = mode)
            else -> {
                if (desktop) MonthHeader(month, previous, next, period = mode)
                val offset = (CalendarMonth.containing(day).mondayOffset + day.takeLast(2).toInt() - 1) % 7
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    listOf("L", "M", "X", "J", "V", "S", "D").forEachIndexed { i, label ->
                        val date = shiftDay(day, i - offset)
                        val active = date == day
                        Surface(onClick = { onDay(date) }, modifier = Modifier.weight(1f).semantics {
                            selected = active
                            contentDescription = date
                        }, shape = MaterialTheme.shapes.medium, color = if (active) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surface) {
                            Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(label, style = MaterialTheme.typography.labelSmall)
                                Text(date.takeLast(2), fontWeight = FontWeight.Bold)
                                Row(Modifier.height(5.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    byDate[date].orEmpty().map { it.tint() }.distinct().take(3).forEach {
                                        Box(Modifier.size(4.dp).background(if (active) LocalContentColor.current else it, CircleShape))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
