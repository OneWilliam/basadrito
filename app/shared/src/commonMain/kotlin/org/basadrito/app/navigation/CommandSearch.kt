package org.basadrito.app.navigation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import org.basadrito.app.designsystem.*
import org.basadrito.app.domain.academic.*
import org.basadrito.app.domain.calendar.institutionDate
import org.basadrito.app.domain.calendar.institutionTime
import org.basadrito.app.domain.courses.CourseSummary
import org.basadrito.app.feature.dashboard.DashboardViewModel
import org.basadrito.app.feature.dashboard.LocalMessages
import org.basadrito.app.feature.dashboard.PeopleDialog
import org.basadrito.app.feature.dashboard.PersonPhoto

val LocalSearchShortcut = staticCompositionLocalOf<MutableSharedFlow<Unit>?> { null }
internal val LocalSearchSection = compositionLocalOf { 0 }

internal data class SearchHit(
    val title: String,
    val kind: String,
    val detail: String,
    val target: AppDestination,
    val keywords: String = "",
    val person: CampusPerson? = null,
)

private fun String.normalizedSearch() =
    lowercase()
        .map {
            when (it) {
                'á' -> 'a'
                'é' -> 'e'
                'í' -> 'i'
                'ó' -> 'o'
                'ú',
                'ü' -> 'u'
                else -> it
            }
        }
        .joinToString("")

internal fun searchHits(
    query: String,
    courses: List<CourseSummary>,
    snapshot: AcademicSnapshot,
    sections: Map<Int, List<CourseContentSection>>,
    downloads: Map<Int, List<DownloadedCourseFile>> = emptyMap(),
): List<SearchHit> {
    val words = query.normalizedSearch().split(" ").filter { it.isNotBlank() }
    val hits = mutableListOf<SearchHit>()
    fun add(hit: SearchHit) {
        val text = "${hit.title} ${hit.kind} ${hit.detail} ${hit.keywords}".normalizedSearch()
        if (words.all { it in text }) hits += hit
    }
    listOf(
            "Cursos" to AppDestination.Courses,
            "Calendario" to AppDestination.Calendar,
            "Promedios" to AppDestination.Averages,
            "Consultor" to AppDestination.Consultant,
            "Mapa" to AppDestination.CampusMap,
            "Ajustes" to AppDestination.Settings,
            "Inicio" to AppDestination.Home,
        )
        .forEach { (label, destination) ->
            add(
                SearchHit(
                    label,
                    "Ir a",
                    "",
                    destination,
                    if (destination == AppDestination.Settings)
                        "configuración ajustes novedades actualizaciones apariencia integraciones MCP"
                    else "",
                )
            )
        }
    if (words.isEmpty()) return hits
    val byId = courses.associateBy { it.id }
    for (course in courses) {
        val teacher = snapshot.teachers?.get(course.id)
        add(
            SearchHit(
                course.name,
                "Curso",
                listOfNotNull(course.shortName, teacher).joinToString(" · "),
                AppDestination.CourseDetail(course.id),
            )
        )
    }
    snapshot.tasks
        .orEmpty()
        .sortedBy { it.dueAtEpochSeconds ?: Long.MAX_VALUE }
        .forEach { task ->
            val course = byId[task.courseId] ?: return@forEach
            val due =
                task.dueAtEpochSeconds?.let { institutionDate(it) + " " + institutionTime(it) }
                    ?: "Sin fecha"
            val status =
                when (task.pending) {
                    true -> "Pendiente"
                    false -> "Entregada"
                    null -> "Sin confirmar"
                }
            add(
                SearchHit(
                    task.name,
                    "Tarea",
                    "${course.name} · $due · $status",
                    AppDestination.CourseDetail(course.id, task.id),
                    course.shortName +
                        " " +
                        task.description +
                        " " +
                        task.attachments.joinToString(" ") { it.name },
                )
            )
        }
    for (course in courses) {
        downloads[course.id].orEmpty().forEach { file ->
            add(
                SearchHit(
                    file.name,
                    "Guardado",
                    course.name,
                    AppDestination.CourseDetail(course.id),
                    course.shortName,
                )
            )
        }
    }
    snapshot.classes.orEmpty().forEach { row ->
        add(
            SearchHit(
                row.course,
                "Clase",
                "${row.day} · ${row.startTime}–${row.endTime} · ${row.detail}",
                AppDestination.Calendar,
            )
        )
    }
    for (course in courses) sections[course.id].orEmpty().forEachIndexed { index, section ->
        for (module in section.modules) {
            val taskId =
                module.instanceId.takeIf { id ->
                    module.modName == "assign" &&
                        snapshot.tasks.orEmpty().any { it.id == id && it.courseId == course.id }
                }
            if (taskId != null) continue
            val dest = AppDestination.CourseDetail(course.id, sectionIndex = index)
            val detail = "${course.name} · ${section.name}"
            add(
                SearchHit(
                    module.name,
                    module.type.ifBlank { "Recurso" },
                    detail,
                    dest,
                    course.shortName,
                )
            )
            module.files
                .filter { it.name != module.name }
                .forEach { file ->
                    add(
                        SearchHit(
                            file.name,
                            "Archivo",
                            detail,
                            dest,
                            course.shortName + " " + module.name,
                        )
                    )
                }
        }
    }
    return hits.distinct().sortedByDescending {
        it.title.normalizedSearch().startsWith(words.first())
    }
}

