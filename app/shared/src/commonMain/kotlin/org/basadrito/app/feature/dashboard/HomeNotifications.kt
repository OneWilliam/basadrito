package org.basadrito.app.feature.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.time.Instant
import org.basadrito.app.designsystem.*
import org.basadrito.app.designsystem.HomeNotice
import org.basadrito.app.domain.academic.AcademicFeed
import org.basadrito.app.domain.academic.AcademicSection
import org.basadrito.app.domain.courses.CourseSummary

internal fun homeNotices(
    feed: AcademicFeed,
    courses: List<CourseSummary>,
    now: Instant,
): List<HomeNotice> {
    val tasks =
        feed.snapshot.tasks
            .orEmpty()
            .filter {
                it.pending == true &&
                    it.dueAtEpochSeconds?.let { due ->
                        due >= now.epochSeconds && due - now.epochSeconds <= 172800
                    } == true
            }
            .map {
                HomeNotice(
                    "task:${it.id}:${it.dueAtEpochSeconds}",
                    "Tarea vence ${deadlineText(it.dueAtEpochSeconds, now.epochSeconds).lowercase()}",
                    it.name +
                        " · " +
                        (courses
                            .firstOrNull { course -> course.id == it.courseId }
                            ?.let { course -> courseDisplayName(course.name) } ?: "Aula virtual"),
                    true,
                )
            }
    val classes = courses.mapNotNull { course ->
        nextClass(course, courses, feed.snapshot.classes, now)?.let { row ->
            civilClassInstant(row.startIso)?.let { start ->
                val seconds = start.epochSeconds - now.epochSeconds
                if (seconds !in 1..3600) null
                else
                    HomeNotice(
                        "class:${course.id}:${row.startIso}",
                        "Tu clase empieza en ${(seconds + 59) / 60} min",
                        "${courseDisplayName(course.name)} · ${row.startTime} – ${row.endTime} · ${row.detail}",
                        false,
                    )
            }
        }
    }
    val issues = buildList {
        if (feed.tasksPartial)
            add(
                HomeNotice(
                    "sync:tasks-partial",
                    "Algunas actividades no están disponibles",
                    "Se muestran las tareas accesibles; algunas guardadas podrían estar desactualizadas.",
                    false,
                )
            )
        if (feed.hasUnknownTaskStatus)
            add(
                HomeNotice(
                    "sync:task-status",
                    "No se pudo confirmar el estado de algunas tareas",
                    "Los pendientes pueden estar incompletos. Actualiza cuando haya conexión.",
                    false,
                )
            )
        (if (feed.tasksPartial) feed.failedSections - AcademicSection.TASKS
            else feed.failedSections)
            .forEach { section ->
                val name =
                    when (section) {
                        AcademicSection.CREDITS -> "créditos"
                        AcademicSection.SCHEDULE -> "horario"
                        AcademicSection.ATTENDANCE -> "asistencia"
                        AcademicSection.TEACHERS -> "docentes"
                        AcademicSection.TASKS -> "tareas"
                    }
                add(
                    HomeNotice(
                        "sync:academic:$section",
                        "No se pudo actualizar $name",
                        "Se conserva la información disponible.",
                        false,
                    )
                )
            }
        if (feed.storageFailed)
            add(
                HomeNotice(
                    "sync:academic-storage",
                    "No se pudo actualizar la copia sin conexión",
                    "Parte de los datos no pudo leerse o guardarse.",
                    false,
                )
            )
    }
    return examNotices(courses, now) + issues + classes + tasks
}

/**
 * Panel de notificaciones del diseño 03.1. En escritorio es una tarjeta flotante anclada bajo la
 * pastilla de perfil; en compacto se centra. Las notificaciones solo provienen de [notices]: no se
 * inventan fechas ni horas.
 */
