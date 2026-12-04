package org.basadrito.app.domain.academic

/**
 * The provider decides which submission options are available for each activity.
 * [drafts] distingue las tareas con "guardar como borrador" (true) de las que registran la
 * entrega al guardar el archivo (false, el modo por defecto de Moodle sin botón de envío).
 */
data class AssignmentUploadPolicy(
    val canStartFileDraft: Boolean,
    val explanation: String?,
    val maxBytes: Long?,
    val drafts: Boolean = true,
)

data class AssignmentUploadFile(val name: String, val mimeType: String, val bytes: ByteArray)

/**
 * Archivo ya guardado en Moodle. [url] es la dirección tokenizada que publica el proveedor para
 * abrirlo; vacía cuando no la informa, en cuyo caso la app no ofrece descargarlo. El tamaño es 0
 * cuando el proveedor no lo informa.
 */
data class AssignmentSubmissionFile(
    val name: String,
    val mimeType: String,
    val sizeBytes: Long = 0,
    val url: String = "",
)

/**
 * Estado real de la entrega consultado al proveedor, junto con el enunciado publicado. [canSubmit]
 * solo es true cuando existe un borrador con archivos y Moodle permite confirmarlo. [canEdit] y
 * [canReplaceFile] reproducen lo que Moodle autoriza: nunca se habilitan acciones por suposición.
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
    /** true solo cuando Moodle informa que la entrega aún se puede editar. */
    val canEdit: Boolean = false,
    /** true cuando Moodle permite reemplazar los archivos guardados desde la app. */
    val canReplaceFile: Boolean = false,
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

    /**
     * Reemplaza los archivos de una entrega existente que Moodle aún permite editar (borrador o
     * reabierta). El conjunto anterior de archivos se sustituye; no se agrega.
     */
    suspend fun replaceDraftFile(
        accountId: String,
        courseId: Int,
        assignmentId: Int,
        file: AssignmentUploadFile,
    ): Result<Unit> = Result.failure(UnsupportedOperationException())

    /** Descarga un archivo ya guardado en la entrega; la ubicación se resuelve en Moodle. */
    suspend fun streamSubmissionFile(
        accountId: String,
        courseId: Int,
        assignmentId: Int,
        file: AssignmentSubmissionFile,
        write: DownloadConsumer,
    ): Result<Unit> = Result.failure(UnsupportedOperationException())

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
