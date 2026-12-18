package org.basadrito.app.feature.dashboard

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.*
import org.basadrito.app.designsystem.*
import org.basadrito.app.domain.academic.*
import org.basadrito.app.domain.calendar.institutionDate
import org.basadrito.app.domain.calendar.institutionTime
import org.jetbrains.compose.resources.decodeToImageBitmap
import androidx.compose.ui.semantics.*

private val LocalCampusTextSize = compositionLocalOf { 16 }
internal val LocalMessages = compositionLocalOf<CampusMessages?> { null }

@Composable
internal fun PersonPhoto(person: CampusPerson, size: Dp = 40.dp) {
    val repo = LocalMessages.current
    val photo by
        produceState<ImageBitmap?>(null, person.id, person.photo, repo) {
            value = null
            val url = person.photo ?: return@produceState
            val data = repo?.avatar(url)?.getOrNull() ?: return@produceState
            value =
                withContext(Dispatchers.Default) {
                    runCatching { data.decodeToImageBitmap() }.getOrNull()
                }
        }
    Box(
        Modifier.size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = photo
        if (bitmap != null)
            Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else
            Text(
                person.name
                    .split(' ')
                    .filter { it.isNotBlank() }
                    .take(2)
                    .joinToString("") { it.take(1) }
                    .uppercase(),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = MaterialTheme.typography.titleSmall,
            )
    }
}

@Composable
internal fun CoursePeople(courseId: Int) {
    val repo = LocalMessages.current ?: return
    var open by remember(courseId, repo) { mutableStateOf(false) }
    IconButton({ open = true }) {
        DeskIcon(DeskIconKind.USERS, Modifier.size(22.dp), description = "Participantes del curso")
    }
    if (open) PeopleDialog(repo, courseId, null) { open = false }
}

@Composable
internal fun RecentContacts() {
    val repo = LocalMessages.current
    var open by remember(repo) { mutableStateOf(false) }
    var peer by remember(repo) { mutableStateOf<CampusPerson?>(null) }
    var recent by remember(repo) { mutableStateOf<Result<List<CampusThread>>?>(null) }
    LaunchedEffect(repo, open) { if (repo != null && !open) recent = repo.recent(0) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Conversaciones",
            Modifier.weight(1f),
            color = LocalGlassPalette.current.strong,
            style = MaterialTheme.typography.titleMedium,
        )
        TextButton(
            {
                peer = null
                open = true
            },
            enabled = repo != null,
        ) {
            Text("Ver todas")
        }
    }
    val contacts = recent?.getOrNull()
    when {
        repo == null -> Text("Mensajes no disponibles", style = MaterialTheme.typography.bodySmall)
        recent == null -> LoadingRows(1)
        contacts == null ->
            Text(
                "No se pudo consultar Moodle. Abre Ver todas para reintentar.",
                style = MaterialTheme.typography.bodySmall,
            )
        contacts.isEmpty() ->
            Text(
                "Inicia un chat desde Participantes en un curso.",
                style = MaterialTheme.typography.bodySmall,
            )
        else ->
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                items(contacts) { thread ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                peer = thread.person
                                open = true
                            }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PersonPhoto(thread.person)
                        Column(Modifier.weight(1f)) {
                            Text(
                                thread.person.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = LocalGlassPalette.current.strong,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                thread.preview.ifBlank { "Abrir conversación" },
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalGlassPalette.current.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (thread.unread > 0) Badge { Text(thread.unread.toString()) }
                    }
                }
            }
    }
    if (open && repo != null) PeopleDialog(repo, null, peer) { open = false }
}