@Composable
internal fun HomeNotifications(
    notices: List<HomeNotice>,
    read: List<String>,
    onRead: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf("Todas") }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val dark = LocalDarkAppearance.current
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 840.dp
            val scrimInteraction = remember { MutableInteractionSource() }
            Box(
                Modifier.fillMaxSize()
                    .background(
                        Color.Black.copy(
                            alpha =
                                if (wide) (if (dark) 0.42f else 0.14f)
                                else (if (dark) 0.55f else 0.32f)
                        )
                    )
                    .clickable(
                        interactionSource = scrimInteraction,
                        indication = null,
                        onClickLabel = "Cerrar notificaciones",
                    ) {
                        onDismiss()
                    }
            )
            if (wide) {
                val topInset = LocalWindowCaptionHeight.current + 83.dp
                val available = maxHeight - topInset - 24.dp
                NotificationsPanel(
                    notices = notices,
                    read = read,
                    filter = filter,
                    onFilter = { filter = it },
                    onRead = onRead,
                    onDismiss = onDismiss,
                    compact = false,
                    modifier =
                        Modifier.align(Alignment.TopEnd)
                            .padding(top = topInset, end = 26.dp)
                            .width(460.dp)
                            .height(
                                if (available < 640.dp) available.coerceAtLeast(360.dp) else 640.dp
                            ),
                )
            } else {
                NotificationsPanel(
                    notices = notices,
                    read = read,
                    filter = filter,
                    onFilter = { filter = it },
                    onRead = onRead,
                    onDismiss = onDismiss,
                    compact = true,
                    modifier =
                        Modifier.align(Alignment.Center)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 24.dp)
                            .heightIn(max = 660.dp),
                )
            }
        }
    }
}

private enum class NoticeKind {
    CLASS,
    TASK,
    ATTENDANCE,
    EVENT,
}

private fun noticeKind(notice: HomeNotice): NoticeKind =
    when {
        notice.id.startsWith("class:") -> NoticeKind.CLASS
        notice.id.startsWith("task:") -> NoticeKind.TASK
        notice.title.contains("asisten", ignoreCase = true) ||
            notice.title.contains("límite", ignoreCase = true) -> NoticeKind.ATTENDANCE
        else -> NoticeKind.EVENT
    }

private fun NoticeKind.icon(): DeskIconKind =
    when (this) {
        NoticeKind.CLASS -> DeskIconKind.CLOCK
        NoticeKind.TASK -> DeskIconKind.FILE_TEXT
        NoticeKind.ATTENDANCE -> DeskIconKind.ALERT
        NoticeKind.EVENT -> DeskIconKind.CALENDAR
    }

