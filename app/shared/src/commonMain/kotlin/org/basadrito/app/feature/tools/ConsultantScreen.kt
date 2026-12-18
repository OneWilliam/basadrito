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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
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

/**
 * Consultor de Basadrito con la mascota como persona, en tres vistas: inicio con acciones rápidas,
 * escucha (el STT local llega con el modelo de voz) y chat con respuestas reveladas
 * progresivamente. No hay backend conversacional: el motor responde con plantillas sobre los datos
 * de la cuenta y enlaza canales oficiales para las consultas institucionales.
 */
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
    val thread: Long, val question: String, val external: AuthorizedConsultantQuestion?,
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
    var modePickerOpen by remember { mutableStateOf(false) }
    var threads by remember { mutableStateOf(emptyList<ConsultantThread>()) }
    var activeThread by remember { mutableStateOf<Long?>(null) }
    var nextThread by remember { mutableStateOf(1L) }
    var historyOpen by remember { mutableStateOf(false) }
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
    var hablandoId by remember { mutableStateOf<Int?>(null) }

    fun detenerVoz() {
        voice.detener()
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

    fun queue(raw: String, external: AuthorizedConsultantQuestion? = null) {
        val question = raw.trim().take(1200)
        if (question.isEmpty() || !historyReady || thinkingThread != null) return
        val thread = activeThread ?: nextThread
        if (!inbox.trySend(ConsultantRequest(thread, question, external)).isSuccess) return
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
        when {
            modes.mode == null -> modePickerOpen = true
            modes.mode == ConsultantMode.BYOK && !local -> {
                if (modes.ready) modes.confirm(question) else modePickerOpen = true
            }
            else -> queue(question)
        }
    }

    LaunchedEffect(inbox) {
        for ((thread, question, external) in inbox) {
            val reply = try {
                if (external != null) {
                    ConsultantReply(
                        modes.askExternal(external).take(4000),
                        ConsultantSource("Google Gemini", "Respuesta externa, no oficial"),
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
            }
            thinkingThread = null
        }
    }

    if (modes.mode == null || modePickerOpen) {
        ConsultantModePicker(
            modes = modes,
            onDismiss = { if (modes.mode == null) onBack() else modePickerOpen = false },
            onSelected = { modePickerOpen = false },
        )
    }
    ConsultantExternalConfirmation(modes) { approved -> queue(approved.question, approved) }

    if (historyOpen) {
        AlertDialog(
            onDismissRequest = { historyOpen = false },
            title = { Text("Historial de chats") },
            text = {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    if (historyError) Text("El historial del dispositivo no está disponible. Puedes seguir usando el chat.")
                    if (threads.isEmpty()) Text("Todavía no tienes conversaciones guardadas.")
                    threads.forEach { thread ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = {
                                    detenerVoz()
                                    activeThread = thread.id
                                    messages = thread.messages
                                    view = ConsultantView.Chat
                                    historyOpen = false
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(thread.messages.firstOrNull { it.fromUser }?.text?.take(80) ?: "Conversación", maxLines = 2)
                            }
                            TextButton(onClick = {
                                threads = threads.filterNot { it.id == thread.id }
                                if (activeThread == thread.id) irAHome()
                                revision++
                            }) { Text("Eliminar") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { historyOpen = false }) { Text("Cerrar") } },
        )
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DesktopIconCircle(description = "Historial de chats", onClick = { historyOpen = true }, size = 44.dp) {
                DeskIcon(DeskIconKind.CLOCK, Modifier.size(20.dp), palette.strong)
            }
            DesktopPill(if (modes.mode == ConsultantMode.BYOK) "BYOK" else "Modo básico", height = 36.dp, onClick = { modePickerOpen = true })
            Spacer(Modifier.weight(1f))
            if (!LocalShellBackAvailable.current) {
                DesktopIconCircle(description = "Cerrar Consultor", onClick = { detenerVoz(); onBack() }, size = 44.dp) {
                    DeskIcon(DeskIconKind.CLOSE, Modifier.size(20.dp), palette.strong)
                }
            }
        }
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
                    onListen = { view = ConsultantView.Listen },
                )
            ConsultantView.Chat ->
                ChatView(
                    messages = messages,
                    listState = listState,
                    thinking = thinkingThread != null && thinkingThread == activeThread,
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
                    onHome = ::irAHome,
                    draft = draft,
                    onDraft = { draft = it },
                    onSend = { send(draft) },
                    onAsk = ::send,
                    onListen = { view = ConsultantView.Listen },
                    onNavigate = onNavigate,
                    onOpenFile = onOpenFile,
                )
            ConsultantView.Listen ->
                ListenView(
                    onClose = { view = ConsultantView.Chat },
                    onAsk = ::send,
                )
        }
    }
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
        ModelStatusChip(model = "Modelo local", fase = FaseVoz.NoDisponible)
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
    val faseStt = stt.fase.collectAsState().value
    val escuchando = stt.escuchando.collectAsState().value
    val procesando = stt.procesando.collectAsState().value
    val ultima = stt.transcripcion.collectAsState().value
    var simulada by remember { mutableStateOf(false) }

    // -demo: la animación de ensayo sigue visible donde no hay motor todavía.
    LaunchedEffect(simulada) {
        if (simulada) {
            delay(2600)
            simulada = false
        }
    }

    // Cuando llega una transcripción, se vuelve al chat y se pregunta tal cual.
    var vista by remember { mutableStateOf(0L) }
    LaunchedEffect(ultima) {
        val t = ultima
        if (t != null && t.id != vista && t.texto.isNotBlank()) {
            vista = t.id
            onAsk(t.texto)
        }
    }

    val escuchandoUi = escuchando || simulada
    val nivel = stt.nivel.collectAsState().value

    Box(Modifier.fillMaxSize()) {
        // Capa 0: el avatar ocupa todo el fondo. Los controles flotan encima.
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            // Anillos que respiran mientras escucha y crecen con el nivel del micrófono:
            // feedback inmediato de "te estoy escuchando", antes de que haya palabras.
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
            ConsultantAvatar(Modifier.fillMaxHeight(0.74f).aspectRatio(1f))
        }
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
            Spacer(Modifier.weight(1f))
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
                    procesando -> "Whisper corre en tu dispositivo; nada sale a internet."
                    faseStt == FaseStt.Lista && escuchandoUi ->
                        "Las palabras aparecen al reconocerlas; toca de nuevo para terminar."
                    faseStt == FaseStt.Lista ->
                        "Enciende el micro; escribiré lo que escuche aquí mismo."
                    else -> "El reconocimiento de voz correrá localmente en tu dispositivo."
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
                            "El modelo de escucha local se integra en una fase posterior. Por ahora, escríbeme.",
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
                    .clickable {
                        when {
                            faseStt == FaseStt.NoDescargado -> stt.preparar()
                            faseStt == FaseStt.Lista -> stt.alternarEscucha()
                            else -> simulada = !simulada // sin motor: animación de ensayo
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
    hablandoId: Int?,
    onSpeak: (ChatMessage) -> Unit,
    onHome: () -> Unit,
    draft: String,
    onDraft: (String) -> Unit,
    onSend: () -> Unit,
    onAsk: (String) -> Unit,
    onListen: () -> Unit,
    onNavigate: (AppDestination) -> Unit,
    onOpenFile: ((Int, CourseFile) -> Unit)?,
) {
    val palette = LocalGlassPalette.current
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DesktopIconCircle(description = "Volver al inicio", onClick = onHome, size = 40.dp) {
                DeskIcon(DeskIconKind.ARROW_LEFT, Modifier.size(17.dp), palette.muted)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Consultor",
                    color = palette.strong,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF2FB98B)))
                    Text(
                        "En línea · información de tu cuenta",
                        color = palette.faint,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val voz = LocalConsultantVoice.current
            val faseVoz = voz.fase.collectAsState().value
            if (faseVoz != FaseVoz.Lista) {
                ModelStatusChip(
                    model = "Modelo de voz",
                    fase = faseVoz,
                    progreso = voz.progreso.collectAsState().value,
                )
                Spacer(Modifier.width(10.dp))
            }
            DesktopOutlinePill(
                label = "Nueva consulta",
                onClick = onHome,
                leading = { DeskIcon(DeskIconKind.PLUS, Modifier.size(14.dp), palette.muted) },
            )
        }
        Spacer(Modifier.height(10.dp))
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
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            listOf(
                    "¿Dónde veo mi horario?",
                    "¿Cuál es mi promedio?",
                    "¿Cuántas tareas tengo pendientes?",
                    "¿Dónde me matriculo?",
                    "¿Cómo solicito una constancia de estudios?",
                    "¿Cómo justifico una falta?",
                )
                .forEach { suggestion ->
                    DesktopPill(suggestion, height = 32.dp, onClick = { onAsk(suggestion) })
                }
        }
        Spacer(Modifier.height(10.dp))
        // Puerta de entrada de la voz local: si falta descargar, un toque la trae.
        // Puerta de entrada de la voz local: si falta descargar, un toque la trae.
        val voz = LocalConsultantVoice.current
        val faseVoz = voz.fase.collectAsState().value
        if (faseVoz == FaseVoz.NoDescargado) {
            DesktopPill("Activar voz local", height = 32.dp, onClick = { voz.preparar() })
            Spacer(Modifier.height(4.dp))
        }
        ConsultantComposer(
            draft = draft,
            onDraft = onDraft,
            onSend = onSend,
            onListen = onListen,
        )
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun ThinkingBubble() {
    val palette = LocalGlassPalette.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        BasadritoMascot(Modifier.size(30.dp), mood = MascotMood.Thinking)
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
                Text(message.text, color = palette.onAccent, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
        return
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        BasadritoMascot(
            Modifier.size(30.dp),
            mood = if (hablandoId == message.id) MascotMood.Happy else MascotMood.Idle,
        )
        Column(
            Modifier.widthIn(max = 560.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.card)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            if (message.text.isEmpty()) {
                ThinkingDots()
            } else {
                Text(message.text, color = palette.strong, fontSize = 12.sp, lineHeight = 18.sp)
            }
            if (message.cards.isNotEmpty()) {
                ConsultantAcademicCards(message.cards, onNavigate, onOpenFile)
            } else if (message.previousResults.isNotEmpty()) {
                Text("Resultados guardados · vuelve a preguntar para actualizarlos", color = palette.muted, fontSize = 10.sp)
                message.previousResults.forEach { Text(it, color = palette.strong, fontSize = 11.sp) }
            }
            message.source?.let { source ->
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
                    DeskIcon(DeskIconKind.CHECK_CIRCLE, Modifier.size(15.dp), palette.info)
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            source.title,
                            color = palette.strong,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            source.detail,
                            color = palette.faint,
                            fontSize = 9.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        if (vozLista && onSpeak != null && message.text.isNotEmpty()) {
            val hablando = hablandoId == message.id
            DesktopIconCircle(
                description = if (hablando) "Detener voz" else "Escuchar respuesta",
                onClick = { onSpeak(message) },
                size = 32.dp,
                background = if (hablando) palette.accent else palette.card,
            ) {
                DeskIcon(
                    DeskIconKind.VOICE,
                    Modifier.size(15.dp),
                    if (hablando) palette.onAccent else palette.muted,
                )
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
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(28.dp)
    val ready = draft.isNotBlank()
    Row(
        Modifier.fillMaxWidth()
            .height(56.dp)
            .clip(shape)
            .background(palette.card)
            .border(BorderStroke(1.dp, palette.cardBorder), shape)
            .padding(start = 18.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.weight(1f)) {
            if (draft.isEmpty()) {
                Text(
                    "Pregúntame algo…",
                    color = palette.faint,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = draft,
                onValueChange = onDraft,
                singleLine = true,
                textStyle = TextStyle(color = palette.strong, fontSize = 12.sp),
                cursorBrush = SolidColor(palette.accent),
                modifier =
                    Modifier.fillMaxWidth().semantics {
                        contentDescription = "Mensaje para el consultor"
                    },
            )
        }
        DesktopIconCircle(
            description = "Hablar con el consultor",
            onClick = onListen,
            size = 40.dp,
        ) {
            DeskIcon(DeskIconKind.MIC, Modifier.size(17.dp), palette.muted)
        }
        DesktopIconCircle(
            description = "Enviar consulta",
            onClick = if (ready) onSend else null,
            size = 40.dp,
            background = if (ready) palette.accent else palette.track,
            enabled = ready,
        ) {
            DeskIcon(
                DeskIconKind.SEND,
                Modifier.size(17.dp),
                if (ready) palette.onAccent else palette.faint,
            )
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