@Composable
internal fun PeopleDialog(
    repo: CampusMessages,
    course: Int?,
    initial: CampusPerson?,
    close: () -> Unit,
) {
    var profile by remember { mutableStateOf<CampusPerson?>(null) }
    var chat by remember { mutableStateOf(initial) }
    var sending by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var rows by remember { mutableStateOf<List<CampusThread>?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var more by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(true) }
    val scroll = rememberLazyListState()
    fun back() {
        if (sending) return
        when {
            chat != null -> {
                chat = null
                if (course == null) {
                    rows = null
                    revision++
                }
            }
            profile != null -> profile = null
            else -> close()
        }
    }
    LaunchedEffect(repo, revision) {
        if (chat != null) return@LaunchedEffect
        busy = true
        failed = false
        val offset = rows?.size ?: 0
        val page =
            if (course == null) repo.recent(offset)
            else
                repo.people(course).map { students ->
                    students.map { CampusThread(it, it.role, 0) }
                }
        page
            .onSuccess { batch ->
                rows = (rows.orEmpty() + batch).distinctBy { it.person.id }
                more = course == null && batch.size == 30 && rows.orEmpty().size > offset
            }
            .onFailure { failed = true }
        busy = false
    }
    Dialog(
        onDismissRequest = { if (!sending) close() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            Modifier.imePadding()
                .safeDrawingPadding()
                .padding(12.dp)
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .heightIn(max = 700.dp)
                .fillMaxHeight(),
            shape = RoundedCornerShape(24.dp),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                var messageSize by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(16) }
                val current = chat
                val person = profile
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (current != null || person != null)
                        IconButton(::back, enabled = !sending) {
                            DeskIcon(
                                DeskIconKind.ARROW_LEFT,
                                Modifier.size(20.dp),
                                description = "Volver",
                            )
                        }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (current != null) PersonPhoto(current, 36.dp)
                        Text(
                            current?.name
                                ?: if (person != null) "Perfil"
                                else if (course != null) "Participantes" else "Conversaciones",
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (current != null) TextButton({ messageSize = if (messageSize >= 22) 16 else messageSize + 2 }) {
                        Text("Aa", Modifier.semantics { contentDescription = "Tamaño del mensaje, $messageSize. Cambiar" })
                    }
                    IconButton(close, enabled = !sending) {
                        DeskIcon(DeskIconKind.CLOSE, Modifier.size(20.dp), description = "Cerrar")
                    }
                }
                if (current != null) {
                    key(current.id) {
                        CompositionLocalProvider(LocalCampusTextSize provides messageSize) {
                            ChatPanel(repo, current, sending) { sending = it }
                        }
                    }
                } else if (person != null) {
                    Column(
                        Modifier.fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        PersonPhoto(person, 84.dp)
                        Text(person.name, style = MaterialTheme.typography.titleLarge)
                        Text(person.role)
                        if (person.description.isNotBlank()) Text(person.description)
                        if (person.canMessage) Button({ chat = person }) { Text("Enviar mensaje") }
                    }
                } else {
                    DesktopSearchField(
                        query,
                        { query = it },
                        "Buscar por nombre",
                        Modifier.fillMaxWidth(),
                    ) {
                        DeskIcon(DeskIconKind.SEARCH, Modifier.size(18.dp))
                    }
                    val visible =
                        rows.orEmpty().filter {
                            it.person.name.contains(query.trim(), ignoreCase = true)
                        }
                    LazyColumn(Modifier.weight(1f), state = scroll) {
                        items(visible, key = { it.person.id }) { thread ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable {
                                        if (course == null) chat = thread.person
                                        else profile = thread.person
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                PersonPhoto(thread.person)
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        thread.person.name,
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        thread.preview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (thread.unread > 0) Badge { Text(thread.unread.toString()) }
                                DeskIcon(DeskIconKind.CHEVRON_RIGHT, Modifier.size(16.dp))
                            }
                        }
                        if (busy) item { LoadingRows(3) }
                        else if (failed)
                            item {
                                Text("Moodle no respondió o restringe esta consulta.")
                                TextButton({ revision++ }) { Text("Reintentar") }
                            }
                        else {
                            if (visible.isEmpty())
                                item {
                                    Text(
                                        if (query.isNotEmpty()) "Sin coincidencias"
                                        else "Sin resultados en Moodle"
                                    )
                                }
                            if (more)
                                item {
                                    TextButton({ revision++ }) { Text("Ver más conversaciones") }
                                }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ColumnScope.ChatPanel(
    repo: CampusMessages,
    peer: CampusPerson,
    sending: Boolean,
    setSending: (Boolean) -> Unit,
) {
    var messages by remember { mutableStateOf<List<CampusMessage>?>(null) }
    var draft by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    var sendFailed by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var paging by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val scroll = rememberLazyListState()
    suspend fun load(offset: Int) {
        repo
            .history(peer.id, offset)
            .onSuccess { page ->
                val previous = messages.orEmpty()
                val combined =
                    (page + previous).distinctBy { it.id }.sortedByDescending { it.timestamp }
                if (offset > 0 || messages == null) more = page.size == 50 && combined.size > offset
                messages = combined
                error = false
            }
            .onFailure { error = true }
    }
    val visible = LocalDesktopAvatarVisible.current
    LaunchedEffect(refresh, visible) {
        if (visible)
            while (isActive) {
                load(0)
                delay(30_000)
            }
    }
    if (messages == null && !error) {
        Column(
            Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
        ) {
            repeat(4) { i ->
                Spacer(
                    Modifier.align(if (i % 2 == 0) Alignment.Start else Alignment.End)
                        .fillMaxWidth(if (i % 2 == 0) .64f else .45f)
                        .height(46.dp)
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(16.dp),
                        )
                )
            }
        }
    } else
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = scroll,
            reverseLayout = true,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(messages.orEmpty(), key = { it.id }) { message ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement =
                        if (message.mine) Arrangement.End else Arrangement.Start,
                ) {
                    Column(
                        Modifier.fillMaxWidth(.83f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (message.mine) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerLowest
                            )
                            .padding(12.dp)
                    ) {
                        Text(
                            message.body.ifBlank { "Contenido disponible en Moodle" },
                            fontSize = LocalCampusTextSize.current.sp,
                            lineHeight = (LocalCampusTextSize.current + 6).sp,
                            color =
                                if (message.mine) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            institutionDate(message.timestamp) +
                                " · " +
                                institutionTime(message.timestamp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (messages?.isEmpty() == true) item { Text("Todavía no hay mensajes.") }
            if (more)
                item {
                    TextButton(
                        {
                            paging = true
                            scope.launch {
                                try {
                                    load(messages.orEmpty().size)
                                } finally {
                                    paging = false
                                }
                            }
                        },
                        enabled = !paging,
                    ) {
                        Text(if (paging) "Cargando…" else "Mensajes anteriores")
                    }
                }
        }
    if (sent && error) Text("Mensaje enviado. El historial sigue sin estar disponible.")
    if (error || sendFailed) {
        Text(
            if (sendFailed) "Envío sin confirmar. Revisa el historial antes de repetirlo."
            else if (sent) "Vuelve a intentar la consulta."
            else "No se pudo cargar el historial. Puedes seguir escribiendo.",
            color = MaterialTheme.colorScheme.error,
        )
        TextButton({
            sendFailed = false
            refresh++
        }) {
            Text("Actualizar historial")
        }
    }
    if (peer.canMessage)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                draft,
                { draft = it.take(4000) },
                Modifier.weight(1f),
                placeholder = { Text("Mensaje") },
                maxLines = 4,
                enabled = !sending,
            )
            IconButton(
                {
                    if (!sending) {
                        setSending(true)
                        scope.launch {
                            try {
                                val result = repo.send(peer.id, draft.trim())
                                sent = result.isSuccess
                                sendFailed = result.isFailure
                                if (result.isSuccess) {
                                    draft = ""
                                    if (messages != null) scroll.scrollToItem(0)
                                }
                                refresh++
                            } finally {
                                setSending(false)
                            }
                        }
                    }
                },
                enabled = !sending && draft.isNotBlank(),
            ) {
                DeskIcon(
                    DeskIconKind.SEND,
                    Modifier.size(22.dp),
                    LocalContentColor.current,
                    "Enviar mensaje",
                )
            }
        }
    else Text("Este usuario no admite mensajes.")
}
