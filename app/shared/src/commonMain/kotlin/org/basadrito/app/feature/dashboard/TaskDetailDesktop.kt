package org.basadrito.app.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.Clock
import org.basadrito.app.designsystem.*
import org.basadrito.app.domain.academic.AcademicTask
import org.basadrito.app.domain.academic.AssignmentSubmissionDetail
import org.basadrito.app.domain.academic.AssignmentSubmissionFile
import org.basadrito.app.domain.academic.SubmissionState
import org.basadrito.app.domain.academic.TaskAttachment
import org.basadrito.app.domain.courses.CourseSummary

private const val MAX_APP_UPLOAD_MB = 20

/**
 * Pantalla de tarea de escritorio: enunciado y adjuntos del docente, entrega actual, borrador y
 * confirmación explícita para calificación. Solo muestra datos de Moodle; lo que el proveedor no
 * publica queda como estado vacío explícito.
 */
@Composable
internal fun TaskDetailDesktop(
    course: CourseSummary,
    task: AcademicTask,
    ui: TaskDetailUiState,
    canSelectFile: Boolean,
    canDownload: Boolean,
    downloadingFile: String?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelectFile: () -> Unit,
    onSaveDraft: () -> Unit,
    onReplaceFile: () -> Unit,
    onRequestSubmit: () -> Unit,
    onDismissConfirm: () -> Unit,
    onConfirmSubmit: () -> Unit,
    onDownloadAttachment: (TaskAttachment) -> Unit,
    onDownloadSubmissionFile: (AssignmentSubmissionFile) -> Unit,
) {
    val palette = LocalGlassPalette.current
    val scroll = rememberScrollState()
    val now = remember(task.id) { Clock.System.now().epochSeconds }
    val detail = ui.detail
    val state = detail?.state ?: task.submission
    val graded = detail?.graded ?: (task.graded == true)
    val description = detail?.description ?: task.description
    val attachments = detail?.attachments ?: task.attachments
    val status = taskStatus(state, graded, palette)
    val due = task.dueAtEpochSeconds

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxWidth < 840.dp
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = 1280.dp)
                    .fillMaxWidth()
                    .padding(horizontal = if (compact) 16.dp else 0.dp)
                    .padding(
                        top = if (compact) 16.dp else 0.dp,
                        bottom = if (compact) 124.dp else 32.dp,
                    )
            ) {
                DesktopOutlinePill(
                    "Volver al curso",
                    onClick = onBack,
                    leading = {
                        DeskIcon(
                            DeskIconKind.ARROW_LEFT,
                            Modifier.size(14.dp),
                            color = palette.strong,
                        )
                    },
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    courseDisplayName(course.name),
                    color = palette.muted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    task.name,
                    color = palette.strong,
                    fontSize = if (compact) 22.sp else 28.sp,
                    lineHeight = if (compact) 28.sp else 34.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DesktopPill(
                        label = due?.let { "Vence ${dueDateLine(it)}" } ?: "Sin fecha de entrega",
                        height = 28.dp,
                        leading = {
                            DeskIcon(
                                DeskIconKind.CALENDAR,
                                Modifier.size(13.dp),
                                color =
                                    if (due != null && due < now) palette.warning
                                    else palette.muted,
                            )
                        },
                    )
                    DesktopBadge(status.label, color = status.color)
                    detail?.grade?.let { DesktopBadge("Nota $it", color = ApprovedGreen) }
                    due?.let {
                        DesktopBadge(
                            deadlineChip(it, now),
                            color = if (it < now) palette.warning else CautionAmber,
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))

                if (ui.loadError != null) {
                    LoadFailureCard(ui.loadError, onRetry)
                    Spacer(Modifier.height(16.dp))
                }

                FlowRow(
                    Modifier.fillMaxWidth(),
                    maxItemsInEachRow = if (compact) 1 else 2,
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(
                        if (compact) Modifier.fillMaxWidth() else Modifier.weight(840f),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        StatementCard(
                            description,
                            ui.loading && detail == null,
                            attachments.isNotEmpty(),
                        )
                        AttachmentsCard(
                            attachments,
                            ui.loading && detail == null,
                            canDownload,
                            onDownloadAttachment,
                        )
                    }
                    Column(
                        if (compact) Modifier.fillMaxWidth() else Modifier.weight(419f),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        SubmissionCard(
                            ui,
                            detail,
                            status,
                            canSelectFile,
                            canDownload,
                            downloadingFile,
                            onRetry,
                            onSelectFile,
                            onSaveDraft,
                            onReplaceFile,
                            onRequestSubmit,
                            onDownloadSubmissionFile,
                        )
                    }
                }
            }
        }
    }

    if (ui.confirming)
        SubmitConfirmationDialog(task, detail, ui.submitting, onDismissConfirm, onConfirmSubmit)
}

