package org.basadrito.app

import java.io.StringReader
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ChatGptOAuthProtocolTest {
    @Test
    fun officialLoopbackAndPkce() {
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", ChatGptOAuthProtocol.challenge(verifier))
        val url = ChatGptOAuthProtocol.authorizeUrl(null, "urn:uuid:test", "http://127.0.0.1:1455/auth/callback", "state", "nonce", verifier)
        assertTrue(url.startsWith(ChatGptOAuthProtocol.AUTHORIZE))
        assertTrue("client_id=dynamic_agent_client" in url && "code_challenge_method=S256" in url)
        assertTrue("redirect_uri=http%3A%2F%2F127.0.0.1%3A1455%2Fauth%2Fcallback" in url)
    }

    @Test
    fun callbackRejectsWrongStateDuplicatesAndChangedClient() {
        val prefix = "/auth/callback?code=one-time&client_id=oaiapp_example"
        assertNull(ChatGptOAuthProtocol.callback("$prefix&state=wrong", "right", null))
        assertNull(ChatGptOAuthProtocol.callback("$prefix&state=right&state=right", "right", null))
        assertNull(ChatGptOAuthProtocol.callback("$prefix&state=right", "right", "oaiapp_other"))
        assertEquals(ChatGptOAuthProtocol.Callback.Approved("one-time", "oaiapp_example"),
            ChatGptOAuthProtocol.callback("$prefix&state=right", "right", null))
        assertEquals(ChatGptOAuthProtocol.Callback.Denied,
            ChatGptOAuthProtocol.callback("/auth/callback?error=access_denied&state=right", "right", null))
    }

    @Test
    fun identityAloneDoesNotGrantPlanUsage() {
        assertFalse(ChatGptOAuthProtocol.permitsPlanUse("openid profile email"))
        assertFalse(ChatGptOAuthProtocol.permitsPlanUse("openid chatgpt.tokens.use.direct"))
        assertTrue(ChatGptOAuthProtocol.permitsPlanUse("openid resource.invoke chatgpt.tokens.use.direct"))
    }

    @Test
    fun validatesSignatureNonceAndReturningSubject() {
        val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val key = pair.public as RSAPublicKey
        val keys = JSONObject().put("keys", JSONArray().put(JSONObject()
            .put("kty", "RSA").put("kid", "local").put("alg", "RS256")
            .put("n", ChatGptOAuthProtocol.encode(key.modulus.toByteArray()))
            .put("e", ChatGptOAuthProtocol.encode(key.publicExponent.toByteArray()))))
        val header = JSONObject().put("alg", "RS256").put("kid", "local")
        val payload = JSONObject().put("iss", ChatGptOAuthProtocol.ISSUER).put("aud", "oaiapp_fixture")
            .put("nonce", "nonce").put("sub", "local-subject").put("exp", 1100)
        val signed = "${ChatGptOAuthProtocol.encode(header.toString().toByteArray())}.${ChatGptOAuthProtocol.encode(payload.toString().toByteArray())}"
        val signature = Signature.getInstance("SHA256withRSA").run {
            initSign(pair.private)
            update(signed.toByteArray())
            sign()
        }
        val jwt = "$signed.${ChatGptOAuthProtocol.encode(signature)}"
        assertEquals("local-subject", ChatGptOAuthProtocol.verifiedSubject(jwt, keys, "oaiapp_fixture", "nonce", 1000, "local-subject"))
        assertThrows(IllegalArgumentException::class.java) {
            ChatGptOAuthProtocol.verifiedSubject(jwt, keys, "oaiapp_fixture", "other-nonce", 1000, null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            ChatGptOAuthProtocol.verifiedSubject(jwt, keys, "oaiapp_fixture", "nonce", 1000, "other-user")
        }
        signature[0] = (signature[0].toInt() xor 1).toByte()
        assertThrows(IllegalArgumentException::class.java) {
            ChatGptOAuthProtocol.verifiedSubject("$signed.${ChatGptOAuthProtocol.encode(signature)}", keys, "oaiapp_fixture", "nonce", 1000, null)
        }
    }

    @Test
    fun onlyCompletedStreamsBecomeChatMessages() {
        val first = "data: {\"type\":\"response.output_text.delta\",\"delta\":\"Hola\"}\n\n"
        val completed = "data: {\"type\":\"response.completed\"}\n\n"
        assertEquals("Hola", ChatGptOAuthProtocol.completedText(StringReader(first + completed)))
        assertThrows(java.io.IOException::class.java) {
            ChatGptOAuthProtocol.completedText(StringReader(first))
        }
    }
}
