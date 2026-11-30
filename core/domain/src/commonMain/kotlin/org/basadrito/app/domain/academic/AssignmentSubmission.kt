package org.basadrito.app.domain.academic

/** The provider decides which submission options are available for each activity. */
data class AssignmentUploadPolicy(
    val canStartFileDraft: Boolean,
    val explanation: String?,
    val maxBytes: Long?,
)

data class AssignmentUploadFile(val name: String, val mimeType: String, val bytes: ByteArray)

/** Archivo ya guardado en Moodle; el tamaño es 0 cuando el proveedor no lo informa. */
data class AssignmentSubmissionFile(val name: String, val mimeType: String, val sizeBytes: Long = 0)

/**
 * Estado real de la entrega consultado al proveedor, junto con el enunciado publicado. [canSubmit]
 * solo es true cuando existe un borrador con archivos y Moodle permite confirmarlo.
 */
data class AssignmentSubmissionDetail(
    val description: String,
    val attachments: List<TaskAttachment>,
    val state: SubmissionState,
    val files: List<AssignmentSubmissionFile>,
    val graded: Boolean,
    val grade: String?,
    val policy: AssignmentUploadPolicy,
    val canSubmit: Boolean,
    val submitExplanation: String?,
)

interface AssignmentSubmissionRepository {
    suspend fun inspect(
        accountId: String,
        courseId: Int,
        assignmentId: Int,
    ): Result<AssignmentUploadPolicy>

    /** Enunciado, adjuntos y archivos ya guardados, sin iniciar ningún envío. */
    suspend fun detail(
        accountId: String,
        courseId: Int,
        assignmentId: Int,
    ): Result<AssignmentSubmissionDetail> = Result.failure(UnsupportedOperationException())

    /** Saves a new file submission as a draft; does not confirm it for grading. */
    suspend fun saveNewDraft(
        accountId: String,
        courseId: Int,
        assignmentId: Int,
        file: AssignmentUploadFile,
    ): Result<Unit>

    /** Confirms the saved draft for grading; this is irreversible from the app. */
    suspend fun submit(
        accountId: String,
        courseId: Int,
        assignmentId: Int,
        acceptedStatement: Boolean,
    ): Result<Unit> = Result.failure(UnsupportedOperationException())
}

object NoAssignmentSubmissionRepository : AssignmentSubmissionRepository {
    override suspend fun inspect(
        accountId: String,
        courseId: Int,
        assignmentId: Int,
    ): Result<AssignmentUploadPolicy> =
        Result.success(
            AssignmentUploadPolicy(false, "La preparación de entregas no está disponible.", null)
        )

    override suspend fun saveNewDraft(
        accountId: String,
        courseId: Int,
        assignmentId: Int,
        file: AssignmentUploadFile,
    ): Result<Unit> = Result.failure(UnsupportedOperationException())
}