private data class TaskStatus(val label: String, val color: Color)

private fun taskStatus(state: SubmissionState, graded: Boolean, palette: GlassPalette): TaskStatus =
    when {
        graded -> TaskStatus("Calificada", ApprovedGreen)
        state == SubmissionState.SUBMITTED -> TaskStatus("Entregada", palette.indigo)
        state == SubmissionState.DRAFT -> TaskStatus("Borrador guardado", CautionAmber)
        state == SubmissionState.NEW || state == SubmissionState.REOPENED ->
            TaskStatus("Pendiente", palette.muted)
        else -> TaskStatus("Estado no disponible", palette.faint)
    }

@Composable
private fun LoadFailureCard(message: String, onRetry: () -> Unit) {
    val palette = LocalGlassPalette.current
    DesktopCard(Modifier.fillMaxWidth(), color = palette.warningSoft) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconTile(DeskIconKind.ALERT, palette.warning, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    "No se pudo consultar la tarea",
                    color = palette.strong,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(message, color = palette.muted, fontSize = 11.sp, lineHeight = 16.sp)
            }
            Spacer(Modifier.width(12.dp))
            DesktopSolidPill("Reintentar", onClick = onRetry)
        }
    }
}

@Composable
private fun StatementCard(description: String, loading: Boolean, hasAttachments: Boolean = false) {
    val palette = LocalGlassPalette.current
    DesktopPanel(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DesktopSectionTitle("Enunciado")
            Spacer(Modifier.weight(1f))
            DesktopBadge("Moodle", color = palette.faint)
        }
        Spacer(Modifier.height(14.dp))
        when {
            description.isNotBlank() ->
                Text(description, color = palette.muted, fontSize = 13.sp, lineHeight = 20.sp)
            loading -> LoadingLines()
            hasAttachments ->
                DesktopEmpty(
                    "El docente no escribió una descripción; revisa los adjuntos de esta tarea."
                )
            else -> DesktopEmpty("La tarea no publica un enunciado en Moodle.")
        }
    }
}

@Composable
private fun AttachmentsCard(
    attachments: List<TaskAttachment>,
    loading: Boolean,
    canDownload: Boolean,
    onDownload: (TaskAttachment) -> Unit,
) {
    val palette = LocalGlassPalette.current
    DesktopCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DesktopSectionTitle("Adjuntos del docente")
            Spacer(Modifier.weight(1f))
            if (attachments.isNotEmpty()) {
                DesktopBadge(
                    countLabel(attachments.size, "adjunto", "adjuntos"),
                    color = palette.muted,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        when {
            attachments.isNotEmpty() ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    attachments.forEach { attachment ->
                        TaskAttachmentRow(attachment, canDownload) { onDownload(attachment) }
                    }
                }
            loading -> LoadingRows(1)
            else -> DesktopEmpty("El enunciado no tiene adjuntos.")
        }
    }
}

@Composable
private fun TaskAttachmentRow(
    attachment: TaskAttachment,
    canDownload: Boolean,
    onDownload: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val kind = fileIconKind(attachment.name, attachment.mimeType) ?: DeskIconKind.FILE_TEXT
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.track.copy(alpha = 0.14f))
            .padding(start = 10.dp, top = 7.dp, end = 6.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DeskIcon(
            kind,
            Modifier.size(15.dp),
            color = moduleTint(kind, palette),
            description = iconDescription(kind),
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                attachment.name,
                color = palette.strong,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                fileLine(attachment.name, attachment.mimeType, attachment.sizeBytes),
                color = palette.faint,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DownloadFileAction(attachment.name, canDownload, false, onDownload)
    }
}

