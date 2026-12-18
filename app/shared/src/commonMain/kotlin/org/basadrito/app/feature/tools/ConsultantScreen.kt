package org.basadrito.app.feature.tools

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.Instant
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlin.coroutines.cancellation.CancellationException
import org.basadrito.app.designsystem.*
import org.basadrito.app.designsystem.decimalText
import org.basadrito.app.designsystem.wholeText
import org.basadrito.app.domain.academic.AcademicFeed
import org.basadrito.app.domain.academic.CourseGradeDetail
import org.basadrito.app.domain.academic.CourseContentSection
import org.basadrito.app.domain.academic.CourseFile
import org.basadrito.app.navigation.AppDestination
import org.basadrito.app.domain.courses.CourseSummary
import org.basadrito.app.feature.dashboard.courseDisplayName
import org.basadrito.app.feature.dashboard.globalAttendance
import org.basadrito.app.feature.dashboard.weightedAverage

@Serializable
private data class ConsultantSource(val title: String, val detail: String, val url: String? = null)

@Serializable
private data class ChatMessage(
    val id: Int,
    val fromUser: Boolean,
    val text: String,
    val source: ConsultantSource? = null,
    val previousResults: List<String> = emptyList(),
    @kotlinx.serialization.Transient val cards: List<ConsultantAcademicCard> = emptyList(),
)

@Serializable
private data class ConsultantThread(val id: Long, val messages: List<ChatMessage>)

private data class ConsultantRequest(
    val thread: Long,
    val question: String,
    val external: AuthorizedConsultantQuestion?,
    val history: List<ConsultantTurn> = emptyList(),
)

private data class ConsultantReply(
    val text: String,
    val source: ConsultantSource,
    val cards: List<ConsultantAcademicCard> = emptyList(),
)

private enum class ConsultantView {
    Home,
    Chat,
    Listen,
}

private const val LOCAL_SOURCE = "Información local de Basadrito"

private fun localSource(title: String) = ConsultantSource(title, LOCAL_SOURCE)

private fun greetingMessage() =
    ChatMessage(
        id = 0,
        fromUser = false,
        text =
            "Hola, soy el consultor de Basadrito. Puedo responderte con la información de tu cuenta: " +
                "horario, promedio, asistencia, créditos y tareas pendientes. " +
                "También puedo orientarte sobre matrícula, constancias y justificación de faltas.",
        source = localSource("Basadrito › Consultor"),
    )

