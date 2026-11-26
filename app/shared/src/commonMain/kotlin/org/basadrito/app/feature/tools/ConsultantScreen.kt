package org.basadrito.app.feature.tools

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.basadrito.app.designsystem.*
import org.basadrito.app.domain.academic.AcademicFeed
import org.basadrito.app.domain.academic.CourseGradeDetail
import org.basadrito.app.domain.courses.CourseSummary
import org.basadrito.app.feature.dashboard.courseDisplayName
import org.basadrito.app.feature.dashboard.decimalText
import org.basadrito.app.feature.dashboard.globalAttendance
import org.basadrito.app.feature.dashboard.weightedAverage
import org.basadrito.app.feature.dashboard.wholeText
import kotlin.time.Instant

/**
 * "Consultor UNJBG". No hay backend conversacional: el asistente
 * responde con plantillas sobre los datos reales de la cuenta y marca cada
 * respuesta como información local de Basadrito.
 */

private data class ConsultantSource(val title: String, val detail: String)

private data class ChatMessage(
    val id: Int,
    val fromUser: Boolean,
    val text: String,
    val source: ConsultantSource? = null,
)

private data class ConsultantReply(val text: String, val source: ConsultantSource)

private const val LOCAL_SOURCE = "Información local de Basadrito"

private fun localSource(title: String) = ConsultantSource(title, LOCAL_SOURCE)

private fun greetingMessage() = ChatMessage(
    id = 0,
    fromUser = false,
    text = "Hola, soy el consultor de Basadrito. Puedo responderte con la información de tu cuenta: " +
        "horario, promedio, asistencia, créditos y tareas pendientes.",
    source = localSource("Basadrito › Consultor"),
)

