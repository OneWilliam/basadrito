package org.basadrito.app.data

import io.ktor.client.engine.mock.*
import io.ktor.http.*
import io.ktor.http.content.OutgoingContent
import kotlin.test.*
import kotlinx.coroutines.test.runTest
import org.basadrito.app.data.http.createHttpClient
import org.basadrito.app.data.moodle.MoodleClient
import org.basadrito.app.domain.academic.DownloadLimitExceededException

class MoodleDownloadTest {
    @Test
    fun streamingStopsWhenDownloadExceedsLimit() = runTest {
        val client = createHttpClient(MockEngine { respond(ByteArray(50 * 1024 * 1024 + 1)) })
        try {
            var received = 0L
            val result =
                MoodleClient(client).streamFile(
                    "fixture-token",
                    "https://aula.unjbg.edu.pe/pluginfile.php/12/file.pdf",
                ) {
                    received += it.size
                }
            assertIs<DownloadLimitExceededException>(result.exceptionOrNull())
            assertTrue(received <= 50L * 1024 * 1024)
        } finally {
            client.close()
        }
    }

    @Test
    fun streamingPropagatesConsumerFailure() = runTest {
        val client = createHttpClient(MockEngine { respond("contenido") })
        try {
            val result =
                MoodleClient(client).streamFile(
                    "fixture-token",
                    "https://aula.unjbg.edu.pe/pluginfile.php/12/file.pdf",
                ) {
                    throw IllegalStateException("fixture")
                }
            assertIs<IllegalStateException>(result.exceptionOrNull())
        } finally {
            client.close()
        }
    }

    @Test
    fun streamedFileDeliversContentToConsumer() = runTest {
        val client = createHttpClient(MockEngine { respond("contenido") })
        try {
            val chunks = mutableListOf<ByteArray>()
            MoodleClient(client)
                .streamFile(
                    "fixture-token",
                    "https://aula.unjbg.edu.pe/pluginfile.php/12/file.pdf",
                ) {
                    chunks += it
                }
                .getOrThrow()
            assertEquals(
                "contenido",
                chunks.fold(ByteArray(0)) { all, chunk -> all + chunk }.decodeToString(),
            )
        } finally {
            client.close()
        }
    }

    @Test
    fun uploadSaveAndFinalSubmissionAreSeparateOperations() = runTest {
        val functions = mutableListOf<String>()
        val client =
            createHttpClient(
                MockEngine { request ->
                    if (request.url.encodedPath.endsWith("/webservice/upload.php")) {
                        assertEquals("draft", request.url.parameters["filearea"])
                        assertEquals("0", request.url.parameters["itemid"])
                        respond("""[{"itemid":123}]""")
                    } else {
                        val body =
                            (request.body as OutgoingContent.ByteArrayContent)
                                .bytes()
                                .decodeToString()
                        val params = parseQueryString(body)
                        val fn = requireNotNull(params["wsfunction"])
                        functions += fn
                        assertEquals("9", params["assignmentid"])
                        if (fn == "mod_assign_save_submission")
                            assertEquals("123", params["plugindata[files_filemanager]"])
                        if (fn == "mod_assign_submit_for_grading")
                            assertEquals("1", params["acceptsubmissionstatement"])
                        respond("[]")
                    }
                }
            )
        try {
            val api = MoodleClient(client)
            val draft =
                api.uploadDraftFile("fixture", "tarea.pdf", "fixture".encodeToByteArray())
                    .getOrThrow()
            assertEquals(123L, draft)
            assertTrue(functions.isEmpty())
            api.saveFileSubmission("fixture", 9, draft).getOrThrow()
            assertEquals(listOf("mod_assign_save_submission"), functions)
            api.submitForGrading("fixture", 9, true).getOrThrow()
            assertEquals(
                listOf("mod_assign_save_submission", "mod_assign_submit_for_grading"),
                functions,
            )
        } finally {
            client.close()
        }
    }

    @Test
    fun assignmentWarningsAreReportedAsFailure() = runTest {
        val client = createHttpClient(MockEngine { respond("""[{"warningcode":"1"}]""") })
        try {
            val api = MoodleClient(client)
            assertTrue(api.saveFileSubmission("fixture", 9, 123).isFailure)
            assertTrue(api.submitForGrading("fixture", 9, false).isFailure)
        } finally {
            client.close()
        }
    }

    @Test
    fun fileAdapterNormalizesMoodlePathAndKeepsAuthenticationInDataLayer() = runTest {
        val client =
            createHttpClient(
                MockEngine { request ->
                    assertEquals("aula.unjbg.edu.pe", request.url.host)
                    assertEquals("/webservice/pluginfile.php/12/file.pdf", request.url.encodedPath)
                    assertEquals("fixture-token", request.url.parameters["token"])
                    assertNull(request.url.parameters["wstoken"])
                    respond("fixture-file")
                }
            )
        try {
            val api = MoodleClient(client)
            var received = ByteArray(0)
            api.streamFile(
                    "fixture-token",
                    "https://aula.unjbg.edu.pe/pluginfile.php/12/file.pdf?wstoken=obsolete",
                ) {
                    received += it
                }
                .getOrThrow()
            assertEquals("fixture-file", received.decodeToString())
        } finally {
            client.close()
        }
    }

    @Test
    fun foreignOriginAndNonFilePathsAreRejectedBeforeSendingAnyRequest() = runTest {
        var requests = 0
        val client =
            createHttpClient(
                MockEngine {
                    requests++
                    respond("unexpected")
                }
            )
        try {
            val api = MoodleClient(client)
            for (url in
                listOf(
                    "https://example.test/webservice/pluginfile.php/12/f",
                    "https://aula.unjbg.edu.pe/login/index.php",
                    "http://aula.unjbg.edu.pe/webservice/pluginfile.php/12/f",
                    "https://aula.unjbg.edu.pe@example.test/pluginfile.php/12/f",
                )) {
                assertTrue(api.streamFile("fixture-token", url) {}.isFailure)
            }
            assertEquals(0, requests)
        } finally {
            client.close()
        }
    }
}
