package org.basadrito.app.data.repository

import org.basadrito.app.data.http.apiCall
import org.basadrito.app.data.session.AcademicSession
import org.basadrito.app.domain.academic.AssignmentSubmissionRepository
import org.basadrito.app.domain.academic.AssignmentUploadFile
import org.basadrito.app.domain.academic.AssignmentUploadPolicy
import org.basadrito.app.domain.auth.AccessMode

/** Checks for existing and group submissions before saving; concurrent changes remain possible. */
class MoodleAssignmentSubmissionRepository(private val session: AcademicSession) : AssignmentSubmissionRepository {
    override suspend fun inspect(accountId: String, courseId: Int, assignmentId: Int): Result<AssignmentUploadPolicy> = apiCall {
        require(courseId > 0 && assignmentId > 0)
        val connection = requireNotNull(session.authenticated()) { "Inicia sesión para consultar la entrega." }
        require(connection.account?.id?.value == accountId) { "La cuenta cambió." }
        require(connection.mode != AccessMode.LOCAL_ONLY) { "Se necesita conexión para consultar la entrega." }
        val token = requireNotNull(connection.moodle).token
        val batch = connection.clients.moodle.getAssignments(token, listOf(courseId)).getOrThrow()
        require(batch.warnings.isEmpty()) { "No se pudo comprobar la configuración de la tarea." }
        val assignment = batch.assignments.singleOrNull { it.id == assignmentId && it.course == courseId }
            ?: error("No se pudo identificar la tarea en este curso.")
        val attempt = connection.clients.moodle.getSubmissionStatus(token, assignmentId).getOrThrow().lastAttempt
        session.requireCurrent(connection)
        val fileConfig = assignment.configs?.filter { it.subtype == "assignsubmission" && it.plugin == "file" }.orEmpty()
        val fileEnabled = fileConfig.any { it.name == "enabled" && it.value == "1" }
        val maxBytes = fileConfig.firstOrNull { it.name == "maxbytes" }?.value?.toLongOrNull()?.takeIf { it > 0 }
        val explanation = when {
            assignment.teamSubmission != 0 -> "Las entregas grupales o sin configuración confirmada aún no están disponibles."
            assignment.submissionDrafts != 1 -> "Esta tarea no permite confirmar que el guardado quede como borrador."
            !fileEnabled -> "No se pudo confirmar que la tarea acepte archivos."
            attempt?.canEdit != true -> "Moodle no permite editar esta entrega."
            attempt.submission != null && attempt.submission.status != "new" -> "Para proteger el contenido existente, esta entrega debe editarse en Moodle."
            else -> null
        }
        AssignmentUploadPolicy(explanation == null, explanation, maxBytes)
    }

    override suspend fun saveNewDraft(accountId: String, courseId: Int, assignmentId: Int, file: AssignmentUploadFile): Result<Unit> = apiCall {
        val initial = inspect(accountId, courseId, assignmentId).getOrThrow()
        require(initial.canStartFileDraft) { initial.explanation ?: "No se puede preparar esta entrega." }
        require(file.name.isNotBlank() && file.bytes.isNotEmpty() && file.bytes.size <= 20 * 1024 * 1024)
        val maxBytes = initial.maxBytes
        require(maxBytes == null || file.bytes.size.toLong() <= maxBytes) { "El archivo supera el tamaño permitido." }
        val connection = requireNotNull(session.authenticated())
        require(connection.account?.id?.value == accountId) { "La cuenta cambió." }
        val token = requireNotNull(connection.moodle).token
        val draft = connection.clients.moodle.uploadDraftFile(token, file.name, file.bytes).getOrThrow()
        session.requireCurrent(connection)
        val current = inspect(accountId, courseId, assignmentId).getOrThrow()
        session.requireCurrent(connection)
        require(current.canStartFileDraft) { "La entrega cambió mientras se preparaba; revisa Moodle antes de reintentar." }
        require(current.maxBytes?.let { file.bytes.size.toLong() <= it } != false) { "El límite de tamaño de la tarea cambió." }
        connection.clients.moodle.saveFileSubmission(token, assignmentId, draft).getOrThrow()
        session.requireCurrent(connection)
        val status = connection.clients.moodle.getSubmissionStatus(token, assignmentId).getOrThrow().lastAttempt?.submission?.status
        require(status == "draft") { "No se pudo confirmar el estado del borrador. Consulta Moodle antes de reintentar." }
    }
}
