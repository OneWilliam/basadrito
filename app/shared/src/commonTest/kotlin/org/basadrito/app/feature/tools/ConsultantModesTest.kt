package org.basadrito.app.feature.tools

import kotlin.test.*
import kotlinx.coroutines.test.runTest

class ConsultantModesTest {
    private class Platform : ConsultantModePlatform {
        val preferences = mutableMapOf<String, String>()
        val sent = mutableListOf<String>()
        val sentToChatGpt = mutableListOf<String>()
        var eligible = false
        private var session = false
        override val supportsChatGpt = true
        override fun hasChatGptSession(scope: String) = session
        override suspend fun connectChatGpt(scope: String): ConsultantChatGptConnection {
            session = eligible
            return ConsultantChatGptConnection(session, "Fixture")
        }
        override fun endChatGptSession(scope: String) { session = false }
        override suspend fun askChatGpt(scope: String, question: String): String {
            sentToChatGpt += question
            return "Respuesta de ChatGPT de prueba"
        }
        override fun readMode(scope: String) = preferences[scope]
        override fun writeMode(scope: String, mode: String) { preferences[scope] = mode }
        override suspend fun askGemini(apiKey: String, question: String): String {
            sent += question
            return "Respuesta de prueba"
        }
    }

    @Test fun preferenceNeverStoresKeyAndStaysScoped() {
        val platform = Platform()
        val state = ConsultantModes(platform, "account-a")
        assertNull(state.mode)
        assertTrue(state.chooseByok("test_value_valid_format_only"))
        assertEquals(mapOf("account-a" to "BYOK"), platform.preferences)
        assertFalse(ConsultantModes(platform, "account-a").ready)
        assertNull(ConsultantModes(platform, "account-b").mode)
    }

    @Test fun consentCanOnlyBeUsedOnceAndRejectsIdentifiers() = runTest {
        val platform = Platform()
        val state = ConsultantModes(platform, "account-a")
        state.chooseByok("test_value_valid_format_only")
        state.confirm("¿Qué es un índice?")
        assertTrue(platform.sent.isEmpty())
        val approved = assertNotNull(state.authorize())
        assertNull(state.authorize())
        assertEquals("Respuesta de prueba", state.askExternal(approved))
        state.askExternal(approved)
        state.confirm("Escribe al correo usuario@example.com")
        assertNull(state.authorize())
        assertEquals(listOf("¿Qué es un índice?"), platform.sent)
    }

    @Test fun changingKeyInvalidatesQueuedConsent() = runTest {
        val platform = Platform()
        val state = ConsultantModes(platform, "account-a")
        state.chooseByok("test_value_valid_format_only")
        state.confirm("¿Qué es un índice?")
        val approved = assertNotNull(state.authorize())
        state.chooseByok("a_different_test_key_value")
        state.askExternal(approved)
        assertTrue(platform.sent.isEmpty())
    }

    @Test fun academicQueriesAreRoutedLocally() {
        assertTrue(consultantQuestionStaysLocal("¿Cuáles son mis NOTAS?"))
        assertTrue(consultantQuestionStaysLocal("PDF de la semana 3"))
        assertTrue(consultantQuestionStaysLocal("¿Dónde me matriculo?"))
        assertFalse(consultantQuestionStaysLocal("¿Qué es un índice?"))
    }

    @Test fun chatGptNeedsPlanConsentAndDoesNotFallBackToAnotherProvider() = runTest {
        val platform = Platform()
        val state = ConsultantModes(platform, "account-a")
        state.chooseBasic()
        assertFalse(state.connectChatGpt().ready)
        assertEquals(ConsultantMode.BASIC, state.mode)
        platform.eligible = true
        assertTrue(state.connectChatGpt().ready)
        assertEquals(ConsultantMode.CHATGPT, state.mode)
        state.confirm("¿Cómo funciona un árbol AVL?")
        assertTrue(platform.sentToChatGpt.isEmpty())
        val approved = assertNotNull(state.authorize())
        assertEquals("Respuesta de ChatGPT de prueba", state.askExternal(approved))
        assertTrue(platform.sent.isEmpty())
        state.endScreenSession()
        assertFalse(state.ready)
        assertEquals(1, platform.sentToChatGpt.size)
    }

    @Test fun routerRequiresExplicitPaymentAndSendsOnlySelectedContext() = runTest {
        val platform = Platform()
        val router = object : ConsultantModePlatform by platform {
            override val supportsRouter = true
            override suspend fun routerConnected(scope: String) = scope == "a"
            override suspend fun askRouter(scope: String, question: String, model: String): String {
                platform.sent += question
                return model
            }
            override suspend fun askRouterTools(
                scope: String, question: String, model: String,
                tools: List<ConsultantToolSpec>, resolve: suspend (String) -> String?,
                report: (String) -> Unit,
            ): String {
                assertTrue(tools.any { it.name == "archivos" })
                report("prueba · 42 tokens · 0 créditos")
                platform.sent += question
                return model
            }
        }
        val modes = ConsultantModes(router, "a")
        assertFalse(modes.chooseRouter("provider/paid", false).ready)
        assertTrue(modes.chooseRouter(FREE_ROUTER, false).ready)
        modes.confirm("Prioriza mis tareas", mapOf("Notas" to "Nota 12", "Tareas" to "Ensayo", "Privado" to "x@y.org"))
        assertFalse("Privado" in modes.contextOptions)
        val grant = assertNotNull(modes.authorize(setOf("Tareas", "Privado")))
        assertEquals(FREE_ROUTER, modes.askExternal(grant))
        assertEquals("prueba · 42 tokens · 0 créditos", modes.lastUsage)
        assertTrue("Ensayo" in platform.sent.single())
        assertFalse("Nota 12" in platform.sent.single())
        assertFalse("x@y.org" in platform.sent.single())
        assertTrue(modes.chooseRouter("provider/paid", true).ready)
        assertEquals(FREE_ROUTER, ConsultantModes(router, "a").routerModel)
        assertFalse(ConsultantModes(router, "b").ready)
    }
}