@Composable
internal fun ConsultantScreen(
    courses: List<CourseSummary>,
    academic: AcademicFeed,
    grades: Result<List<CourseGradeDetail>>?,
    now: Instant,
    onBack: () -> Unit,
    accountId: String = "",
    loadCourseContents: suspend (Int) -> Result<List<CourseContentSection>> = { Result.success(emptyList()) },
    onNavigate: (AppDestination) -> Unit = {},
    onOpenFile: ((Int, CourseFile) -> Unit)? = null,
) = key(accountId) {
    val palette = LocalGlassPalette.current
    var view by rememberSaveable { mutableStateOf(ConsultantView.Home) }
    var draft by rememberSaveable { mutableStateOf("") }
    var messages by remember { mutableStateOf(listOf(greetingMessage())) }
    val historyStore = LocalConsultantHistory.current
    val modes = rememberConsultantModes(accountId)
    DisposableEffect(modes) { onDispose { modes.endScreenSession() } }
    var modePickerOpen by remember { mutableStateOf(false) }
    var threads by remember { mutableStateOf(emptyList<ConsultantThread>()) }
    var activeThread by remember { mutableStateOf<Long?>(null) }
    var nextThread by remember { mutableStateOf(1L) }
    var historyOpen by remember { mutableStateOf(false) }
    var pendingHistoryDelete by remember { mutableStateOf<Long?>(null) }
    var historyReady by remember { mutableStateOf(false) }
    var historyError by remember { mutableStateOf(false) }
    var revision by remember { mutableStateOf(0) }
    var thinkingThread by remember { mutableStateOf<Long?>(null) }
    val listState = rememberLazyListState()
    val inbox = remember { Channel<ConsultantRequest>(capacity = 8) }
    val currentCourses by rememberUpdatedState(courses)
    val currentAcademic by rememberUpdatedState(academic)
    val currentGrades by rememberUpdatedState(grades)
    val currentTime by rememberUpdatedState(now)
    val currentCourseContents by rememberUpdatedState(loadCourseContents)
    LaunchedEffect(historyStore, accountId) {
        if (historyStore != null && accountId.isNotBlank()) {
            try {
                threads = historyStore.read(accountId)?.let { Json.decodeFromString<List<ConsultantThread>>(it) }.orEmpty()
                nextThread = (threads.maxOfOrNull { it.id } ?: 0L) + 1L
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                historyError = true
            }
        }
        historyReady = true
    }
    LaunchedEffect(revision, historyStore, accountId) {
        if (revision > 0 && historyReady && historyStore != null && accountId.isNotBlank() && !historyError) {
            try {
                historyStore.write(accountId, Json.encodeToString(threads))
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                historyError = true
            }
        }
    }
    val voice = LocalConsultantVoice.current
    DisposableEffect(voice) {
        voice.enterChat()
        onDispose { voice.leaveChat() }
    }
    var readThread by remember { mutableStateOf<Long?>(null) }
    var hablandoId by remember { mutableStateOf<Int?>(null) }

    fun detenerVoz() {
        voice.detener()
        readThread = null
        hablandoId = null
    }

    fun irAHome() {
        detenerVoz()
        modes.dismissConfirmation()
        draft = ""
        activeThread = null
        view = ConsultantView.Home
        messages = listOf(greetingMessage())
    }

    fun putThread(id: Long, content: List<ChatMessage>) {
        val limited = content.takeLast(30)
        threads = (listOf(ConsultantThread(id, limited)) + threads.filterNot { it.id == id }).take(12)
        if (activeThread == id) messages = limited
        revision++
    }

    fun queue(
        raw: String,
        external: AuthorizedConsultantQuestion? = null,
        history: List<ConsultantTurn> = emptyList(),
    ) {
        val question = raw.trim().take(1200)
        if (question.isEmpty() || !historyReady || thinkingThread != null) return
        val thread = activeThread ?: nextThread
        if (!inbox.trySend(ConsultantRequest(thread, question, external, history)).isSuccess) return
        if (activeThread == null) {
            activeThread = thread
            nextThread++
        }
        val id = (messages.maxOfOrNull { it.id } ?: 0) + 1
        putThread(thread, messages + ChatMessage(id, true, question))
        thinkingThread = thread
        draft = ""
        view = ConsultantView.Chat
    }

    fun send(raw: String) {
        val question = raw.trim()
        if (question.isEmpty() || thinkingThread != null) return
        val local = consultantQuestionStaysLocal(question) || isConsultantDocumentQuestion(question)
        // Turnos recientes del hilo activo; el modelo externo los recibe como conversación
        // real (user/assistant) además de poder pedir datos con herramientas.
        val recent = messages.filter { it.id != 0 }.takeLast(8)
        val conversation =
            recent.dropWhile { !it.fromUser }
                .map { ConsultantTurn(it.fromUser, it.text.take(600)) }
        when {
            modes.mode == null -> modePickerOpen = true
            modes.mode != ConsultantMode.BASIC && (!local || needsAcademicReasoning(question)) -> {
                if (modes.ready) {
                    val options = buildMap {
                        val history = messages.filter { it.id != 0 }.takeLast(4).joinToString("\n") {
                            (if (it.fromUser) "Estudiante · " else "Consultor · ") + it.text.take(240)
                        }
                        put("Conversación reciente", history)
                        put("Cursos", courses.take(10).joinToString("\n") { courseDisplayName(it.name) })
                        grades?.getOrNull()?.let { rows ->
                            put("Notas · Intranet", rows.take(10).joinToString("\n") { row ->
                                val units = row.units.joinToString { it.total.ifBlank { "—" } }
                                "${row.courseName} · Final ${row.finalGrade ?: "sin nota"} · Unidades $units"
                            }.take(1150))
                        }
                        pendingTasks(academic)?.let { tasks ->
                            put("Pendientes · Moodle", tasks.take(8).joinToString("\n") { task ->
                                val course = courses.firstOrNull { it.id == task.courseId }?.name.orEmpty()
                                "$course · ${task.name} · ${taskDueLabel(task, now)}"
                            })
                        }
                        if (academic.snapshot.classes != null)
                            put("Horario · Intranet", consultantReply("horario", courses, academic, grades, now).text)
                        if (academic.snapshot.attendance != null)
                            put("Asistencia · Intranet", consultantReply("asistencia", courses, academic, grades, now).text)
                        messages.lastOrNull { it.previousResults.isNotEmpty() }?.let {
                            put("Últimos resultados locales", it.previousResults.take(3).joinToString("\n").take(1100))
                        }
                    }
                    if (modes.consentAccepted) {
                        // Sin diálogos repetidos: el contexto se elige solo según la pregunta.
                        val authorized = modes.prepare(question, options)
                        if (authorized != null) queue(question, authorized, conversation)
                        else modePickerOpen = true
                    } else {
                        modes.confirm(question, options)
                    }
                } else modePickerOpen = true
            }
            else -> queue(question)
        }
    }

    LaunchedEffect(inbox) {
        for ((thread, question, external, history) in inbox) {
            val reply = try {
                if (external != null) {
                    var gradesRequested = false
                    var attachments = emptyList<ConsultantAcademicCard>()
                    val answer = modes.askExternal(external, history = history) { tool ->
                        when (tool) {
                            "notas" -> gradesRequested = true
                            "archivos" -> if (isConsultantDocumentQuestion(question) && attachments.isEmpty()) {
                                attachments = resolveConsultantAcademicCards(question, currentCourses,
                                    currentGrades, currentCourseContents)?.cards.orEmpty()
                            }
                        }
                        if (tool == "archivos" && attachments.isNotEmpty())
                            "La app adjunta los archivos encontrados." else null
                    }
                    ConsultantReply(
                        answer.take(4000),
                        ConsultantSource(
                            when (external.mode) {
                                    ConsultantMode.CHATGPT -> "ChatGPT"
                                    ConsultantMode.ROUTER -> "OpenRouter · ${external.model}"
                                    else -> "Google Gemini"
                                },
                            "Respuesta externa, no oficial",
                        ),
                        if (gradesRequested) consultantGradeCards("notas " + question, currentCourses,
                            currentGrades)?.cards.orEmpty() + attachments else attachments,
                    )
                } else {
                    val result = resolveConsultantAcademicCards(question, currentCourses, currentGrades, currentCourseContents)
                    if (result == null) {
                        consultantReply(question, currentCourses, currentAcademic, currentGrades, currentTime)
                    } else {
                        ConsultantReply(result.text, localSource("Consulta académica"), result.cards)
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                ConsultantReply("No pude completar la consulta. Puedes volver a intentarlo.", localSource("Consultor"))
            }
            threads.firstOrNull { it.id == thread }?.let { previous ->
                val messageId = (previous.messages.maxOfOrNull { it.id } ?: 0) + 1
                val previousResults = reply.cards.map { card ->
                    (listOf(card.title, card.source) + card.rows).joinToString("\n").take(420)
                }
                putThread(thread, previous.messages + ChatMessage(
                    messageId, false, reply.text, reply.source, previousResults, reply.cards,
                ))
                if (readThread == thread && activeThread == thread && view == ConsultantView.Chat) {
                    readThread = null
                    if (voice.fase.value == FaseVoz.Lista) {
                        voice.hablar(reply.text)
                        hablandoId = messageId
                    }
                }
            }
            thinkingThread = null
        }
    }

    if (!modes.consentAccepted) {
        AlertDialog(
            onDismissRequest = { modes.acceptConsent() },
            title = { Text("Privacidad del Consultor") },
            text = {
                Text(
                    "El modo Básico responde en tu dispositivo. Si eliges OpenRouter, Gemini o ChatGPT, " +
                        "tu pregunta, los mensajes recientes de este chat y solo los datos académicos relacionados se envían a ese proveedor. " +
                        "No se envían tus credenciales ni tu Intranet.\n\n" +
                        "Este aviso se muestra una sola vez en esta cuenta."
                )
            },
            confirmButton = { TextButton(onClick = { modes.acceptConsent() }) { Text("Entendido") } },
        )
    }
    if (modes.mode == null || modePickerOpen) {
        ConsultantModePicker(
            modes = modes,
            onDismiss = { if (modes.mode == null) onBack() else modePickerOpen = false },
            onSelected = { modePickerOpen = false },
        )
    }
    ConsultantExternalConfirmation(
        modes,
        courses.map { it.id to courseDisplayName(it.name) },
        loadCourseContents,
    ) { approved ->
        val history =
            messages.filter { it.id != 0 }.takeLast(8)
                .dropWhile { !it.fromUser }
                .map { ConsultantTurn(it.fromUser, it.text.take(600)) }
        queue(approved.question, approved, history)
    }

    if (historyOpen && pendingHistoryDelete == null) {
        ConsultantHistoryDialog(
            threads = threads,
            activeThread = activeThread,
            loading = !historyReady,
            error = historyError,
            onDismiss = { historyOpen = false },
            onOpen = { thread ->
                detenerVoz()
                draft = ""
                activeThread = thread.id
                messages = thread.messages
                view = ConsultantView.Chat
                historyOpen = false
            },
            onDelete = { pendingHistoryDelete = it.id },
            onNew = {
                historyOpen = false
                irAHome()
            },
        )
    }
    pendingHistoryDelete?.let { id ->
        AlertDialog(
            onDismissRequest = { pendingHistoryDelete = null },
            title = { Text("¿Eliminar este chat?") },
            text = { Text("Se quitará la conversación del historial de este dispositivo.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        threads = threads.filterNot { it.id == id }
                        if (activeThread == id) irAHome()
                        revision++
                        pendingHistoryDelete = null
                    }
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingHistoryDelete = null }) { Text("Cancelar") }
            },
        )
    }

    val activeRequest = thinkingThread != null && thinkingThread == activeThread
    LaunchedEffect(view, activeThread, messages.lastOrNull()?.id, activeRequest) {
        if (view == ConsultantView.Chat && messages.isNotEmpty()) {
            val target = if (activeRequest) messages.size else messages.lastIndex
            listState.scrollToItem(target)
        }
    }

    Column(Modifier.fillMaxSize()) {
        ConsultantHeader(
            mode = modes.modeLabel,
            onMode = { modePickerOpen = true },
            onHistory = { historyOpen = true },
            onNew = if (view != ConsultantView.Home) ::irAHome else null,
            onClose =
                if (!LocalShellBackAvailable.current) ({ detenerVoz(); onBack() }) else null,
        )
        when (view) {
            ConsultantView.Home ->
                HomeView(
                    academic = academic,
                    courses = courses,
                    grades = grades,
                    now = now,
                    onAsk = ::send,
                    onDraft = { draft = it },
                    draft = draft,
                    onListen = { detenerVoz(); view = ConsultantView.Listen },
                )
            ConsultantView.Chat ->
                ChatView(
                    messages = messages,
                    listState = listState,
                    thinking = activeRequest,
                    canSend = thinkingThread == null && historyReady,
                    hablandoId = hablandoId,
                    onSpeak = { message ->
                        if (hablandoId == message.id) {
                            detenerVoz()
                        } else {
                            detenerVoz()
                            voice.hablar(message.text)
                            hablandoId = message.id
                        }
                    },
                    draft = draft,
                    onDraft = { draft = it },
                    onSend = { send(draft) },
                    onAsk = ::send,
                    onListen = { detenerVoz(); view = ConsultantView.Listen },
                    onNavigate = onNavigate,
                    onOpenFile = onOpenFile,
                )
            ConsultantView.Listen ->
                ListenView(
                    onClose = { view = ConsultantView.Chat },
                    onAsk = {
                        if (thinkingThread == null) {
                            send(it)
                            readThread = thinkingThread
                        }
                    },
                )
        }
    }
}