@Composable
internal fun CommandSearch(
    model: DashboardViewModel,
    courses: List<CourseSummary>,
    feed: AcademicFeed,
    online: Boolean,
    cache: MutableMap<Int, List<CourseContentSection>>,
    close: () -> Unit,
    open: (AppDestination) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var failed by remember { mutableIntStateOf(0) }
    var searching by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var downloads by remember { mutableStateOf<Map<Int, List<DownloadedCourseFile>>>(emptyMap()) }
    val localQuery = query.isNotBlank() && !query.trim().startsWith("@")
    LaunchedEffect(courses, localQuery) {
        if (!localQuery || downloads.keys == courses.map { it.id }.toSet()) return@LaunchedEffect
        downloads = courses.associate {
            it.id to model.downloadedFiles(it.id).getOrNull().orEmpty()
        }
    }
    val repo = LocalMessages.current
    var peer by remember(repo) { mutableStateOf<CampusPerson?>(null) }
    val term = query.trim().removePrefix("@").trim()
    var people by remember(repo, term, online) { mutableStateOf(emptyList<CampusPerson>()) }
    var finding by remember { mutableStateOf(false) }
    var directoryFailed by remember { mutableStateOf(false) }
    LaunchedEffect(repo, term, online, retry) {
        directoryFailed = false
        finding = false
        if (!online || repo == null || term.length !in 3..80 ||
            !term.all { it.isLetter() || it in " '-" }) return@LaunchedEffect
        finding = true
        delay(400)
        people = repo.search(term).getOrElse {
            directoryFailed = true
            emptyList()
        }
        finding = false
    }
    val index = if (localQuery) cache.toMap() else emptyMap()
    val local = if (query.trim().startsWith("@")) emptyList() else
        remember(query, courses, feed.snapshot, index, downloads) {
            searchHits(query.trim(), courses, feed.snapshot, index, downloads)
        }
    val hits = remember(local, people) {
        local + people.map { SearchHit(it.name, "Persona", "Moodle", AppDestination.Home, person = it) }
    }
    val remote = online && query.trim().length >= 3 && !query.trim().startsWith("@")
    LaunchedEffect(remote, courses, retry) {
        failed = 0
        searching = remote
        if (remote) {
            delay(450)
            for (course in courses) {
                if (course.id in cache) continue
                model
                    .courseContents(course.id)
                    .onSuccess { cache[course.id] = it }
                    .onFailure { failed++ }
            }
            searching = false
        }
    }
    if (peer != null && repo != null) {
        PeopleDialog(repo, null, peer) { peer = null }
        return
    }
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CommandPanel(
            query,
            { query = it },
            hits,
            online,
            remote,
            searching || finding,
            failed + if (directoryFailed) 1 else 0,
            { retry++ },
            close,
            open,
            { peer = it },
        )
    }
}

