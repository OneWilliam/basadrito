package org.basadrito.app.feature.tools

import kotlin.test.*
import kotlinx.coroutines.test.runTest

class ConsultantModesTest {
    private class Platform : ConsultantModePlatform {
        val preferences = mutableMapOf<String, String>()
        val sent = mutableListOf<String>()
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
}
