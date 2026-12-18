package org.basadrito.app.data.moodle

import io.ktor.client.HttpClient
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.Parameters
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.encodedPath
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.basadrito.app.data.http.AppJson
import org.basadrito.app.data.http.apiCall
import org.basadrito.app.data.http.endpointUrl
import org.basadrito.app.data.http.streamBoundedDownload
import org.basadrito.app.data.moodle.dto.*

class MoodleClient(
    private val client: HttpClient,
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    // Moodle mobile web services authenticate with wstoken, independently of browser cookies.
    // token.php needs credentials again after expiry; privatetoken is not a refresh token.
    suspend fun getToken(username: String, password: String): Result<MoodleTokenResponse> =
        apiCall {
            val response =
                client.submitForm(
                    endpointUrl(baseUrl, "login/token.php"),
                    Parameters.build {
                        append("username", username)
                        append("password", password)
                        append("service", MoodleFunctions.SERVICE)
                    },
                )
            AppJson.decodeFromString<MoodleTokenResponse>(response.bodyAsText())
        }

    suspend fun getSiteInfo(token: String): Result<SiteInfo> = apiCall {
        request(token, MoodleFunctions.SITE_INFO)
    }

    suspend fun getCourses(token: String, userId: Int): Result<List<Course>> = apiCall {
        request(
            token,
            MoodleFunctions.USER_COURSES,
            Parameters.build { append("userid", userId.toString()) },
        )
    }

    suspend fun getGrades(token: String, userId: Int): Result<GradeResponse> = apiCall {
        request(
            token,
            MoodleFunctions.COURSE_GRADES,
            Parameters.build { append("userid", userId.toString()) },
        )
    }

    suspend fun getAssignments(token: String, courseIds: List<Int>): Result<AssignmentResponse> =
        apiCall {
            request(
                token,
                MoodleFunctions.ASSIGNMENTS,
                Parameters.build { courseIds.forEach { append("courseids[]", it.toString()) } },
            )
        }

    suspend fun getSubmissionStatus(token: String, assignId: Int): Result<SubmissionStatus> =
        apiCall {
            request(
                token,
                MoodleFunctions.SUBMISSION_STATUS,
                Parameters.build { append("assignid", assignId.toString()) },
            )
        }

    suspend fun getCourseContents(token: String, courseId: Int): Result<List<CourseSection>> =
        apiCall {
            request(
                token,
                MoodleFunctions.COURSE_CONTENTS,
                Parameters.build { append("courseid", courseId.toString()) },
            )
        }

    /** Uploads to Moodle's draft area only; this does not submit an assignment. */
    suspend fun uploadDraftFile(
        token: String,
        name: String,
        bytes: ByteArray,
        draftItemId: Long = 0,
    ): Result<Long> = apiCall {
        require(draftItemId >= 0 && bytes.isNotEmpty() && bytes.size <= 20 * 1024 * 1024)
        val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('.', '_').takeLast(100)
        require(safeName.isNotBlank())
        val target =
            URLBuilder(endpointUrl(baseUrl, "webservice/upload.php"))
                .apply {
                    parameters["token"] = token
                    parameters["filearea"] = "draft"
                    parameters["itemid"] = draftItemId.toString()
                }
                .build()
        val response =
            client.submitFormWithBinaryData(
                target.toString(),
                formData {
                    append(
                        "file_1",
                        bytes,
                        Headers.build {
                            append(HttpHeaders.ContentType, "application/octet-stream")
                            append(HttpHeaders.ContentDisposition, "filename=\"$safeName\"")
                        },
                    )
                },
            )
        val uploaded =
            AppJson.decodeFromString<List<DraftUploadFile>>(response.bodyAsText()).singleOrNull()
        val id =
            requireNotNull(uploaded?.itemId?.takeIf { it > 0 }) { "Moodle no confirmó el archivo." }
        require(draftItemId == 0L || id == draftItemId) { "Moodle devolvió otro borrador." }
        id
    }

    /** Saves plugin data; callers must preserve existing submission data before invoking this. */
    suspend fun saveFileSubmission(
        token: String,
        assignmentId: Int,
        draftItemId: Long,
    ): Result<Unit> = apiCall {
        require(assignmentId > 0 && draftItemId > 0)
        val warnings: List<MoodleWarning> =
            request(
                token,
                MoodleFunctions.SAVE_SUBMISSION,
                Parameters.build {
                    append("assignmentid", assignmentId.toString())
                    append("plugindata[files_filemanager]", draftItemId.toString())
                },
            )
        require(warnings.isEmpty()) { "Moodle devolvió advertencias al guardar la entrega." }
    }

    suspend fun submitForGrading(
        token: String,
        assignmentId: Int,
        acceptedStatement: Boolean,
    ): Result<Unit> = apiCall {
        require(assignmentId > 0)
        val warnings: List<MoodleWarning> =
            request(
                token,
                MoodleFunctions.SUBMIT_FOR_GRADING,
                Parameters.build {
                    append("assignmentid", assignmentId.toString())
                    append("acceptsubmissionstatement", if (acceptedStatement) "1" else "0")
                },
            )
        require(warnings.isEmpty()) { "Moodle devolvió advertencias al confirmar la entrega." }
    }

    suspend fun getEnrolledUsers(token: String, courseId: Int): Result<List<EnrolledUser>> =
        apiCall {
            request(
                token,
                MoodleFunctions.ENROLLED_USERS,
                Parameters.build { append("courseid", courseId.toString()) },
            )
        }

    /**
     * The token stays in the data adapter and is never attached to an arbitrary supplied origin.
     */
    suspend fun streamFile(
        token: String,
        fileUrl: String,
        write: suspend (ByteArray) -> Unit,
    ): Result<Unit> = apiCall {
        client.prepareGet(fileTarget(token, fileUrl)).execute { response ->
            check(response.status.value in 200..299) { "No se pudo descargar el archivo Moodle." }
            response.streamBoundedDownload(write)
        }
    }

    private fun fileTarget(token: String, fileUrl: String): Url {
        val base = Url(baseUrl)
        val source = Url(fileUrl)
        require(
            source.protocol == base.protocol &&
                source.host == base.host &&
                source.port == base.port &&
                source.user == null &&
                source.password == null &&
                (source.encodedPath.startsWith("/webservice/pluginfile.php/") ||
                    source.encodedPath.startsWith("/pluginfile.php/"))
        ) {
            "Origen de archivo Moodle no permitido."
        }
        return URLBuilder(source)
            .apply {
                if (encodedPath.startsWith("/pluginfile.php/"))
                    encodedPath = "/webservice$encodedPath"
                parameters.remove("wstoken")
                parameters["token"] = token
                fragment = ""
            }
            .build()
    }

    /** Conteo de conversaciones con mensajes sin leer; respuesta mínima (~44 bytes). */
    internal suspend fun unreadConversationCounts(session: MoodleSession): MoodleUnreadCounts =
        request(
            session.token,
            "core_message_get_unread_conversation_counts",
            Parameters.build { append("userid", session.userId.toString()) },
        )

    internal suspend fun searchContacts(session: MoodleSession, name: String): List<MoodleMember> =
        request(session.token, "core_message_search_contacts", Parameters.build {
            append("searchtext", name)
            append("onlymycourses", "0")
        })

    internal suspend fun conversations(session: MoodleSession, offset: Int): MoodleThreads =
        request(
            session.token,
            "core_message_get_conversations",
            Parameters.build {
                append("userid", session.userId.toString())
                append("type", "1")
                append("limitfrom", offset.toString())
                append("limitnum", "30")
            },
        )

    internal suspend fun history(session: MoodleSession, peer: Int, offset: Int): MoodleThread =
        try {
            request(
                session.token,
                "core_message_get_conversation_between_users",
                Parameters.build {
                    append("userid", session.userId.toString())
                    append("otheruserid", peer.toString())
                    append("includecontactrequests", "0")
                    append("includeprivacyinfo", "1")
                    append("messagelimit", "50")
                    append("messageoffset", offset.toString())
                    append("newestmessagesfirst", "1")
                },
            )
        } catch (e: MoodleQueryFailure) {
            if (e.safeCode != "errorconversationdoesnotexist") throw e
            MoodleThread()
        }

    internal suspend fun sendMessage(session: MoodleSession, peer: Int, text: String) {
        require(peer > 0 && peer != session.userId && text.isNotBlank() && text.length <= 4000)
        val receipt =
            request<List<MoodleSent>>(
                    session.token,
                    "core_message_send_instant_messages",
                    Parameters.build {
                        append("messages[0][touserid]", peer.toString())
                        append("messages[0][text]", text)
                        append("messages[0][textformat]", "2")
                    },
                )
                .single()
        check(receipt.msgid > 0 && receipt.errormessage.isNullOrBlank())
    }

    private suspend inline fun <reified T> request(
        token: String,
        function: String,
        args: Parameters = Parameters.Empty,
    ): T {
        val response =
            client.submitForm(
                endpointUrl(baseUrl, "webservice/rest/server.php"),
                Parameters.build {
                    append("wstoken", token)
                    append("wsfunction", function)
                    append("moodlewsrestformat", "json")
                    appendAll(args)
                },
            )
        val text = response.bodyAsText()
        val parsed = AppJson.parseToJsonElement(text)
        if (
            parsed is JsonObject &&
                ("exception" in parsed || "errorcode" in parsed || "error" in parsed)
        ) {
            val code = (parsed["errorcode"] as? JsonPrimitive)?.content
            if (code in setOf("invalidtoken", "requireloginerror", "notloggedin"))
                throw MoodleSessionExpired()
            throw MoodleQueryFailure(safeMoodleCode(code))
        }
        return AppJson.decodeFromString<T>(text)
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://aula.unjbg.edu.pe"
    }
}

internal class MoodleSessionExpired : IllegalStateException("La sesión de Moodle caducó.")