@Composable
internal fun CommandPanel(
    query: String,
    change: (String) -> Unit,
    hits: List<SearchHit>,
    online: Boolean,
    remote: Boolean,
    searching: Boolean,
    failed: Int,
    retrySearch: () -> Unit,
    close: () -> Unit,
    open: (AppDestination) -> Unit,
    openPerson: (CampusPerson) -> Unit = {},
) {
    fun activate(hit: SearchHit) = hit.person?.let(openPerson) ?: open(hit.target)
    val focus = remember { FocusRequester() }
    val list = remember(query) { LazyListState() }
    val scope = rememberCoroutineScope()
    var columns by remember { mutableIntStateOf(2) }
    var active by remember(query) { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Surface(
        Modifier.safeDrawingPadding()
            .imePadding()
            .padding(12.dp)
            .widthIn(max = 760.dp)
            .fillMaxWidth()
            .heightIn(max = 620.dp)
            .fillMaxHeight()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) false
                else
                    when (event.key) {
                        Key.Escape -> {
                            close()
                            true
                        }
                        Key.DirectionLeft, Key.DirectionRight -> {
                            if (query.isNotBlank() || hits.isEmpty()) false else {
                                active = (active + if (event.key == Key.DirectionRight) 1 else -1)
                                    .coerceIn(0, hits.lastIndex)
                                true
                            }
                        }
                        Key.DirectionDown,
                        Key.DirectionUp -> {
                            if (hits.isNotEmpty()) {
                                active =
                                    (active + (if (event.key == Key.DirectionDown) 1 else -1) * (if (query.isBlank()) columns else 1))
                                        .coerceIn(0, hits.lastIndex)
                                scope.launch { list.animateScrollToItem(if (query.isBlank()) 0 else active) }
                            }
                            true
                        }
                        Key.Enter,
                        Key.NumPadEnter -> {
                            hits.getOrNull(active)?.let(::activate)
                            true
                        }
                        else -> false
                    }
            },
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 12.dp,
    ) {
        Column(Modifier.padding(12.dp)) {
            OutlinedTextField(
                query,
                change,
                Modifier.fillMaxWidth().focusRequester(focus),
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                leadingIcon = { DeskIcon(DeskIconKind.SEARCH, Modifier.size(20.dp)) },
                placeholder = { Text("Buscar o escribir @nombre", maxLines = 1) },
                trailingIcon = {
                    IconButton(close) {
                        DeskIcon(
                            DeskIconKind.CLOSE,
                            Modifier.size(18.dp),
                            description = "Cerrar búsqueda",
                        )
                    }
                },
            )
            if (searching) LinearProgressIndicator(Modifier.fillMaxWidth())
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f),
                state = list,
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                if (query.isBlank()) item {
                    BoxWithConstraints {
                        val count = if (maxWidth >= 520.dp) 3 else 2
                        SideEffect { columns = count }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            hits.chunked(count).forEachIndexed { row, group ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    group.forEachIndexed { column, hit ->
                                        val selected = active == row * count + column
                                        Surface(
                                            onClick = { activate(hit) },
                                            modifier = Modifier.weight(1f),
                                            shape = MaterialTheme.shapes.large,
                                            border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.outlineVariant),
                                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                                else MaterialTheme.colorScheme.onSurface.copy(alpha = .05f),
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                        ) {
                                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                DeskIcon(when (hit.target) {
                                                    AppDestination.Courses -> DeskIconKind.BOOK
                                                    AppDestination.Calendar -> DeskIconKind.CALENDAR
                                                    AppDestination.Averages -> DeskIconKind.CALCULATOR
                                                    AppDestination.CampusMap -> DeskIconKind.MAP_PIN
                                                    AppDestination.Consultant -> DeskIconKind.SPARKLES
                                                    AppDestination.Settings -> DeskIconKind.SETTINGS
                                                    else -> DeskIconKind.HOME
                                                }, Modifier.size(22.dp), MaterialTheme.colorScheme.primary)
                                                Text(hit.title, style = MaterialTheme.typography.titleSmall)
                                            }
                                        }
                                    }
                                    repeat(count - group.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                } else itemsIndexed(hits) { i, hit ->
                    Surface(
                        onClick = { activate(hit) },
                        shape = MaterialTheme.shapes.medium,
                        color =
                            if (i == active) MaterialTheme.colorScheme.primary.copy(alpha = .14f)
                            else androidx.compose.ui.graphics.Color.Transparent,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (hit.person != null) PersonPhoto(hit.person, 34.dp) else DeskIcon(
                                when (hit.kind) {
                                    "Curso" -> DeskIconKind.BOOK
                                    "Tarea" -> DeskIconKind.ASSIGNMENT
                                    "Clase" -> DeskIconKind.CALENDAR
                                    "Ir a" -> DeskIconKind.ARROW_RIGHT
                                    "Guardado" -> DeskIconKind.DOWNLOAD
                                    else -> DeskIconKind.FILE_TEXT
                                },
                                Modifier.size(18.dp),
                                if (i == active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    hit.title,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (hit.detail.isNotBlank())
                                    Text(
                                        hit.detail,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                            }
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    hit.kind,
                                    Modifier.widthIn(max = 100.dp)
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                if (hits.isEmpty())
                    item {
                        Text(
                            if (searching) "Buscando en Moodle…" else "Sin coincidencias",
                            Modifier.padding(16.dp),
                        )
                    }
                if (failed > 0)
                    item {
                        TextButton(retrySearch) {
                            Text("Búsqueda incompleta · Reintentar")
                        }
                    }
            }
            HorizontalDivider()
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth >= 640.dp)
                    Text(
                        "↑ ↓  Navegar    Enter  Abrir    Esc  Cerrar",
                        Modifier.align(Alignment.CenterEnd).padding(end = 6.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                Text(
                    when {
                        !online -> "Sin conexión · Datos guardados"
                        query.isBlank() -> "Accesos rápidos"
                        searching -> "Buscando en Moodle…"
                        !remote && query.trim().removePrefix("@").length < 3 -> "Escribe 3 letras para buscar en Moodle"
                        else -> "${hits.size} resultados"
                    },
                    Modifier.padding(8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
