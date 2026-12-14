package org.basadrito.app.data

import io.ktor.client.engine.mock.*
import io.ktor.http.*
import io.ktor.http.content.OutgoingContent
import kotlin.test.*
import kotlinx.coroutines.test.runTest
import org.basadrito.app.data.http.createHttpClient
import org.basadrito.app.data.moodle.MoodleClient
import org.basadrito.app.data.moodle.MoodleQueryFailure
import org.basadrito.app.data.moodle.dto.MoodleSession

class MoodleMessagesTest {
    private val me = MoodleSession("fixture", 12)

    @Test
    fun conversationsAndOlderMessagesUseSeparateOffsets() = runTest {
        val client =
            createHttpClient(
                MockEngine { req ->
                    val form =
                        parseQueryString(
                            (req.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
                        )
                    val json =
                        when (form["wsfunction"]) {
                            "core_message_get_conversations" -> {
                                assertEquals("30", form["limitfrom"])
                                assertEquals("1", form["type"])
                                """{"conversations":[{"members":[{"id":7,"fullname":"Ana"}],"unreadcount":2}]}"""
                            }
                            "core_message_get_conversation_between_users" -> {
                                assertEquals("7", form["otheruserid"])
                                assertEquals("0", form["includecontactrequests"])
                                assertEquals("1", form["includeprivacyinfo"])
                                assertEquals("50", form["messageoffset"])
                                """{"messages":[{"id":9,"useridfrom":7,"text":"Hola","timecreated":42}]}"""
                            }
                            else -> error("Unexpected request")
                        }
                    respond(json, headers = headersOf(HttpHeaders.ContentType, "application/json"))
                }
            )
        try {
            val api = MoodleClient(client)
            assertEquals(
                "Ana",
                api.conversations(me, 30).conversations.single().members.single().fullname,
            )
            assertEquals("Hola", api.history(me, 7, 50).messages.single().text)
        } finally {
            client.close()
        }
    }

    @Test
    fun acceptsPositiveSendReceiptAfterHistoryFailure() = runTest {
        val client =
            createHttpClient(
                MockEngine { req ->
                    val form =
                        parseQueryString(
                            (req.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
                        )
                    val json =
                        when (form["wsfunction"]) {
                            "core_message_get_conversation_between_users" ->
                                """{"exception":"moodle_exception","errorcode":"invalidparameter","message":"invalid"}"""
                            "core_message_send_instant_messages" -> {
                                assertEquals("7", form["messages[0][touserid]"])
                                assertEquals("Hola", form["messages[0][text]"])
                                assertEquals("2", form["messages[0][textformat]"])
                                """[{"msgid":42,"errormessage":null}]"""
                            }
                            else -> error("Unexpected request")
                        }
                    respond(json, headers = headersOf(HttpHeaders.ContentType, "application/json"))
                }
            )
        try {
            val api = MoodleClient(client)
            assertFailsWith<MoodleQueryFailure> { api.history(me, 7, 0) }
            api.sendMessage(me, 7, "Hola")
        } finally {
            client.close()
        }
    }

    @Test
    fun distinguishesNewChatsFromDeniedAccessAndFailedDelivery() = runTest {
        val responses =
            listOf(
                    """{"exception":"moodle_exception","errorcode":"errorconversationdoesnotexist","message":"empty"}""",
                    """{"exception":"moodle_exception","errorcode":"accessexception","message":"blocked"}""",
                    """[{"msgid":-1,"errormessage":"blocked"}]""",
                )
                .iterator()
        val client =
            createHttpClient(
                MockEngine {
                    respond(
                        responses.next(),
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            )
        try {
            val api = MoodleClient(client)
            assertTrue(api.history(me, 7, 0).messages.isEmpty())
            assertFailsWith<MoodleQueryFailure> { api.history(me, 7, 0) }
            assertFailsWith<IllegalStateException> { api.sendMessage(me, 7, "Hola") }
        } finally {
            client.close()
        }
    }
}
