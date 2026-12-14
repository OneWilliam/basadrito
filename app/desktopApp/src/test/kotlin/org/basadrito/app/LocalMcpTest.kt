package org.basadrito.app

import java.net.HttpURLConnection
import java.net.URI
import kotlin.test.*
import kotlinx.serialization.json.*
import org.basadrito.app.domain.academic.*
import org.basadrito.app.domain.calendar.CalendarMonth
import org.basadrito.app.domain.courses.CourseSummary
import org.basadrito.app.mcp.*

class LocalMcpTest {
    private val store =
        object : AcademicLocalStore {
            override suspend fun readMonth(month: CalendarMonth): LocalCalendarMonth? = null

            override suspend fun readAcademic() =
                LocalAcademicSnapshot(
                    AcademicSnapshot(
                        tasks =
                            listOf(
                                    SubmissionState.NEW,
                                    SubmissionState.SUBMITTED,
                                    SubmissionState.UNKNOWN,
                                )
                                .mapIndexed { i, state ->
                                    AcademicTask(
                                        i + 1,
                                        42,
                                        "Tarea $i",
                                        null,
                                        null,
                                        state,
                                        null,
                                        "Enunciado",
                                        listOf(TaskAttachment("foto.png", "image/png", 3)),
                                    )
                                }
                    ),
                    listOf(CourseSummary(42, "Curso", "C")),
                    null,
                )
        }
    private val repo =
        object : AcademicRepository by NoAcademicRepository {
            override suspend fun courseContents(courseId: Int) =
                Result.success(
                    listOf(
                        CourseContentSection(
                            "Semana",
                            listOf(
                                CourseModule("Foro", "forum", "https://example.invalid/private"),
                                CourseModule(
                                    "Lectura",
                                    "resource",
                                    null,
                                    listOf(CourseFile("guia.pdf", "application/pdf", 1, 3)),
                                ),
                            ),
                        )
                    )
                )

            override suspend fun streamCourseFile(
                courseId: Int,
                file: CourseFile,
                write: DownloadConsumer,
            ): Result<Unit> {
                write(byteArrayOf(1, 2, 3))
                return Result.success(Unit)
            }

            override suspend fun streamTaskAttachment(
                courseId: Int,
                assignmentId: Int,
                attachment: TaskAttachment,
                write: DownloadConsumer,
            ): Result<Unit> {
                write(byteArrayOf(4, 5, 6))
                return Result.success(Unit)
            }
        }

    private val init =
        """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18","clientInfo":{"name":"test","version":"1"}}}"""
    private var sid: String? = null

    private fun LocalMcpServer.post(
        body: String,
        status: Int = 200,
        bearer: String? = null,
    ): String {
        val http =
            URI("http://127.0.0.1:" + address.port + "/mcp").toURL().openConnection()
                as HttpURLConnection
        http.requestMethod = "POST"
        http.readTimeout = 10000
        http.doOutput = true
        http.setRequestProperty("Content-Type", "application/json")
        sid?.let { http.setRequestProperty("Mcp-Session-Id", it) }
        bearer?.let { http.setRequestProperty("Authorization", "Bearer $it") }
        http.outputStream.use { it.write(body.toByteArray()) }
        assertEquals(status, http.responseCode)
        http.getHeaderField("Mcp-Session-Id")?.let { sid = it }
        return if (status == 200) http.inputStream.bufferedReader().use { it.readText() } else ""
    }

    @Test
    fun deniedBeforeConsent() {
        LocalMcpServer(0, { true }, { false }, {}, { McpTools(store) }).use { server ->
            server.post(init, 403)
            assertNull(sid)
        }
    }

    @Test
    fun toolsAreScopedToLoginAndReadAllItems() {
        var valid = true
        LocalMcpServer(
                0,
                { valid },
                { true },
                {},
                { McpTools(store, classroom = ClassroomAccess(store, repo, it)) },
            )
            .use { server ->
                val list = """{"jsonrpc":"2.0","method":"tools/list","id":2}"""
                server.post(list, 404)
                server.post(init)
                assertNotNull(sid)
                server.post("""{"jsonrpc":"2.0","method":"notifications/initialized"}""", 202)
                assertContains(server.post(list), "items_curso")
                fun call(tool: String, args: String = "{}"): JsonObject {
                    val response =
                        server.post(
                            """{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"$tool","arguments":$args}}"""
                        )
                    return Json.parseToJsonElement(response)
                        .jsonObject
                        .getValue("result")
                        .jsonObject
                        .getValue("structuredContent")
                        .jsonObject
                }
                val all = call("tareas").getValue("tareas").jsonArray
                assertEquals(3, all.size)
                assertContains(all.toString(), "submitted")
                assertEquals(1, call("tareas_pendientes").getValue("tareas").jsonArray.size)
                assertEquals(
                    1,
                    call("tareas", """{"desde":2,"limite":1}""").getValue("tareas").jsonArray.size,
                )
                val items = call("items_curso", """{"courseId":42}""")
                assertContains(items.toString(), "Foro")
                assertFalse(items.toString().contains("private"))
                val modules =
                    items
                        .getValue("secciones")
                        .jsonArray
                        .first()
                        .jsonObject
                        .getValue("items")
                        .jsonArray
                fun read(entry: JsonElement, field: String): String {
                    val key =
                        entry.jsonObject
                            .getValue(field)
                            .jsonArray
                            .first()
                            .jsonObject
                            .getValue("archivoId")
                    return call("leer_archivo", """{"archivoId":$key}""")
                        .getValue("base64")
                        .jsonPrimitive
                        .content
                }
                assertEquals("AQID", read(modules.last(), "archivos"))
                assertEquals("BAUG", read(all.first(), "adjuntos"))
                assertTrue("error" in call("leer_archivo", """{"archivoId":"file:///private"}"""))
                assertTrue("error" in call("items_curso", """{"courseId":7}"""))
                valid = false
                server.post(list, 403)
            }
    }