@Composable
private fun NotificationsPanel(
    notices: List<HomeNotice>,
    read: List<String>,
    filter: String,
    onFilter: (String) -> Unit,
    onRead: (List<String>) -> Unit,
    onDismiss: () -> Unit,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    val dark = LocalDarkAppearance.current
    val shape = RoundedCornerShape(24.dp)
    val surface = if (dark) palette.panel else Color.White.copy(alpha = 0.88f)
    val unread = notices.count { it.id !in read }
    val shown = notices.filter { filter == "Todas" || (filter == "Tareas") == it.task }
    val today = shown.filter { it.id.startsWith("class:") || it.id.startsWith("task:") }
    val recent = shown.filterNot { it.id.startsWith("class:") || it.id.startsWith("task:") }
    fun markAllRead() = onRead((read + notices.map { it.id }).distinct())

    Column(
        modifier
            .pointerInput(Unit) { detectTapGestures {} }
            .shadow(24.dp, shape, clip = false)
            .clip(shape)
            .background(surface)
            .border(BorderStroke(1.dp, palette.panelBorder), shape)
            .padding(
                horizontal = if (compact) 18.dp else 24.dp,
                vertical = if (compact) 18.dp else 24.dp,
            )
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Notificaciones",
                Modifier.weight(1f),
                color = palette.strong,
                fontSize = if (compact) 22.sp else 24.sp,
                lineHeight = if (compact) 28.sp else 30.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            DesktopIconCircle(
                description = "Cerrar notificaciones",
                onClick = onDismiss,
                size = 38.dp,
                background = palette.card,
            ) {
                DeskIcon(DeskIconKind.CLOSE, Modifier.size(17.dp), palette.strong)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$unread sin leer",
                Modifier.weight(1f),
                color = palette.muted,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
            val markAllInteraction = remember { MutableInteractionSource() }
            Row(
                Modifier.clip(RoundedCornerShape(50))
                    .clickable(
                        interactionSource = markAllInteraction,
                        indication = null,
                        enabled = unread > 0,
                        role = Role.Button,
                        onClickLabel = "Marcar todas como leídas",
                    ) {
                        markAllRead()
                    }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DeskIcon(
                    DeskIconKind.CHECK_CIRCLE,
                    Modifier.size(14.dp),
                    if (unread > 0) palette.indigo else palette.faint,
                )
                Text(
                    "Marcar todas como leídas",
                    color = if (unread > 0) palette.indigo else palette.faint,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.clip(RoundedCornerShape(50))
                .background(palette.card)
                .border(BorderStroke(1.dp, palette.cardBorder), RoundedCornerShape(50))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            listOf("Todas", "Tareas", "Avisos").forEach { name ->
                val selected = filter == name
                Row(
                    Modifier.height(32.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) palette.pill else Color.Transparent)
                        .then(
                            if (selected)
                                Modifier.border(
                                    BorderStroke(1.dp, palette.cardBorder),
                                    RoundedCornerShape(50),
                                )
                            else Modifier
                        )
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = { onFilter(name) },
                        )
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        name,
                        color = if (selected) palette.strong else palette.muted,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                    )
                    if (name == "Todas" && unread > 0) {
                        Text(
                            "$unread",
                            color = if (selected) palette.strong else palette.muted,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Column(
            Modifier.weight(1f, fill = !compact)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (shown.isEmpty()) {
                Text(
                    "No hay notificaciones disponibles.",
                    color = palette.muted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }
            if (today.isNotEmpty()) {
                GroupHeader("Hoy (${today.size})")
                today.forEach { notice ->
                    NoticeRow(notice, notice.id !in read) { onRead((read + notice.id).distinct()) }
                }
            }
            if (recent.isNotEmpty()) {
                if (today.isNotEmpty()) Spacer(Modifier.height(8.dp))
                GroupHeader("Avisos recientes (${recent.size})")
                recent.forEach { notice ->
                    NoticeRow(notice, notice.id !in read) { onRead((read + notice.id).distinct()) }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            Modifier.align(Alignment.CenterHorizontally)
                .clip(RoundedCornerShape(50))
                .clickable(role = Role.Button, onClickLabel = "Cerrar notificaciones") {
                    markAllRead()
                    onDismiss()
                }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                "Ver todas las notificaciones",
                color = palette.indigo,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            DeskIcon(DeskIconKind.CHEVRON_RIGHT, Modifier.size(14.dp), palette.indigo)
        }
    }
}

@Composable
private fun GroupHeader(text: String) {
    Text(
        text,
        color = LocalGlassPalette.current.strong,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
    )
}

@Composable
private fun NoticeRow(notice: HomeNotice, unread: Boolean, onRead: () -> Unit) {
    val palette = LocalGlassPalette.current
    val dark = LocalDarkAppearance.current
    val kind = noticeKind(notice)
    val tint =
        when (kind) {
            NoticeKind.CLASS -> palette.indigo
            NoticeKind.TASK -> palette.accent
            NoticeKind.ATTENDANCE -> palette.warning
            NoticeKind.EVENT -> palette.info
        }
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(
                if (unread) palette.indigo.copy(alpha = if (dark) 0.20f else 0.08f)
                else palette.card
            )
            .border(
                BorderStroke(
                    1.dp,
                    if (unread) palette.indigo.copy(alpha = 0.18f) else palette.cardBorder,
                ),
                shape,
            )
            .clickable(
                role = Role.Button,
                onClickLabel = if (unread) "Marcar como leída" else "Notificación leída",
                onClick = onRead,
            )
            .semantics {
                contentDescription =
                    "${notice.title}. ${notice.detail}. ${if (unread) "Sin leer" else "Leída"}"
            }
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier.size(42.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = if (dark) 0.22f else 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            DeskIcon(kind.icon(), Modifier.size(20.dp), tint)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                notice.title,
                color = palette.strong,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                notice.detail,
                color = palette.muted,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (unread) {
            Box(
                Modifier.padding(top = 4.dp).size(9.dp).clip(CircleShape).background(palette.indigo)
            )
        }
    }
}