@Composable
private fun ConsultantHeader(
    mode: String,
    onMode: () -> Unit,
    onHistory: () -> Unit,
    onNew: (() -> Unit)?,
    onClose: (() -> Unit)?,
) {
    val palette = LocalGlassPalette.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(
            Modifier.weight(1f).heightIn(min = 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClickLabel = "Cambiar modo", onClick = onMode),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                "Consultor",
                color = palette.strong,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() },
            )
            Row(
                Modifier.padding(end = 5.dp, top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(mode, color = palette.muted, fontSize = 12.sp, maxLines = 1)
                DeskIcon(DeskIconKind.CHEVRON_RIGHT, Modifier.size(10.dp), palette.muted)
            }
        }
        DesktopIconCircle(description = "Historial de chats", onClick = onHistory, size = 48.dp) {
            DeskIcon(DeskIconKind.CLOCK, Modifier.size(19.dp), palette.strong)
        }
        if (onNew != null) {
            DesktopIconCircle(description = "Nuevo chat", onClick = onNew, size = 48.dp) {
                DeskIcon(DeskIconKind.PLUS, Modifier.size(19.dp), palette.strong)
            }
        }
        if (onClose != null) {
            DesktopIconCircle(description = "Cerrar Consultor", onClick = onClose, size = 48.dp) {
                DeskIcon(DeskIconKind.CLOSE, Modifier.size(19.dp), palette.strong)
            }
        }
    }
}

