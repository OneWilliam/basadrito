package org.basadrito.app.domain.academic

/** The provider decides which submission options are available for each activity. */
data class AssignmentUploadPolicy(
    val canStartFileDraft: Boolean,
    val explanation: String?,
    val maxBytes: Long?,
)

data class AssignmentUploadFile(val name: String, val mimeType: String, val bytes: ByteArray)

interface AssignmentSubmissionRepository {
    suspend fun inspect(accountId: String, courseId: Int, assignmentId: Int): Result<AssignmentUploadPolicy>
    /** Saves a new file submission as a draft; does not confirm it for grading. */
    suspend fun saveNewDraft(accountId: String, courseId: Int, assignmentId: Int, file: AssignmentUploadFile): Result<Unit>
}

object NoAssignmentSubmissionRepository : AssignmentSubmissionRepository {
    override suspend fun inspect(accountId: String, courseId: Int, assignmentId: Int): Result<AssignmentUploadPolicy> =
        Result.success(AssignmentUploadPolicy(false, "La preparación de entregas no está disponible.", null))
    override suspend fun saveNewDraft(accountId: String, courseId: Int, assignmentId: Int, file: AssignmentUploadFile): Result<Unit> =
        Result.failure(UnsupportedOperationException())
}