    @Test
    fun toolBudgetRefillsWithoutAffectingOtherClients() {
        var now = 0L
        val budget = McpBudget { now }
        repeat(30) { assertTrue(budget.take()) }
        assertTrue(!budget.take())
        assertTrue(McpBudget { now }.take())
        now = 500_000_000L
        assertTrue(budget.take())
        assertTrue(!budget.take())
    }

    @kotlin.test.Test
    fun rememberedClientsSurviveRestartAndRevokeSeparately() {
        val root =
            java.util.prefs.Preferences.userRoot()
                .node("org/basadrito-tests/" + java.util.UUID.randomUUID())
        try {
            val first = McpGrants(root, "one")
            val codex = first.issue("Codex")
            val second = first.issue("Editor")
            assertNull(McpGrants(root, "two").match(codex.secret))
            val access = McpGrants(root, "one")
            var prompts = 0
            var clients = access.clients()
            val list = """{"jsonrpc":"2.0","method":"tools/list","id":2}"""
            fun server() =
                LocalMcpServer(
                    0,
                    { true },
                    {
                        prompts++
                        false
                    },
                    { clients = it },
                    { McpTools(store) },
                    access,
                )
            server().use { server ->
                server.post(init.replace("test", "Codex"), 401)
                server.post(init, 401, bearer = "invalid")
                java.net.Socket("127.0.0.1", server.address.port).use { socket ->
                    socket.soTimeout = 5000
                    socket
                        .getOutputStream()
                        .write(
                            ("POST /mcp HTTP/1.1\r\nHost: 127.0.0.1:${server.address.port}\r\n" +
                                    "Origin: https://example.invalid\r\nContent-Length: 0\r\n\r\n")
                                .toByteArray()
                        )
                    assertContains(socket.getInputStream().bufferedReader().readLine(), "403")
                }
                server.post(init, bearer = codex.secret)
                val original = sid
                server.post(list, 403)
                server.post(list, 403, bearer = second.secret)
                server.post(list, bearer = codex.secret)
                sid = null
                server.post(init, bearer = second.secret)
                val editor = sid
                sid = null
                server.post(init, bearer = codex.secret)
                assertEquals(2, clients.single { it.name == "Codex" }.sessions)
                assertEquals(1, clients.single { it.name == "Editor" }.sessions)
                sid = original
                assertContains(server.post(list, bearer = codex.secret), "tareas")
                access.setTools(codex.id, setOf("cursos"))
                assertEquals(setOf("cursos"), McpGrants(root, "one").allowed(codex.id))
                assertTrue(
                    !server.post(list, bearer = codex.secret).contains(""""name":"tareas"""")
                )
                val denied =
                    """{"jsonrpc":"2.0","id":42,"method":"tools/call","params":{"name":"tareas","arguments":{}}}"""
                assertContains(server.post(denied, bearer = codex.secret), "-32602")
                sid = editor
                assertContains(server.post(list, bearer = second.secret), "tareas")
                sid = original
                access.setTools(codex.id, setOf("tareas"))
                assertContains(server.post(list, bearer = codex.secret), "tareas")
                access.revoke(codex.id)
                server.disconnect(codex.id)
                server.post(list, 401, bearer = codex.secret)
                sid = editor
                server.post(list, bearer = second.secret)
                assertEquals("Editor", clients.single().name)
            }
            sid = null
            server().use { it.post(init, bearer = second.secret) }
            assertEquals(0, prompts)
            assertNull(McpGrants(root, "one").match(codex.secret))
            sid = null
            server().use { it.post(init, 403) }
            assertEquals(1, prompts)
        } finally {
            root.removeNode()
        }
    }
}