@Composable
private fun ConsultantHistoryDialog(
    threads: List<ConsultantThread>,
    activeThread: Long?,
    loading: Boolean,
    error: Boolean,
    onDismiss: () -> Unit,
    onOpen: (ConsultantThread) -> Unit,
    onDelete: (ConsultantThread) -> Unit,
    onNew: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Historial de chats") },
        text = {
            Column(
                Modifier.heightIn(max = 350.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when {
                    loading -> Text("Cargando conversaciones…")
                    error -> Text("El historial del dispositivo no está disponible.")
                    threads.isEmpty() -> Text("Aquí aparecerán las conversaciones que inicies.")
                }
                threads.forEach { thread ->
                    val title = thread.messages.firstOrNull { it.fromUser }?.text ?: "Conversación"
                    val lastAnswer =
                        thread.messages.lastOrNull { !it.fromUser && it.id != 0 }?.text
                    val shape = RoundedCornerShape(14.dp)
                    Row(
                        Modifier.fillMaxWidth().clip(shape)
                            .background(if (thread.id == activeThread) palette.accentSoft else palette.panel)
                            .padding(start = 4.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            Modifier.weight(1f)
                                .heightIn(min = 52.dp)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = "Abrir conversación",
                                    onClick = { onOpen(thread) },
                                )
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                title,
                                color = palette.strong,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!lastAnswer.isNullOrBlank()) {
                                Text(
                                    lastAnswer,
                                    color = palette.muted,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        TextButton(onClick = { onDelete(thread) }) { Text("Eliminar") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onNew) { Text("Nuevo chat") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
    )
}

/* --------------------------------------------------------------- vista inicio */

@Composable
private fun HomeView(
    academic: AcademicFeed,
    courses: List<CourseSummary>,
    grades: Result<List<CourseGradeDetail>>?,
    now: Instant,
    onAsk: (String) -> Unit,
    onDraft: (String) -> Unit,
    draft: String,
    onListen: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val pending = remember(academic, now) { pendingTasks(academic) }
    val next =
        remember(academic.snapshot.classes, courses, now) {
            academic.snapshot.classes?.let { nextEnrolledClass(courses, it, now) }
        }
    val contextLine = buildString {
        if (!pending.isNullOrEmpty())
            append(
                "Tienes ${pending.size} ${if (pending.size == 1) "tarea pendiente" else "tareas pendientes"}"
            )
        if (next != null) {
            if (isNotEmpty()) append(" · ")
            append(
                "Próxima clase: ${courseDisplayName(next.first.name)}, ${relativeDayLabel(next.second, now)}"
            )
        }
        if (isEmpty()) append("Pregúntame por tu horario, promedio, asistencia o tareas.")
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.weight(1.8f).fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            ConsultantAvatar(Modifier.fillMaxSize().widthIn(max = 560.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "Hola, soy tu consultor",
            color = palette.strong,
            fontSize = 26.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            contextLine,
            color = palette.muted,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 2,
        )
        Spacer(Modifier.height(12.dp))
        Spacer(Modifier.height(24.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                    "¿Cuál es mi promedio?",
                    "¿Qué clase sigue?",
                    "Tareas pendientes",
                    "¿Cómo va mi asistencia?",
                    "¿Cuántos créditos me faltan?",
                    "¿Dónde me matriculo?",
                    "¿Cómo solicito una constancia de estudios?",
                    "¿Cómo justifico una falta?",
                )
                .forEach { chip ->
                    DesktopPill(chip, height = 38.dp, onClick = { onAsk(chip) })
                }
        }
        Spacer(Modifier.weight(0.45f))
        ConsultantComposer(
            draft = draft,
            onDraft = onDraft,
            onSend = { onAsk(draft) },
            onListen = onListen,
        )
        Spacer(Modifier.height(14.dp))
    }
}

/* --------------------------------------------------------------- vista escucha */

@Composable
private fun ListenView(onClose: () -> Unit, onAsk: (String) -> Unit) {
    val palette = LocalGlassPalette.current
    val stt = LocalConsultantStt.current
    DisposableEffect(stt) { onDispose { stt.cancelar() } }
    val faseStt = stt.fase.collectAsState().value
    val escuchando = stt.escuchando.collectAsState().value
    val procesando = stt.procesando.collectAsState().value
    val ultima = stt.transcripcion.collectAsState().value
    var vista by remember(stt) { mutableStateOf(ultima?.id ?: 0L) }
    LaunchedEffect(ultima) {
        val t = ultima
        if (t != null && t.id != vista && t.texto.isNotBlank()) {
            vista = t.id
            onAsk(t.texto)
        }
    }

    val escuchandoUi = escuchando
    val nivel = stt.nivel.collectAsState().value

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                DesktopIconCircle(description = "Volver al chat", onClick = onClose, size = 40.dp) {
                    DeskIcon(DeskIconKind.ARROW_LEFT, Modifier.size(17.dp), palette.muted)
                }
                Spacer(Modifier.weight(1f))
                DesktopIconCircle(
                    description = "Cancelar escucha",
                    onClick = {
                        stt.cancelar()
                        onClose()
                    },
                    size = 40.dp,
                ) {
                    DeskIcon(DeskIconKind.CLOSE, Modifier.size(17.dp), palette.muted)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center) {
                if (escuchandoUi) {
                    val rings = rememberInfiniteTransition(label = "anillos")
                    val ring by
                        rings.animateFloat(
                            0f,
                            1f,
                            infiniteRepeatable(tween(2000), RepeatMode.Restart),
                            "anillo-1",
                        )
                    val ring2 by
                        rings.animateFloat(
                            0f,
                            1f,
                            infiniteRepeatable(tween(2000, delayMillis = 1000), RepeatMode.Restart),
                            "anillo-2",
                        )
                    val impulso = 1f + 0.30f * nivel
                    listOf(ring, ring2).forEach { phase ->
                        Box(
                            Modifier.fillMaxHeight(((0.80f + 0.08f * phase) * impulso).coerceIn(0.2f, 1f))
                                .aspectRatio(1f)
                                .alpha(((1f - phase) * (0.35f + 0.45f * nivel)))
                                .clip(CircleShape)
                                .border(BorderStroke(1.5.dp, palette.accent), CircleShape)
                        )
                    }
                }
                ConsultantAvatar(Modifier.fillMaxHeight(.85f).aspectRatio(1f))
            }
            Text(
                when {
                    procesando -> "Transcribiendo…"
                    escuchandoUi -> "Escuchando…"
                    else -> "Pulsa para hablar"
                },
                color = palette.strong,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            // Lo que whisper reconoce en vivo mientras dura la sesión; se corrige solo.
            val vivo = stt.textoVivo.collectAsState().value
            if (vivo.isNotBlank()) {
                Text(
                    vivo,
                    color = palette.strong,
                    fontSize = 16.sp,
                    lineHeight = 23.sp,
                    maxLines = 4,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.widthIn(max = 560.dp),
                )
                Spacer(Modifier.height(8.dp))
            }
            if (escuchandoUi && faseStt == FaseStt.Lista) {
                // Barra explícita de qué tan fuerte llegas al micrófono: el anillo solo
                // confirma que hay sesión; esto confirma que hay VOZ.
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier.width(160.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(palette.card)
                    ) {
                        Box(
                            Modifier.fillMaxWidth((0.04f + nivel).coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(3.dp))
                                .background(palette.accent)
                        )
                    }
                    Text(
                        when {
                            nivel < 0.03f -> "te escucho débil: acércate o sube la voz"
                            nivel > 0.95f -> "se satura: baja un poco"
                            else -> "te escucho bien"
                        },
                        color = palette.faint,
                        fontSize = 11.sp,
                    )
                }
            }
            Text(
                when {
                    procesando -> "Procesando la grabación…"
                    faseStt == FaseStt.Lista && escuchandoUi -> "Termina la grabación para enviar tu pregunta."
                    faseStt == FaseStt.Lista -> "Usa el micrófono para enviar una pregunta por voz."
                    else -> "Reconocimiento de voz"
                },
                color = palette.faint,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            if (faseStt != FaseStt.Lista) {
                ModelStatusChip(
                    model = "Modelo de escucha",
                    fase = faseStt.comoFaseVoz(),
                    progreso = stt.progreso.collectAsState().value,
                )
            }
            if (faseStt == FaseStt.NoDescargado) {
                Spacer(Modifier.height(14.dp))
                GlassCard(Modifier.widthIn(max = 420.dp), radius = 18.dp) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            "Toca el micrófono para descargar el modelo de escucha local (~62 MB). Después funciona sin internet.",
                            color = palette.muted,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        )
                        Spacer(Modifier.height(10.dp))
                        DesktopPill("Escribir", height = 32.dp, onClick = onClose)
                    }
                }
            } else if (faseStt == FaseStt.NoDisponible) {
                Spacer(Modifier.height(14.dp))
                GlassCard(Modifier.widthIn(max = 420.dp), radius = 18.dp) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                        "No hay reconocimiento de voz disponible. Comprueba los servicios de voz o escribe tu pregunta.",
                            color = palette.muted,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        )
                        Spacer(Modifier.height(10.dp))
                        DesktopPill("Escribir", height = 32.dp, onClick = onClose)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Box(
                Modifier.size(76.dp)
                    .clip(CircleShape)
                    .background(if (escuchandoUi) palette.accent else palette.card)
                    .border(
                        BorderStroke(
                            1.dp,
                            if (escuchandoUi) Color.Transparent else palette.cardBorder,
                        ),
                        CircleShape,
                    )
                    .clickable(enabled = faseStt == FaseStt.Lista || faseStt == FaseStt.NoDescargado) {
                        when {
                            faseStt == FaseStt.NoDescargado -> stt.preparar()
                            faseStt == FaseStt.Lista -> stt.alternarEscucha()
                            else -> Unit
                        }
                    }
                    .semantics {
                        contentDescription = if (escuchandoUi) "Detener escucha" else "Hablar"
                    },
                contentAlignment = Alignment.Center,
            ) {
                DeskIcon(
                    DeskIconKind.MIC,
                    Modifier.size(28.dp),
                    if (escuchandoUi) palette.onAccent else palette.strong,
                )
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

/* --------------------------------------------------------------- vista chat */

@Composable
private fun ModelStatusChip(model: String, fase: FaseVoz, progreso: Float? = null) {
    val palette = LocalGlassPalette.current
    val (label, color) =
        when (fase) {
            FaseVoz.NoDisponible -> "$model · no disponible" to palette.faint
            FaseVoz.NoDescargado -> "$model · no descargado" to palette.muted
            FaseVoz.Descargando -> "$model · descargando…" to palette.info
            FaseVoz.Cargando -> "$model · cargando…" to palette.warning
            FaseVoz.Lista -> "$model · listo" to Color(0xFF2FB98B)
        }
    val texto =
        if (fase == FaseVoz.Descargando && progreso != null) {
            "$label ${(progreso * 100).toInt()} %"
        } else label
    val detail =
        when (fase) {
            FaseVoz.NoDisponible -> "Esta plataforma todavía no tiene motor de voz."
            FaseVoz.NoDescargado -> "Toca para descargarlo; después corre 100 % local."
            FaseVoz.Descargando -> "Puedes seguir usando el consultor mientras termina."
            FaseVoz.Cargando -> "Se está preparando en memoria; tarda unos segundos."
            FaseVoz.Lista -> "Corre localmente; nada sale de tu dispositivo."
        }
    Row(
        Modifier.clip(RoundedCornerShape(50))
            .background(palette.card)
            .border(BorderStroke(1.dp, palette.cardBorder), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .semantics { contentDescription = "$label. $detail" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(texto, color = palette.muted, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun ChatView(
    messages: List<ChatMessage>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    thinking: Boolean,
    canSend: Boolean,
    hablandoId: Int?,
    onSpeak: (ChatMessage) -> Unit,
    draft: String,
    onDraft: (String) -> Unit,
    onSend: () -> Unit,
    onAsk: (String) -> Unit,
    onListen: () -> Unit,
    onNavigate: (AppDestination) -> Unit,
    onOpenFile: ((Int, CourseFile) -> Unit)?,
) {
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    Column(Modifier.fillMaxHeight().widthIn(max = 780.dp).fillMaxWidth().padding(horizontal = 14.dp)) {
        var scale by rememberSaveable { mutableStateOf(100) }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            ConsultantAvatar(Modifier.size(if (imeVisible) 36.dp else 56.dp))
            TextButton(
                onClick = { scale = if (scale >= 145) 100 else scale + 15 },
                modifier = Modifier.align(Alignment.CenterEnd).semantics {
                    contentDescription = "Tamaño del texto, $scale por ciento. Cambiar"
                },
            ) { Text("Aa · $scale%") }
        }
        val density = LocalDensity.current
        androidx.compose.runtime.CompositionLocalProvider(
            LocalDensity provides androidx.compose.ui.unit.Density(density.density, density.fontScale * scale / 100f)
        ) {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                state = listState,
                contentPadding = PaddingValues(vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(messages, key = { it.id }) { message ->
                    MessageBubble(message, hablandoId, onSpeak, onNavigate, onOpenFile)
                }
                if (thinking) item(key = "thinking") { ThinkingBubble() }
            }
        }
        if (!imeVisible && messages.none { it.fromUser }) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                listOf("¿Dónde veo mi horario?", "¿Cuáles son mis notas?", "¿Qué tareas tengo pendientes?")
                    .forEach { suggestion ->
                        DesktopPill(suggestion, height = 36.dp, onClick = { onAsk(suggestion) })
                    }
            }
            Spacer(Modifier.height(8.dp))
        }
        ConsultantComposer(
            draft = draft,
            onDraft = onDraft,
            onSend = onSend,
            onListen = onListen,
            sendEnabled = canSend,
        )
        Spacer(Modifier.height(if (imeVisible) 6.dp else 10.dp))
    }
}

@Composable
private fun ThinkingBubble() {
    val palette = LocalGlassPalette.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Box(
            Modifier.clip(RoundedCornerShape(16.dp))
                .background(palette.card)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            ThinkingDots()
        }
    }
}

@Composable
private fun ThinkingDots() {
    val palette = LocalGlassPalette.current
    val pulse = rememberInfiniteTransition(label = "pensando")
    val alpha by
        pulse.animateFloat(0.35f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), "pulso")
    Text("Pensando…", color = palette.faint, fontSize = 12.sp, modifier = Modifier.alpha(alpha))
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    hablandoId: Int? = null,
    onSpeak: ((ChatMessage) -> Unit)? = null,
    onNavigate: (AppDestination) -> Unit,
    onOpenFile: ((Int, CourseFile) -> Unit)?,
) {
    val palette = LocalGlassPalette.current
    val vozLista = LocalConsultantVoice.current.fase.collectAsState().value == FaseVoz.Lista
    if (message.fromUser) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Box(
                Modifier.widthIn(max = 520.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.accent)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                SelectionContainer {
                    Text(message.text, color = palette.onAccent, fontSize = 15.sp, lineHeight = 21.sp)
                }
            }
        }
        return
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Column(
            Modifier.weight(1f, fill = false).widthIn(max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            // Burbuja solo con el texto; las tarjetas académicas van como widgets aparte.
            Column(
                Modifier.clip(RoundedCornerShape(16.dp))
                    .background(palette.card)
                    .border(BorderStroke(1.dp, palette.cardBorder), RoundedCornerShape(16.dp))
                    .padding(13.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                if (message.text.isEmpty()) {
                    ThinkingDots()
                } else {
                    SelectionContainer {
                        Text(
                            consultantMarkdown(message.text, palette.strong, palette.panel),
                            color = palette.strong,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                        )
                    }
                }
            }
            if (message.cards.isNotEmpty()) {
                ConsultantAcademicCards(message.cards, onNavigate, onOpenFile)
            } else if (message.previousResults.isNotEmpty()) {
                Text("Resultados guardados · vuelve a preguntar para actualizarlos", color = palette.muted, fontSize = 12.sp)
                message.previousResults.forEach { Text(it, color = palette.strong, fontSize = 13.sp, lineHeight = 19.sp) }
            }
            message.source?.takeIf { it.url != null }?.let { source ->
                val uriHandler = LocalUriHandler.current
                val sourceLink =
                    source.url?.let { url ->
                        Modifier.clickable(
                            role = Role.Button,
                            onClickLabel = "Abrir fuente oficial",
                        ) { uriHandler.openUri(url) }
                    } ?: Modifier
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.panel)
                        .then(sourceLink)
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DeskIcon(
                        if (source.url == null) DeskIconKind.FILE_TEXT else DeskIconKind.ARROW_UP_RIGHT,
                        Modifier.size(16.dp),
                        palette.info,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            source.title,
                            color = palette.strong,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            source.detail,
                            color = palette.muted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (vozLista && onSpeak != null && message.text.isNotEmpty()) {
                val hablando = hablandoId == message.id
                DesktopIconCircle(
                    description = if (hablando) "Detener voz" else "Escuchar respuesta",
                    onClick = { onSpeak(message) },
                    size = 48.dp,
                    background = if (hablando) palette.accent else palette.panel,
                ) {
                    DeskIcon(
                        DeskIconKind.VOICE,
                        Modifier.size(17.dp),
                        if (hablando) palette.onAccent else palette.muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun ConsultantComposer(
    draft: String,
    onDraft: (String) -> Unit,
    onSend: () -> Unit,
    onListen: () -> Unit,
    sendEnabled: Boolean = true,
) {
    val palette = LocalGlassPalette.current
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(23.dp)
    val ready = sendEnabled && draft.isNotBlank()
    val submit: () -> Unit = {
        if (ready) {
            focus.clearFocus()
            onSend()
        }
    }
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 58.dp)
            .clip(shape)
            .background(palette.card)
            .border(BorderStroke(1.dp, if (focused) palette.accent else palette.cardBorder), shape)
            .padding(start = 14.dp, top = 4.dp, end = 5.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicTextField(
            value = draft,
            onValueChange = { onDraft(it.take(1200)) },
            singleLine = true,
            textStyle = TextStyle(color = palette.strong, fontSize = 15.sp, lineHeight = 21.sp),
            cursorBrush = SolidColor(palette.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { submit() }),
            modifier = Modifier.weight(1f)
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = "Mensaje para el consultor" },
            decorationBox = { textField ->
                Box(
                    Modifier.heightIn(min = 48.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (draft.isEmpty()) {
                        Text(
                            "Escribe un mensaje",
                            color = palette.muted,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    textField()
                }
            },
        )
        DesktopIconCircle(
            description = "Hablar con el consultor",
            onClick = { focus.clearFocus(); onListen() },
            size = 48.dp,
        ) {
            DeskIcon(DeskIconKind.MIC, Modifier.size(19.dp), palette.strong)
        }
        DesktopIconCircle(
            description = "Enviar consulta",
            onClick = submit,
            size = 48.dp,
            background = if (ready) palette.accent else palette.track,
            enabled = ready,
        ) {
            DeskIcon(DeskIconKind.SEND, Modifier.size(19.dp), if (ready) palette.onAccent else palette.muted)
        }
    }
}

/* --------------------------------------------------------- asistente local */

private fun consultantReply(
    question: String,
    courses: List<CourseSummary>,
    academic: AcademicFeed,
    grades: Result<List<CourseGradeDetail>>?,
    now: Instant,
): ConsultantReply {
    institutionalAnswer(question)?.let { official ->
        return ConsultantReply(
            official.text,
            ConsultantSource(official.sourceTitle, "Abrir fuente oficial", official.url),
        )
    }
    val q = normalizeConsultantQuestion(question)
    fun answer(body: String, source: String) = ConsultantReply(body, localSource(source))
    fun asks(vararg needles: String) = needles.any { it in q }

    return when {
        asks("horario", "aula", "clase", "laboratorio") &&
            !asks("asistencia", "falta", "credito", "promedio", "tarea") -> {
            val rows = academic.snapshot.classes
            val next = if (rows == null) null else nextEnrolledClass(courses, rows, now)
            when {
                rows == null ->
                    answer(
                        "El horario de Intranet no está disponible en este momento. Cuando se sincronice " +
                            "podrás consultar aquí tu próxima clase, su aula y su docente.",
                        "Cursos › Horario",
                    )
                next == null ->
                    answer(
                        "Puedes verlo en Cursos › Horario. No hay una próxima clase registrada para este período.",
                        "Cursos › Horario",
                    )
                else -> {
                    val (course, row) = next
                    val where = row.detail.ifBlank { "sin aula asignada" }
                    answer(
                        "Puedes verlo en Cursos › Horario. Tu próxima clase es " +
                            "${courseDisplayName(course.name)}, ${relativeDayLabel(row, now)} de " +
                            "${row.startTime} a ${row.endTime} en $where.",
                        "Cursos › Horario",
                    )
                }
            }
        }

        asks("promedio", "nota", "calific") -> {
            val loaded = grades?.getOrNull()
            when {
                grades == null ->
                    answer(
                        "Tus notas todavía no se han consultado. Abre Cursos › Promedios para cargarlas.",
                        "Cursos › Promedios",
                    )
                loaded == null ->
                    answer(
                        "No se pudieron cargar tus calificaciones en este momento. La información local " +
                            "se conserva, pero el promedio no está disponible.",
                        "Cursos › Promedios",
                    )
                else -> {
                    val average = weightedAverage(loaded)
                    if (average.value == null)
                        answer(
                            "Aún no hay calificaciones finales registradas para este período, así que no " +
                                "puedo calcular tu promedio ponderado.",
                            "Cursos › Promedios",
                        )
                    else
                        answer(
                            "Tu promedio ponderado es ${decimalText(average.value)} de 20, calculado con " +
                                "${average.gradedCourses} de ${average.totalCourses} cursos con nota final.",
                            "Cursos › Promedios",
                        )
                }
            }
        }

        asks("credito", "malla", "egresar") -> {
            val credits = academic.snapshot.credits
            if (credits == null)
                answer(
                    "El avance curricular no está disponible en este momento, así que no puedo calcular " +
                        "cuántos créditos te faltan.",
                    "Cursos › Progreso",
                )
            else
                answer(
                    "Has aprobado ${wholeText(credits.approved)} de ${wholeText(credits.total)} créditos " +
                        "(${decimalText(credits.fraction * 100, 1)} % de la malla). Te faltan " +
                        "${wholeText(credits.total - credits.approved)} créditos según los créditos aprobados registrados.",
                    "Cursos › Progreso",
                )
        }

        asks("asistencia", "falta", "inasistencia") -> {
            val rows = academic.snapshot.attendance
            val average = globalAttendance(rows)
            val registered = rows.orEmpty().mapNotNull { it.percentage }.size
            when {
                rows == null ->
                    answer(
                        "La asistencia aún no está disponible. Abre Cursos › Asistencia para consultarla.",
                        "Cursos › Asistencia",
                    )
                average == null ->
                    answer(
                        "No hay porcentajes de asistencia registrados para este período.",
                        "Cursos › Asistencia",
                    )
                else ->
                    answer(
                        "Tu asistencia global es ${decimalText(average, 1)} %, ponderada sobre las clases " +
                            "registradas en $registered ${if (registered == 1) "curso" else "cursos"}. Revisa el detalle por " +
                            "curso en Cursos › Asistencia.",
                        "Cursos › Asistencia",
                    )
            }
        }

        asks("tarea", "entrega", "pendiente", "vence") -> {
            val tasks = academic.snapshot.tasks
            val pending = pendingTasks(academic)
            when {
                tasks == null ->
                    answer(
                        "Las tareas aún no están disponibles. Cuando Moodle sincronice podrás verlas aquí.",
                        "Cursos › Tareas",
                    )
                pending.isNullOrEmpty() ->
                    answer(
                        if (
                            academic.tasksPartial ||
                                academic.hasUnknownTaskStatus ||
                                tasks.any { it.pending == null }
                        )
                            "No pude confirmar la lista completa de tareas, pero no encontré entregas pendientes confirmadas."
                        else "No tienes tareas pendientes registradas en este momento.",
                        "Cursos › Tareas",
                    )
                else -> {
                    val shown =
                        pending.take(3).joinToString("; ") { task ->
                            val course =
                                courses
                                    .firstOrNull { it.id == task.courseId }
                                    ?.let { courseDisplayName(it.name) } ?: "Aula virtual"
                            "${task.name} ($course) · ${taskDueLabel(task, now)}"
                        }
                    val rest = if (pending.size > 3) " y ${pending.size - 3} más." else "."
                    answer(
                        "Tienes ${pending.size} ${if (pending.size == 1) "tarea pendiente" else "tareas pendientes"}: " +
                            "$shown$rest",
                        "Cursos › Tareas",
                    )
                }
            }
        }

        else ->
            answer(
                "No tengo ese dato. Puedo ayudarte con tu horario, promedio, asistencia, créditos y tareas " +
                    "pendientes. Para trámites, prueba con matrícula, constancia de estudios o " +
                    "justificación de faltas.",
                "Basadrito › Límites de información",
            )
    }
}
