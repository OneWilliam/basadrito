package org.basadrito.app.data.repository

import org.basadrito.app.data.http.apiCall
import org.basadrito.app.data.moodle.dto.Assignment
import org.basadrito.app.data.moodle.dto.LastAttempt
import org.basadrito.app.data.moodle.moodleIntroText
import org.basadrito.app.data.session.AcademicSession
import org.basadrito.app.domain.academic.AssignmentSubmissionDetail
import org.basadrito.app.domain.academic.AssignmentSubmissionFile
import org.basadrito.app.domain.academic.AssignmentSubmissionRepository
import org.basadrito.app.domain.academic.AssignmentUploadFile
import org.basadrito.app.domain.academic.AssignmentUploadPolicy
import org.basadrito.app.domain.academic.DownloadConsumer
import org.basadrito.app.domain.academic.SubmissionState
import org.basadrito.app.domain.academic.TaskAttachment
import org.basadrito.app.domain.academic.submissionStateOf
import org.basadrito.app.domain.auth.AccessMode

/** Checks for existing and group submissions before saving; concurrent changes remain possible. */
class MoodleAssignmentSubmissionRepository(private val session: AcademicSession) :
    AssignmentSubmissionRepository {

    private companion object {
        /** Mismo límite que la selección de archivos de la app. */
        const val MAX_UPLOAD_BYTES = 20L * 1024 * 1024

        /** Estados en los que Moodle conserva el guardado como borrador editable. */
        val REPLACEABLE_STATUSES = setOf("draft", "reopened")
    }

    private class Resolved(
        val connection: AcademicSession.Connection,
        val token: String,
        val assignment: Assignment,
        val attempt: LastAttempt?,
    )

    private suspend fun resolve(accountId: String, courseId: Int, assignmentId: Int): Resolved {
        require(courseId > 0 && assignmentId > 0) { "No se pudo identificar la tarea." }
        val connection =
            requireNotNull(session.authenticated()) { "Inicia sesión para consultar la entrega." }
        require(connection.account?.id?.value == accountId) { "La cuenta cambió." }
        require(connection.mode != AccessMode.LOCAL_ONLY) {
            "Se necesita conexión para consultar la entrega."
        }
        val token = requireNotNull(connection.moodle).token
        val batch = connection.clients.moodle.getAssignments(token, listOf(courseId)).getOrThrow()
        require(batch.warnings.isEmpty()) { "No se pudo comprobar la configuración de la tarea." }
        val assignment =
            batch.assignments.singleOrNull { it.id == assignmentId && it.course == courseId }
                ?: error("No se pudo identificar la tarea en este curso.")
        val attempt =
            connection.clients.moodle
                .getSubmissionStatus(token, assignmentId)
                .getOrThrow()
                .lastAttempt
        session.requireCurrent(connection)
        return Resolved(connection, token, assignment, attempt)
    }

    /**
     * Configuración de la entrega y motivo explícito cuando Moodle no permite prepararla desde la
     * app. [replaceExisting] evalúa reemplazar los archivos ya guardados en un borrador reabierto;
     * fuera de ese caso, una entrega existente se conserva y se deriva a Moodle.
     */
    private fun Assignment.uploadPolicy(
        attempt: LastAttempt?,
        replaceExisting: Boolean = false,
    ): AssignmentUploadPolicy {
        val fileConfig =
            configs?.filter { it.subtype == "assignsubmission" && it.plugin == "file" }.orEmpty()
        val fileEnabled = fileConfig.any { it.name == "enabled" && it.value == "1" }
        val maxBytes =
            fileConfig
                .firstOrNull { it.name == "maxbytes" }
                ?.value
                ?.toLongOrNull()
                ?.takeIf { it > 0 }
        // submissiondrafts: 1 = guardar crea borrador editable; 0 = Moodle registra la entrega
        // al guardar el archivo (comportamiento por defecto de Moodle). Solo el valor nulo es
        // desconocido y, por seguridad, se bloquea.
        val drafts =
            when (submissionDrafts) {
                1 -> true
                0 -> false
                else -> null
            }
        val explanation =
            uploadRestriction(fileEnabled, drafts)
                ?: editRestriction(attempt, replaceExisting, drafts)
        return AssignmentUploadPolicy(explanation == null, explanation, maxBytes, drafts ?: true)
    }

    /** Restricciones de la tarea que impiden cualquier carga de archivos desde la app. */
    private fun Assignment.uploadRestriction(fileEnabled: Boolean, drafts: Boolean?): String? =
        when {
            teamSubmission != 0 ->
                "Las entregas grupales o sin configuración confirmada aún no están disponibles."
            drafts == null ->
                "Esta tarea no permite confirmar desde la app si el guardado será borrador o entrega."
            !fileEnabled -> "No se pudo confirmar que la tarea acepte archivos."
            else -> null
        }

    /**
     * Restricciones del estado actual de la entrega: solo se edita cuando Moodle informa canedit y
     * el estado admite conservar el guardado como borrador.
     */
    private fun Assignment.editRestriction(
        attempt: LastAttempt?,
        replaceExisting: Boolean,
        drafts: Boolean?,
    ): String? {
        val submission = attempt?.submission
        val reemplazables = replaceableStatuses(drafts == true)
        return when {
            attempt?.canEdit != true -> "Moodle no permite editar esta entrega."
            replaceExisting && submission == null ->
                "La entrega no tiene archivos guardados que reemplazar."
            replaceExisting && submission?.status.orEmpty() !in reemplazables ->
                "Moodle no permite reemplazar los archivos de una entrega en este estado."
            !replaceExisting && submission != null && submission.status != "new" ->
                "Para proteger el contenido existente, esta entrega debe editarse en Moodle."
            else -> null
        }
    }

    /** Estados en los que Moodle conserva el archivo reemplazable desde la app. */
    private fun replaceableStatuses(drafts: Boolean): Set<String> =
        if (drafts) REPLACEABLE_STATUSES else setOf("submitted")

    override suspend fun inspect(
        accountId: String,
        courseId: Int,
        assignmentId: Int,
    ): Result<AssignmentUploadPolicy> = apiCall {
        val resolved = resolve(accountId, courseId, assignmentId)
        resolved.assignment.uploadPolicy(resolved.attempt)
    }

    override suspend fun detail(
        accountId: String,
        courseId: Int,
        assignmentId: Int,
    ): Result<AssignmentSubmissionDetail> = apiCall {
        val resolved = resolve(accountId, courseId, assignmentId)
        val attempt = resolved.attempt
        val submission = attempt?.submission
        val files =
            submission?.submissionFiles.orEmpty().map {
                AssignmentSubmissionFile(
                    it.filename,
                    it.mimeType,
                    it.fileSize.coerceAtLeast(0),
                    it.fileUrl,
                )
            }
        val state = submissionStateOf(submission?.status)
        val draft = submission?.status == "draft"
        val policy = resolved.assignment.uploadPolicy(attempt)
        val drafts = policy.drafts
        val canSubmit =
            resolved.assignment.teamSubmission == 0 &&
                resolved.assignment.submissionDrafts == 1 &&
                attempt?.canConfirmDraft() == true
        val submitExplanation =
            when {
                !drafts && state == SubmissionState.SUBMITTED ->
                    "Esta tarea no usa borradores: la entrega se registró al adjuntar el archivo."
                !drafts ->
                    "Esta tarea no usa borradores: al adjuntar el archivo, Moodle registra la " +
                        "entrega de inmediato."
                draft && resolved.assignment.teamSubmission != 0 ->
                    "Confirma las entregas grupales en Moodle."
                draft && resolved.assignment.submissionDrafts != 1 ->
                    "Comprueba la configuración de la entrega en Moodle."
                draft && files.isEmpty() -> "El borrador no tiene archivos para enviar."
                state == SubmissionState.SUBMITTED || attempt?.graded == true ->
                    "La entrega ya se envió a calificación; la app no la reenvía."
                draft && attempt.canSubmit != true -> "Moodle no permite confirmar esta entrega."
                draft -> null
                else -> "Primero guarda un borrador con tu archivo."
            }
        AssignmentSubmissionDetail(
            description = moodleIntroText(resolved.assignment.intro),
            attachments =
                resolved.assignment.attachmentFiles.map {
                    TaskAttachment(it.filename, it.mimeType, it.fileSize.coerceAtLeast(0))
                },
            state = state,
            files = files,
            graded = attempt?.graded == true,
            grade = attempt?.feedback?.gradeForDisplay?.takeIf { it.isNotBlank() },
            policy = policy,
            canSubmit = canSubmit,
            submitExplanation = submitExplanation,
            canEdit = attempt?.canEdit == true,
            canReplaceFile =
                resolved.assignment.uploadPolicy(attempt, replaceExisting = true).canStartFileDraft,
        )
    }

    override suspend fun saveNewDraft(
        accountId: String,
        courseId: Int,
        assignmentId: Int,
        file: AssignmentUploadFile,
    ): Result<Unit> = apiCall {
        val initial = inspect(accountId, courseId, assignmentId).getOrThrow()
        require(initial.canStartFileDraft) {
            initial.explanation ?: "No se puede preparar esta entrega."
        }
        require(
            file.name.isNotBlank() &&
                file.bytes.isNotEmpty() &&
                file.bytes.size.toLong() <= MAX_UPLOAD_BYTES
        )
        val maxBytes = initial.maxBytes
        require(maxBytes == null || file.bytes.size.toLong() <= maxBytes) {
            "El archivo supera el tamaño permitido."
        }
        val connection = requireNotNull(session.authenticated())
        require(connection.account?.id?.value == accountId) { "La cuenta cambió." }
        val token = requireNotNull(connection.moodle).token
        val draft =
            connection.clients.moodle.uploadDraftFile(token, file.name, file.bytes).getOrThrow()
        session.requireCurrent(connection)
        val current = inspect(accountId, courseId, assignmentId).getOrThrow()
        session.requireCurrent(connection)
        require(current.canStartFileDraft) {
            "La entrega cambió mientras se preparaba; revisa Moodle antes de reintentar."
        }
        require(current.maxBytes?.let { file.bytes.size.toLong() <= it } != false) {
            "El límite de tamaño de la tarea cambió."
        }
        connection.clients.moodle.saveFileSubmission(token, assignmentId, draft).getOrThrow()
        session.requireCurrent(connection)
        val status =
            connection.clients.moodle
                .getSubmissionStatus(token, assignmentId)
                .getOrThrow()
                .lastAttempt
                ?.submission
                ?.status
        // Sin borradores, Moodle registra la entrega al guardar; con borradores queda editable.
        val esperado = if (initial.drafts) "draft" else "submitted"
        require(status == esperado) {
            "No se pudo confirmar el estado de la entrega. Consulta Moodle antes de reintentar."
        }
    }

    override suspend fun replaceDraftFile(
        accountId: String,
        courseId: Int,
        assignmentId: Int,
        file: AssignmentUploadFile,
    ): Result<Unit> = apiCall {
        val resolved = resolve(accountId, courseId, assignmentId)
        val attempt =
            requireNotNull(resolved.attempt) { "No hay un archivo guardado que reemplazar." }
        require(attempt.canEdit == true) { "Moodle no permite editar esta entrega." }
        val drafts = resolved.assignment.uploadPolicy(attempt).drafts
        require(attempt.submission?.status.orEmpty() in replaceableStatuses(drafts)) {
            "Moodle no permite reemplazar los archivos de una entrega en este estado."
        }
        val policy = resolved.assignment.uploadPolicy(attempt, replaceExisting = true)
        require(policy.canStartFileDraft) {
            policy.explanation ?: "No se puede reemplazar el archivo desde la app."
        }
        require(
            file.name.isNotBlank() &&
                file.bytes.isNotEmpty() &&
                file.bytes.size.toLong() <= MAX_UPLOAD_BYTES
        )
        val maxBytes = policy.maxBytes
        require(maxBytes == null || file.bytes.size.toLong() <= maxBytes) {
            "El archivo supera el tamaño permitido."
        }
        val connection = resolved.connection
        val token = resolved.token
        val draft =
            connection.clients.moodle.uploadDraftFile(token, file.name, file.bytes).getOrThrow()
        session.requireCurrent(connection)
        // Moodle puede cambiar el estado mientras se sube: se vuelve a leer antes de sobrescribir.
        val current = resolve(accountId, courseId, assignmentId)
        session.requireCurrent(connection)
        val currentPolicy = current.assignment.uploadPolicy(current.attempt, replaceExisting = true)
        require(currentPolicy.canStartFileDraft) {
            "La entrega cambió mientras se preparaba; revisa Moodle antes de reintentar."
        }
        require(currentPolicy.maxBytes?.let { file.bytes.size.toLong() <= it } != false) {
            "El límite de tamaño de la tarea cambió."
        }
        connection.clients.moodle.saveFileSubmission(token, assignmentId, draft).getOrThrow()
        session.requireCurrent(connection)
        val status =
            connection.clients.moodle
                .getSubmissionStatus(token, assignmentId)
                .getOrThrow()
                .lastAttempt
                ?.submission
                ?.status
        require(status.orEmpty() in replaceableStatuses(drafts)) {
            "No se pudo confirmar el estado de la entrega. Consulta Moodle antes de reintentar."
        }
    }

    override suspend fun streamSubmissionFile(
        accountId: String,
        courseId: Int,
        assignmentId: Int,
        file: AssignmentSubmissionFile,
        write: DownloadConsumer,
    ): Result<Unit> = apiCall {
        val resolved = resolve(accountId, courseId, assignmentId)
        require(file.name.isNotBlank() && file.url.isNotBlank()) {
            "Moodle no publica la dirección de este archivo."
        }
        val candidates =
            resolved.attempt?.submission?.submissionFiles.orEmpty().filter {
                it.filename == file.name && it.fileUrl.isNotBlank()
            }
        // La dirección debe pertenecer a esta entrega; si Moodle la regeneró, se acepta la única
        // que coincida en nombre y tamaño.
        val match =
            candidates.singleOrNull { it.fileUrl == file.url }
                ?: candidates.singleOrNull { file.sizeBytes <= 0 || it.fileSize == file.sizeBytes }
                ?: error("No se pudo identificar un archivo único de tu entrega.")
        session.requireCurrent(resolved.connection)
        var size = 0L
        resolved.connection.clients.moodle
            .streamFile(resolved.token, match.fileUrl) { chunk ->
                session.requireCurrent(resolved.connection)
                size += chunk.size
                write(chunk)
            }
            .getOrThrow()
        session.requireCurrent(resolved.connection)
        require(size > 0) { "El archivo descargado está vacío." }
    }

    override suspend fun submit(
        accountId: String,
        courseId: Int,
        assignmentId: Int,
        acceptedStatement: Boolean,
    ): Result<Unit> = apiCall {
        require(acceptedStatement) { "Debes confirmar el envío para calificación." }
        val resolved = resolve(accountId, courseId, assignmentId)
        require(resolved.assignment.teamSubmission == 0) {
            "Las entregas grupales aún no están disponibles."
        }
        val attempt =
            requireNotNull(resolved.attempt) { "No hay un borrador guardado para confirmar." }
        val submission =
            requireNotNull(attempt.submission) { "No hay un borrador guardado para confirmar." }
        require(resolved.assignment.submissionDrafts == 1) {
            "La tarea no usa borradores confirmables."
        }
        require(submission.status == "draft") {
            "La entrega ya no está en borrador; revisa Moodle antes de reintentar."
        }
        require(submission.submissionFiles.isNotEmpty()) {
            "El borrador no tiene archivos para enviar."
        }
        require(attempt.canConfirmDraft()) { "Moodle no permite confirmar esta entrega." }
        session.requireCurrent(resolved.connection)
        // El POST puede haber llegado aunque se pierda la respuesta. Nunca repetirlo
        // automáticamente.
        confirmOnce(
            send = {
                resolved.connection.clients.moodle.submitForGrading(
                    resolved.token,
                    assignmentId,
                    true,
                )
            },
            status = {
                session.requireCurrent(resolved.connection)
                val result =
                    resolved.connection.clients.moodle.getSubmissionStatus(
                        resolved.token,
                        assignmentId,
                    )
                session.requireCurrent(resolved.connection)
                result.map { it.lastAttempt?.submission?.status }
            },
        )
    }
}

/** Moodle distingue editar archivos de confirmar un borrador ya guardado. */
internal fun LastAttempt.canConfirmDraft() =
    canSubmit == true &&
        !graded &&
        submission?.status == "draft" &&
        submission.submissionFiles.isNotEmpty()

internal suspend fun confirmOnce(
    send: suspend () -> Result<Unit>,
    status: suspend () -> Result<String?>,
) {
    val sent = send()
    val observed = status()
    if (observed.getOrNull() == "submitted") return
    if (observed.isFailure || observed.getOrNull() == null)
        throw IllegalStateException(
            "No se pudo comprobar el resultado. Revisa Moodle antes de reintentar.",
            observed.exceptionOrNull(),
        )
    if (sent.isFailure)
        throw IllegalStateException(
            "Moodle no confirmó la entrega. Revisa el borrador antes de reintentar.",
            sent.exceptionOrNull(),
        )
    error("El estado aún no figura como enviado. Actualiza la entrega antes de reintentar.")
}
