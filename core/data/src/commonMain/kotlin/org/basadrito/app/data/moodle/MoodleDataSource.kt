package org.basadrito.app.data.moodle

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.basadrito.app.data.http.apiCall
import org.basadrito.app.data.moodle.dto.Assignment
import org.basadrito.app.data.moodle.dto.Course
import org.basadrito.app.data.moodle.dto.CourseSection
import org.basadrito.app.data.moodle.dto.GradeResponse
import org.basadrito.app.data.moodle.dto.MoodleSession
import org.basadrito.app.data.moodle.dto.SiteInfo
import org.basadrito.app.data.moodle.dto.SubmissionStatus

data class AssignmentBatch(val assignments: List<Assignment>, val warnings: List<JsonElement>)

class MoodleDataSource(internal val api: MoodleClient) {

    suspend fun login(username: String, password: String): Result<MoodleSession> = apiCall {
        val token =
            atStep(MoodleLoginStep.TOKEN) {
                val response = api.getToken(username, password).getOrThrow()
                response.token?.takeIf { it.isNotBlank() }
                    ?: throw MoodleTokenRejected(response.errorCode, response.error != null)
            }
        val site =
            atStep(MoodleLoginStep.SITE_INFO) {
                api.getSiteInfo(token).getOrThrow().also {
                    require(it.userId > 0) { "Moodle no devolvió una identidad válida." }
                }
            }

        MoodleSession(
            token = token,
            userId = site.userId,
            fullName = site.fullname.ifBlank { "${site.firstName} ${site.lastName}".trim() },
            username = site.username.ifBlank { username },
        )
    }

    private suspend fun <T> atStep(step: MoodleLoginStep, block: suspend () -> T): T =
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            throw MoodleLoginFailure(step, error)
        }

    suspend fun getSiteInfo(token: String): Result<SiteInfo> = api.getSiteInfo(token)

    suspend fun getCourses(token: String, userId: Int): Result<List<Course>> =
        api.getCourses(token, userId)

    suspend fun getGrades(token: String, userId: Int): Result<GradeResponse> =
        api.getGrades(token, userId)

    suspend fun getAssignments(token: String, courseIds: List<Int>): Result<AssignmentBatch> =
        api.getAssignments(token, courseIds).mapCatching { response ->
            val assignments =
                response.courses.flatMap { course ->
                    course.assignments.map { assignment ->
                        if (assignment.course > 0) assignment
                        else assignment.copy(course = course.id)
                    }
                }
            AssignmentBatch(assignments, response.warnings)
        }

    suspend fun getSubmissionStatus(token: String, assignId: Int): Result<SubmissionStatus> =
        api.getSubmissionStatus(token, assignId).mapCatching { response ->
            ensureNoWarnings(response.warnings)
            response
        }

    suspend fun getCourseContents(token: String, courseId: Int): Result<List<CourseSection>> =
        api.getCourseContents(token, courseId)

    suspend fun uploadDraftFile(token: String, name: String, bytes: ByteArray): Result<Long> =
        api.uploadDraftFile(token, name, bytes)

    suspend fun saveFileSubmission(
        token: String,
        assignmentId: Int,
        draftItemId: Long,
    ): Result<Unit> = api.saveFileSubmission(token, assignmentId, draftItemId)

    /** Confirms the current draft for grading; the caller validates the draft first. */
    suspend fun submitForGrading(
        token: String,
        assignmentId: Int,
        acceptedStatement: Boolean,
    ): Result<Unit> = api.submitForGrading(token, assignmentId, acceptedStatement)

    suspend fun streamFile(
        token: String,
        fileUrl: String,
        write: suspend (ByteArray) -> Unit,
    ): Result<Unit> = api.streamFile(token, fileUrl, write)

    suspend fun getCourseTeachers(token: String, courseIds: List<Int>): Result<Map<Int, String>> =
        apiCall {
            val teachers = mutableMapOf<Int, String>()
            for (courseId in courseIds) {
                val users = api.getEnrolledUsers(token, courseId).getOrThrow()
                val teacher = users.firstOrNull { user -> user.roles.any { it.isTeacher } }
                if (teacher != null) teachers[courseId] = teacher.fullname
            }
            teachers
        }
}

private fun ensureNoWarnings(warnings: List<JsonElement>) {
    summarizeWarnings(warnings)?.let { throw it }
}

internal fun summarizeWarnings(warnings: List<JsonElement>): MoodleWarningsFailure? {
    if (warnings.isEmpty()) return null
    val codes =
        warnings
            .map { warning ->
                safeMoodleCode(
                    ((warning as? JsonObject)?.get("warningcode") as? JsonPrimitive)?.content
                )
            }
            .distinct()
    val items =
        warnings
            .map { warning ->
                when (
                    ((warning as? JsonObject)?.get("item") as? JsonPrimitive)?.content?.lowercase()
                ) {
                    "course" -> "course"
                    "module" -> "module"
                    "assignment" -> "assignment"
                    else -> "other"
                }
            }
            .distinct()
    val targets =
        warnings
            .mapNotNull { warning ->
                val obj = warning as? JsonObject ?: return@mapNotNull null
                val item =
                    when ((obj["item"] as? JsonPrimitive)?.content?.lowercase()) {
                        "course" -> MoodleWarningItem.COURSE
                        "module" -> MoodleWarningItem.MODULE
                        "assignment" -> MoodleWarningItem.ASSIGNMENT
                        else -> return@mapNotNull null
                    }
                val id =
                    (obj["itemid"] as? JsonPrimitive)?.content?.toLongOrNull()?.takeIf { it > 0 }
                        ?: return@mapNotNull null
                MoodleWarningTarget(item, id)
            }
            .distinct()
            .take(5)
    return MoodleWarningsFailure(
        warnings.size,
        codes.singleOrNull() ?: "multiple",
        items.singleOrNull() ?: "multiple",
        targets,
    )
}