@Composable
internal fun ConsultantScreen(
    courses: List<CourseSummary>,
    academic: AcademicFeed,
    grades: Result<List<CourseGradeDetail>>?,
    now: Instant,
    onBack: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    var draft by rememberSaveable { mutableStateOf("") }
    var sentToday by rememberSaveable { mutableStateOf(0) }
    var messages by remember { mutableStateOf(listOf(greetingMessage())) }
    var history by remember { mutableStateOf(emptyList<String>()) }
    val listState = rememberLazyListState()

    fun send(raw: String) {
        val question = raw.trim()
        if (question.isEmpty()) return
        val reply = consultantReply(question, courses, academic, grades, now)
        val base = messages.size
        messages = messages +
            ChatMessage(base, true, question) +
            ChatMessage(base + 1, false, reply.text, reply.source)
        history = (listOf(question) + history).take(12)
        sentToday += 1
        draft = ""
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    Column(Modifier.fillMaxSize()) {
        if (!LocalShellBackAvailable.current) {
            DesktopOutlinePill(
                label = "Más herramientas",
                onClick = onBack,
                leading = { DeskIcon(DeskIconKind.ARROW_LEFT, Modifier.size(13.dp), palette.muted) },
            )
            Spacer(Modifier.height(10.dp))
        }
        DesktopPageHeader(
            title = "Consultor UNJBG",
            subtitle = "Resuelve tus dudas con los datos de tu cuenta.",
            actions = { MetricsCard(sentToday) },
        )
        Spacer(Modifier.height(16.dp))
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            ChatPanel(
                modifier = Modifier.weight(2.05f).fillMaxHeight(),
                messages = messages,
                listState = listState,
                draft = draft,
                onDraft = { draft = it },
                onSend = { send(draft) },
                onAsk = { send(it) },
                onReset = {
                    messages = listOf(greetingMessage())
                    draft = ""
                },
            )
            Column(
                Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                FaqCard(onFill = { draft = it })
                SourcesCard()
                HistoryCard(history)
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun MetricsCard(questionCount: Int) {
    val palette = LocalGlassPalette.current
    DesktopCard(
        modifier = Modifier.width(470.dp),
        radius = 22.dp,
        padding = 18.dp,
        color = palette.panel,
        borderColor = palette.panelBorder,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DesktopStat(questionCount.toString(), "Consultas en la sesión", modifier = Modifier.weight(1f))
            MetricDivider()
            DesktopStat("100 %", "Información local", modifier = Modifier.weight(1f))
            MetricDivider()
            DesktopStat("24/7", "Disponible", modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun MetricDivider() {
    Box(Modifier.width(1.dp).height(44.dp).background(LocalGlassPalette.current.cardBorder))
}

@Composable
private fun ChatPanel(
    modifier: Modifier,
    messages: List<ChatMessage>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    draft: String,
    onDraft: (String) -> Unit,
    onSend: () -> Unit,
    onAsk: (String) -> Unit,
    onReset: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    DesktopPanel(modifier = modifier, radius = 28.dp, padding = 22.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                    .background(palette.info.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) { DeskIcon(DeskIconKind.CHAT, Modifier.size(21.dp), palette.info) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Consultor Basadrito", color = palette.strong, fontSize = 15.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF2FB98B)))
                    Text("En línea · información de tu cuenta", color = palette.faint, fontSize = 11.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            DesktopOutlinePill(
                label = "Nueva consulta",
                onClick = onReset,
                leading = { DeskIcon(DeskIconKind.PLUS, Modifier.size(14.dp), palette.muted) },
            )
        }
        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = palette.cardBorder)
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(messages, key = { it.id }) { message -> MessageBubble(message) }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            listOf(
                "¿Dónde veo mi horario?",
                "¿Cuál es mi promedio?",
                "¿Cuántas tareas tengo pendientes?",
            ).forEach { suggestion ->
                DesktopPill(
                    suggestion,
                    height = 30.dp,
                    onClick = { onAsk(suggestion) },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        ChatComposer(draft, onDraft, onSend)
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    val palette = LocalGlassPalette.current
    if (message.fromUser) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Box(
                Modifier.widthIn(max = 520.dp).clip(RoundedCornerShape(16.dp))
                    .background(palette.accentSoft)
                    .border(BorderStroke(1.dp, palette.accent.copy(alpha = 0.18f)), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(message.text, color = palette.strong, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
        return
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Box(
            Modifier.size(30.dp).clip(CircleShape).background(palette.info.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) { DeskIcon(DeskIconKind.CHAT, Modifier.size(14.dp), palette.info) }
        Column(
            Modifier.widthIn(max = 560.dp).clip(RoundedCornerShape(16.dp)).background(palette.card)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Text(message.text, color = palette.strong, fontSize = 12.sp, lineHeight = 18.sp)
            message.source?.let { source ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.panel)
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DeskIcon(DeskIconKind.CHECK_CIRCLE, Modifier.size(15.dp), palette.info)
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(source.title, color = palette.strong, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(source.detail, color = palette.faint, fontSize = 9.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatComposer(value: String, onValue: (String) -> Unit, onSend: () -> Unit) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().height(56.dp).clip(shape).background(palette.card)
            .border(BorderStroke(1.dp, palette.cardBorder), shape)
            .padding(start = 18.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text("Escribe tu duda sobre la universidad…", color = palette.faint, fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                value = value,
                onValueChange = onValue,
                singleLine = true,
                textStyle = TextStyle(color = palette.strong, fontSize = 12.sp),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier.fillMaxWidth()
                    .semantics { contentDescription = "Mensaje para el consultor" },
            )
        }
        DesktopIconCircle(
            description = "Enviar consulta",
            onClick = if (value.isNotBlank()) onSend else null,
            size = 40.dp,
            background = if (value.isNotBlank()) palette.strong else palette.track,
            enabled = value.isNotBlank(),
        ) {
            DeskIcon(DeskIconKind.SEND, Modifier.size(17.dp),
                if (value.isNotBlank()) palette.base else palette.faint)
        }
    }
}

@Composable
private fun FaqCard(onFill: (String) -> Unit) {
    val palette = LocalGlassPalette.current
    SideCard {
        Text("Preguntas frecuentes", color = palette.strong, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        listOf(
            "¿Cómo justifico una inasistencia?",
            "¿Dónde pido mi constancia de estudios?",
            "¿Cuándo son las matrículas?",
            "¿Qué créditos me faltan para egresar?",
        ).forEach { question ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .clickable { onFill(question) }
                    .semantics { contentDescription = "$question. Rellenar el mensaje." }
                    .padding(horizontal = 6.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(question, Modifier.weight(1f), color = palette.muted, fontSize = 11.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                DeskIcon(DeskIconKind.CHEVRON_RIGHT, Modifier.size(13.dp), palette.faint)
            }
        }
    }
}

@Composable
private fun SourcesCard() {
    val palette = LocalGlassPalette.current
    SideCard {
        Text("Fuentes oficiales", color = palette.strong, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        listOf(
            "Intranet UNJBG", "Moodle UNJBG", "Reglamento académico",
            "Calendario académico", "Mesa de partes",
        ).chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { source ->
                    Row(
                        Modifier.weight(1f).height(30.dp).clip(RoundedCornerShape(50))
                            .background(palette.card)
                            .border(BorderStroke(1.dp, palette.cardBorder), RoundedCornerShape(50))
                            .padding(horizontal = 10.dp)
                            .semantics { contentDescription = "$source. Se habilitará cuando exista la fuente." },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DeskIcon(DeskIconKind.CHECK_CIRCLE, Modifier.size(12.dp), palette.faint)
                        Text(source, color = palette.faint, fontSize = 9.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(7.dp))
        }
        Text(
            "Se habilitarán cuando la app tenga acceso a estas fuentes oficiales.",
            color = palette.faint, fontSize = 10.sp, lineHeight = 14.sp,
        )
    }
}

@Composable
private fun HistoryCard(history: List<String>) {
    val palette = LocalGlassPalette.current
    SideCard {
        Text("Historial reciente", color = palette.strong, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        if (history.isEmpty()) {
            DesktopEmpty("Todavía no has hecho consultas en esta sesión.")
        } else {
            history.take(3).forEach { question ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DeskIcon(DeskIconKind.CLOCK, Modifier.size(14.dp), palette.faint)
                    Text(question, Modifier.weight(1f), color = palette.muted, fontSize = 11.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Hoy", color = palette.faint, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun SideCard(content: @Composable ColumnScope.() -> Unit) {
    val palette = LocalGlassPalette.current
    DesktopCard(
        modifier = Modifier.fillMaxWidth(),
        radius = 24.dp,
        padding = 20.dp,
        color = palette.panel,
        borderColor = palette.panelBorder,
        content = content,
    )
}

/* --------------------------------------------------------- asistente local */

private fun normalize(text: String): String = text.lowercase().trim()
    .replace('á', 'a').replace('é', 'e').replace('í', 'i')
    .replace('ó', 'o').replace('ú', 'u').replace('ü', 'u')

private fun consultantReply(
    question: String,
    courses: List<CourseSummary>,
    academic: AcademicFeed,
    grades: Result<List<CourseGradeDetail>>?,
    now: Instant,
): ConsultantReply {
    val q = normalize(question)
    fun answer(body: String, source: String) = ConsultantReply(body, localSource(source))
    fun asks(vararg needles: String) = needles.any { it in q }

    return when {
        asks("justific", "constancia", "matricul") -> answer(
            when {
                "justific" in q -> "No tengo ese dato. La justificación de inasistencias depende del " +
                    "reglamento académico de la UNJBG y ese documento todavía no está vinculado a Basadrito."
                "constancia" in q -> "No tengo ese dato. La constancia de estudios se gestiona en los " +
                    "canales oficiales de la universidad; la app aún no se conecta a mesa de partes."
                else -> "No tengo ese dato. Las fechas de matrícula pertenecen al calendario académico " +
                    "oficial y todavía no están integradas en Basadrito."
            },
            "Basadrito › Trámites",
        )

        asks("horario", "aula", "clase", "laboratorio") &&
            !asks("asistencia", "falta", "credito", "promedio", "tarea") -> {
            val rows = academic.snapshot.classes
            val next = if (rows == null) null else nextEnrolledClass(courses, rows, now)
            when {
                rows == null -> answer(
                    "El horario de Intranet no está disponible en este momento. Cuando se sincronice " +
                        "podrás consultar aquí tu próxima clase, su aula y su docente.",
                    "Cursos › Horario",
                )
                next == null -> answer(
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
                grades == null -> answer(
                    "Tus notas todavía no se han consultado. Abre Cursos › Promedios para cargarlas.",
                    "Cursos › Promedios",
                )
                loaded == null -> answer(
                    "No se pudieron cargar tus calificaciones en este momento. La información local " +
                        "se conserva, pero el promedio no está disponible.",
                    "Cursos › Promedios",
                )
                else -> {
                    val average = weightedAverage(loaded)
                    if (average.value == null) answer(
                        "Aún no hay calificaciones finales registradas para este período, así que no " +
                            "puedo calcular tu promedio ponderado.",
                        "Cursos › Promedios",
                    )
                    else answer(
                        "Tu promedio ponderado es ${decimalText(average.value)} de 20, calculado con " +
                            "${average.gradedCourses} de ${average.totalCourses} cursos con nota final.",
                        "Cursos › Promedios",
                    )
                }
            }
        }

        asks("credito", "malla", "egresar") -> {
            val credits = academic.snapshot.credits
            if (credits == null) answer(
                "El avance curricular no está disponible en este momento, así que no puedo calcular " +
                    "cuántos créditos te faltan.",
                "Cursos › Progreso",
            )
            else answer(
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
                rows == null -> answer(
                    "La asistencia aún no está disponible. Abre Cursos › Asistencia para consultarla.",
                    "Cursos › Asistencia",
                )
                average == null -> answer(
                    "No hay porcentajes de asistencia registrados para este período.",
                    "Cursos › Asistencia",
                )
                else -> answer(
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
                tasks == null -> answer(
                    "Las tareas aún no están disponibles. Cuando Moodle sincronice podrás verlas aquí.",
                    "Cursos › Tareas",
                )
                pending.isNullOrEmpty() -> answer(
                    if (academic.tasksPartial || academic.hasUnknownTaskStatus || tasks.any { it.pending == null })
                        "No pude confirmar la lista completa de tareas, pero no encontré entregas pendientes confirmadas."
                    else "No tienes tareas pendientes registradas en este momento.",
                    "Cursos › Tareas",
                )
                else -> {
                    val shown = pending.take(3).joinToString("; ") { task ->
                        val course = courses.firstOrNull { it.id == task.courseId }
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

        else -> answer(
            "No tengo ese dato. Puedo ayudarte con tu horario, promedio, asistencia, créditos y tareas " +
                "pendientes desde la información local de Basadrito. Para trámites oficiales consulta los " +
                "canales de la UNJBG cuando estén vinculados.",
            "Basadrito › Límites de información",
        )
    }
}