@Composable
private fun DownloadFileAction(
    name: String,
    canDownload: Boolean,
    downloading: Boolean,
    onDownload: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val label = "Descargar $name"
    if (downloading) {
        Row(
            Modifier.semantics { contentDescription = "$label, descargando" }
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(
                Modifier.size(12.dp),
                color = palette.accent,
                strokeWidth = 2.dp,
            )
            Spacer(Modifier.width(5.dp))
            Text(
                "Descargando…",
                color = palette.accent,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    } else if (canDownload) {
        Row(
            Modifier.clip(RoundedCornerShape(50))
                .clickable(role = Role.Button, onClickLabel = label, onClick = onDownload)
                .semantics { contentDescription = label }
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DeskIcon(DeskIconKind.DOWNLOAD, Modifier.size(13.dp), color = palette.accent)
            Spacer(Modifier.width(4.dp))
            Text(
                "Descargar",
                color = palette.accent,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    } else {
        Row(
            Modifier.semantics { contentDescription = "$label, descarga no disponible" }
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DeskIcon(DeskIconKind.DOWNLOAD, Modifier.size(13.dp), color = palette.faint)
            Spacer(Modifier.width(4.dp))
            Text("No disponible", color = palette.faint, fontSize = 10.sp)
        }
    }
}

@Composable
private fun SubmissionCard(
    ui: TaskDetailUiState,
    detail: AssignmentSubmissionDetail?,
    status: TaskStatus,
    canSelectFile: Boolean,
    canDownload: Boolean,
    downloadingFile: String?,
    onRetry: () -> Unit,
    onSelectFile: () -> Unit,
    onSaveDraft: () -> Unit,
    onReplaceFile: () -> Unit,
    onRequestSubmit: () -> Unit,
    onDownloadFile: (AssignmentSubmissionFile) -> Unit,
) {
    val palette = LocalGlassPalette.current
    DesktopCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DesktopSectionTitle("Tu entrega")
            Spacer(Modifier.weight(1f))
            DesktopBadge(status.label, color = status.color)
        }
        Spacer(Modifier.height(12.dp))
        when {
            detail == null && ui.loading -> LoadingRows(1)
            detail == null ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DesktopEmpty("No se pudo consultar tu entrega.")
                    DesktopOutlinePill("Reintentar", onClick = onRetry)
                }
            else ->
                SubmissionBody(
                    ui,
                    detail,
                    canSelectFile,
                    canDownload,
                    downloadingFile,
                    onSelectFile,
                    onSaveDraft,
                    onReplaceFile,
                    onRequestSubmit,
                    onDownloadFile,
                )
        }
        if (ui.actionError != null) {
            Spacer(Modifier.height(10.dp))
            Text(ui.actionError, color = palette.warning, fontSize = 11.sp, lineHeight = 16.sp)
        }
        if (ui.success != null) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                DeskIcon(DeskIconKind.CHECK_CIRCLE, Modifier.size(14.dp), color = ApprovedGreen)
                Spacer(Modifier.width(6.dp))
                Text(ui.success, color = ApprovedGreen, fontSize = 11.sp, lineHeight = 16.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Los archivos y el estado se leen de Moodle: la app no supone una entrega que el aula no registre.",
            color = palette.faint,
            fontSize = 10.sp,
            lineHeight = 14.sp,
        )
    }
}

/**
 * Cuerpo de "Tu entrega". Los archivos guardados siempre se pueden abrir o descargar; las acciones
 * de envío dependen del estado real de Moodle: pendiente permite preparar el borrador, borrador
 * permite confirmarlo y, solo si Moodle lo autoriza, reemplazar el archivo; reabierta permite
 * editar; enviada o calificada solo se consulta.
 */
@Composable
private fun SubmissionBody(
    ui: TaskDetailUiState,
    detail: AssignmentSubmissionDetail,
    canSelectFile: Boolean,
    canDownload: Boolean,
    downloadingFile: String?,
    onSelectFile: () -> Unit,
    onSaveDraft: () -> Unit,
    onReplaceFile: () -> Unit,
    onRequestSubmit: () -> Unit,
    onDownloadFile: (AssignmentSubmissionFile) -> Unit,
) {
    DesktopLabel("Archivos en Moodle")
    Spacer(Modifier.height(6.dp))
    if (detail.files.isEmpty()) {
        DesktopEmpty("Aún no hay archivos guardados en esta entrega.")
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            detail.files.forEach { file ->
                SubmissionFileRow(file, canDownload, downloadingFile == file.name) {
                    onDownloadFile(file)
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    DesktopDivider()
    Spacer(Modifier.height(12.dp))

    when {
        detail.graded ->
            SubmissionNote(
                "Entrega calificada",
                detail.submitExplanation
                    ?: "La entrega ya se calificó; aquí solo puedes ver y descargar los archivos.",
            )
        // Sin borradores la entrega nace "enviada", pero Moodle aún permite reemplazarla
        // mientras canedit siga en true (antes de la fecha límite).
        detail.state == SubmissionState.SUBMITTED && detail.canReplaceFile ->
            EditableFileSection(ui, detail, canSelectFile, onSelectFile, onReplaceFile)
        detail.state == SubmissionState.SUBMITTED ->
            SubmissionNote(
                "Entrega cerrada",
                detail.submitExplanation
                    ?: "La entrega ya se envió a calificación; aquí solo puedes ver y descargar " +
                        "los archivos.",
            )
        detail.state == SubmissionState.NEW ->
            NewDraftSection(ui, detail, canSelectFile, onSelectFile, onSaveDraft)
        detail.state == SubmissionState.DRAFT || detail.state == SubmissionState.REOPENED -> {
            EditableFileSection(ui, detail, canSelectFile, onSelectFile, onReplaceFile)
            if (detail.state == SubmissionState.DRAFT) {
                Spacer(Modifier.height(12.dp))
                DesktopDivider()
                Spacer(Modifier.height(12.dp))
                SubmitSection(ui, detail, onRequestSubmit)
            }
        }
        else ->
            SubmissionNote(
                "Estado no disponible",
                "Moodle no informa un estado editable para esta entrega; aquí solo puedes ver y " +
                    "descargar los archivos.",
            )
    }
}

@Composable
private fun SubmissionNote(title: String, message: String) {
    val palette = LocalGlassPalette.current
    Text(title, color = palette.strong, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(6.dp))
    Text(message, color = palette.muted, fontSize = 11.sp, lineHeight = 16.sp)
}

@Composable
private fun NewDraftSection(
    ui: TaskDetailUiState,
    detail: AssignmentSubmissionDetail,
    canSelectFile: Boolean,
    onSelectFile: () -> Unit,
    onSaveDraft: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val busy = ui.busy
    Text(
        "Adjuntar archivo",
        color = palette.strong,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
    )
    Spacer(Modifier.height(6.dp))
    when {
        !canSelectFile ->
            Text(
                "La selección de archivos no está disponible en este equipo.",
                color = palette.muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        detail.policy.canStartFileDraft -> {
            Text(
                ui.pickedFile?.let { "Archivo listo: ${it.name}" }
                    ?: if (detail.policy.drafts)
                        "Selecciona el archivo que quieres guardar como borrador."
                    else "Selecciona el archivo que quieres adjuntar a la entrega.",
                color = palette.muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
            Spacer(Modifier.height(8.dp))
            DesktopOutlinePill(
                label = if (ui.pickedFile == null) "Seleccionar archivo" else "Cambiar archivo",
                onClick = onSelectFile,
                enabled = !busy,
                leading = {
                    DeskIcon(DeskIconKind.PLUS, Modifier.size(14.dp), color = palette.strong)
                },
            )
            Spacer(Modifier.height(8.dp))
            DesktopSolidPill(
                label =
                    when {
                        ui.savingDraft && detail.policy.drafts -> "Guardando borrador…"
                        ui.savingDraft -> "Enviando…"
                        detail.policy.drafts -> "Guardar borrador"
                        else -> "Adjuntar y enviar"
                    },
                onClick = onSaveDraft,
                enabled = ui.pickedFile != null && !busy,
                leading = {
                    if (ui.savingDraft)
                        CircularProgressIndicator(
                            Modifier.size(13.dp),
                            color = palette.base,
                            strokeWidth = 2.dp,
                        )
                    else DeskIcon(DeskIconKind.SAVE, Modifier.size(14.dp), color = palette.base)
                },
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (detail.policy.drafts) "Guardar como borrador no envía nada a calificación."
                else
                    "Esta tarea no usa borradores: Moodle registra la entrega al guardar. " +
                        "Se pedirá confirmación antes de enviarla.",
                color = if (detail.policy.drafts) palette.faint else palette.warning,
                fontSize = 10.sp,
                lineHeight = 14.sp,
            )
        }
        else ->
            Text(
                detail.policy.explanation
                    ?: "Moodle no permite preparar esta entrega desde la app.",
                color = palette.muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
    }
    Spacer(Modifier.height(6.dp))
    Text(
        uploadLimitLine(detail.policy.maxBytes),
        color = palette.faint,
        fontSize = 10.sp,
        lineHeight = 14.sp,
    )
}

/**
 * Reemplazo de los archivos de un borrador o de una entrega reabierta. Si Moodle no autoriza la
 * edición, la acción no se muestra y se explica el motivo informado por el proveedor.
 */
@Composable
private fun EditableFileSection(
    ui: TaskDetailUiState,
    detail: AssignmentSubmissionDetail,
    canSelectFile: Boolean,
    onSelectFile: () -> Unit,
    onReplaceFile: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val busy = ui.busy
    val reopened = detail.state == SubmissionState.REOPENED
    Text(
        if (reopened) "Editar entrega" else "Reemplazar archivo",
        color = palette.strong,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
    )
    Spacer(Modifier.height(6.dp))
    when {
        !detail.canReplaceFile ->
            Text(
                detail.policy.explanation
                    ?: "Moodle no permite cambiar los archivos de esta entrega.",
                color = palette.muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        !canSelectFile ->
            Text(
                "La selección de archivos no está disponible en este equipo.",
                color = palette.muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        else -> {
            Text(
                if (reopened)
                    "Moodle reabrió esta entrega y permite editarla. El archivo nuevo reemplaza " +
                        "a los archivos guardados."
                else
                    "Moodle permite editar este borrador. El archivo nuevo reemplaza a los " +
                        "archivos guardados.",
                color = palette.muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                ui.pickedFile?.let { "Archivo listo: ${it.name}" }
                    ?: "Selecciona el archivo que reemplazará la entrega.",
                color = palette.muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
            Spacer(Modifier.height(8.dp))
            DesktopOutlinePill(
                label = if (ui.pickedFile == null) "Seleccionar archivo" else "Cambiar archivo",
                onClick = onSelectFile,
                enabled = !busy,
                leading = {
                    DeskIcon(DeskIconKind.PLUS, Modifier.size(14.dp), color = palette.strong)
                },
            )
            Spacer(Modifier.height(8.dp))
            DesktopSolidPill(
                label = if (ui.savingDraft) "Guardando…" else "Reemplazar archivo",
                onClick = onReplaceFile,
                enabled = ui.pickedFile != null && !busy,
                leading = {
                    if (ui.savingDraft)
                        CircularProgressIndicator(
                            Modifier.size(13.dp),
                            color = palette.base,
                            strokeWidth = 2.dp,
                        )
                    else DeskIcon(DeskIconKind.SAVE, Modifier.size(14.dp), color = palette.base)
                },
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (detail.policy.drafts)
                    "Guardar el reemplazo no envía la entrega: sigue en borrador hasta que la confirmes."
                else "El reemplazo actualiza la entrega enviada; Moodle la registra al guardar.",
                color = palette.faint,
                fontSize = 10.sp,
                lineHeight = 14.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                uploadLimitLine(detail.policy.maxBytes),
                color = palette.faint,
                fontSize = 10.sp,
                lineHeight = 14.sp,
            )
        }
    }
}

@Composable
private fun SubmitSection(
    ui: TaskDetailUiState,
    detail: AssignmentSubmissionDetail,
    onRequestSubmit: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val busy = ui.busy
    Text(
        "Confirmar envío",
        color = palette.strong,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        detail.submitExplanation ?: "El borrador guardado se enviará para calificación.",
        color = palette.muted,
        fontSize = 11.sp,
        lineHeight = 16.sp,
    )
    if (detail.canSubmit) {
        Spacer(Modifier.height(8.dp))
        DesktopSolidPill(
            label = if (ui.submitting) "Enviando…" else "Confirmar envío",
            onClick = onRequestSubmit,
            enabled = !busy,
            leading = {
                if (ui.submitting)
                    CircularProgressIndicator(
                        Modifier.size(13.dp),
                        color = palette.base,
                        strokeWidth = 2.dp,
                    )
                else DeskIcon(DeskIconKind.SEND, Modifier.size(14.dp), color = palette.base)
            },
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "El envío para calificación no se puede deshacer desde la app.",
            color = palette.faint,
            fontSize = 10.sp,
            lineHeight = 14.sp,
        )
    }
}

/**
 * Archivo ya guardado en Moodle, con icono por tipo, tamaño informado y acción de abrirlo. La
 * acción solo aparece cuando Moodle publica una dirección y la plataforma puede guardar archivos.
 */
@Composable
private fun SubmissionFileRow(
    file: AssignmentSubmissionFile,
    canDownload: Boolean,
    downloading: Boolean,
    onDownload: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val kind = fileIconKind(file.name, file.mimeType) ?: DeskIconKind.FILE_TEXT
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.track.copy(alpha = 0.14f))
            .padding(start = 10.dp, top = 7.dp, end = 6.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DeskIcon(
            kind,
            Modifier.size(15.dp),
            color = moduleTint(kind, palette),
            description = iconDescription(kind),
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                file.name,
                color = palette.strong,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                fileLine(file.name, file.mimeType, file.sizeBytes),
                color = palette.faint,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DownloadFileAction(
            file.name,
            canDownload = canDownload && file.url.isNotBlank(),
            downloading = downloading,
            onDownload = onDownload,
        )
    }
}

@Composable
private fun SubmitConfirmationDialog(
    task: AcademicTask,
    detail: AssignmentSubmissionDetail?,
    submitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val sinBorradores = detail?.policy?.drafts == false
    AlertDialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        title = { Text(if (sinBorradores) "Confirmar entrega" else "Confirmar envío") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(task.name, fontWeight = FontWeight.SemiBold)
                Text(
                    if (sinBorradores)
                        "Esta tarea no usa borradores: al adjuntar el archivo, Moodle registrará " +
                            "la entrega de inmediato."
                    else
                        "La entrega se enviará para calificación. Moodle dejará de permitir editar el borrador desde la app."
                )
                val files = detail?.files.orEmpty()
                if (files.isNotEmpty()) Text("Archivos: " + files.joinToString(", ") { it.name })
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !submitting) {
                Text(if (sinBorradores) "Sí, adjuntar y enviar" else "Sí, enviar para calificación")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !submitting) { Text("Cancelar") }
        },
    )
}

private fun fileLine(name: String, mimeType: String, sizeBytes: Long): String {
    val format = fileFormatLabel(name, mimeType)
    val size = sizeLabel(sizeBytes)
    return listOf(format, size).filter { it.isNotBlank() }.joinToString(" · ")
}

private fun sizeLabel(bytes: Long): String =
    when {
        bytes <= 0 -> "tamaño no informado"
        bytes < 1024 -> "$bytes B"
        bytes < 1024L * 1024L -> "${decimalText(bytes / 1024.0, 0)} KB"
        else -> "${decimalText(bytes / (1024.0 * 1024.0), 1)} MB"
    }

private fun uploadLimitLine(providerMaxBytes: Long?): String {
    val providerMb = providerMaxBytes?.takeIf { it > 0 }?.let { it / (1024.0 * 1024.0) }
    val detail =
        when {
            providerMb == null -> ""
            providerMb < MAX_APP_UPLOAD_MB ->
                " Moodle limita esta tarea a ${decimalText(providerMb, 1)} MB."
            else -> " Moodle permite hasta ${decimalText(providerMb, 0)} MB."
        }
    return "Límite de la app: $MAX_APP_UPLOAD_MB MB por archivo.$detail"
}
