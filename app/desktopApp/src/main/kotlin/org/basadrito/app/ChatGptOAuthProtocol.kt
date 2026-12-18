package org.basadrito.app

import java.io.IOException
import java.io.Reader
import java.math.BigInteger
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.RSAPublicKeySpec
import kotlin.io.encoding.Base64
import org.json.JSONArray
import org.json.JSONObject

internal object ChatGptOAuthProtocol {
    const val ISSUER = "https://auth.openai.com"
    const val AUTHORIZE = "$ISSUER/api/accounts/authorize"
    const val TOKEN = "$ISSUER/api/accounts/oauth/token"
    const val JWKS = "$ISSUER/.well-known/jwks.json"
    const val RESOURCE = "https://api.openai.com/v1"
    const val DYNAMIC_CLIENT = "dynamic_agent_client"
    const val CALLBACK_PATH = "/auth/callback"
    private val planScopes = setOf("resource.invoke", "chatgpt.tokens.use.direct")
    private val issuedId = Regex("oaiapp_[A-Za-z0-9_-]{1,120}")

    fun encode(bytes: ByteArray): String = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(bytes)
    private fun decode(value: String): ByteArray = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL).decode(value)
    fun challenge(verifier: String): String = encode(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))

    fun form(values: Map<String, String>): String =
        values.entries.joinToString("&") { (key, value) ->
            "${URLEncoder.encode(key, "UTF-8")}=${URLEncoder.encode(value, "UTF-8")}"
        }

    fun authorizeUrl(clientId: String?, host: String, callback: String, state: String, nonce: String, verifier: String, requestConsent: Boolean = false): String =
        "$AUTHORIZE?${form(buildMap {
            put("client_id", clientId ?: DYNAMIC_CLIENT)
            if (clientId == null) put("agent_name_hint", "Basadrito")
            put("ext_agent_host_id", host)
            put("response_type", "code")
            put("redirect_uri", callback)
            put("scope", "openid profile email offline_access resource.invoke chatgpt.tokens.use.direct")
            put("resource", RESOURCE)
            put("state", state)
            put("nonce", nonce)
            if (requestConsent && clientId != null) put("prompt", "consent")
            put("code_challenge_method", "S256")
            put("code_challenge", challenge(verifier))
        })}"

    internal sealed interface Callback {
        data object Denied : Callback
        data class Approved(val code: String, val clientId: String) : Callback
    }

    /** Invalid/unrelated loopback requests must not consume the authorization attempt. */
    fun callback(target: String, state: String, priorClient: String?): Callback? {
        val uri = runCatching { URI(target) }.getOrNull() ?: return null
        if (uri.isAbsolute || uri.rawAuthority != null || uri.rawPath != CALLBACK_PATH || uri.rawFragment != null) return null
        val values = linkedMapOf<String, String>()
        for (part in uri.rawQuery?.split('&') ?: return null) {
            val name = part.substringBefore('=')
            val value = runCatching { URLDecoder.decode(part.substringAfter('=', ""), "UTF-8") }.getOrNull() ?: return null
            if (values.put(name, value) != null) return null
        }
        val receivedState = values["state"] ?: return null
        if (!MessageDigest.isEqual(receivedState.toByteArray(), state.toByteArray())) return null
        if ("error" in values) return Callback.Denied
        val returnedClient = values["client_id"]
        if (priorClient != null && returnedClient != null && returnedClient != priorClient) return null
        val client = (returnedClient ?: priorClient)?.takeIf(issuedId::matches) ?: return null
        val code = values["code"]?.takeIf { it.isNotBlank() && it.length <= 4096 } ?: return null
        return Callback.Approved(code, client)
    }

    fun permitsPlanUse(scope: String): Boolean = scope.split(Regex("\\s+")).toSet().containsAll(planScopes)

    fun verifiedSubject(jwt: String, jwks: JSONObject, clientId: String, nonce: String, now: Long, priorSubject: String?): String {
        val parts = jwt.split('.')
        require(parts.size == 3 && jwt.length <= 32768)
        val header = JSONObject(String(decode(parts[0]), Charsets.UTF_8))
        require(header.getString("alg") == "RS256" && !header.has("crit"))
        val kid = header.getString("kid")
        require(kid.isNotBlank())
        val keys = jwks.getJSONArray("keys")
        val jwk = (0 until keys.length()).mapNotNull(keys::optJSONObject).single {
            it.optString("kid") == kid && it.optString("kty") == "RSA" &&
                it.optString("use", "sig") == "sig" && it.optString("alg", "RS256") == "RS256"
        }
        val modulus = BigInteger(1, decode(jwk.getString("n")))
        val exponent = BigInteger(1, decode(jwk.getString("e")))
        require(modulus.bitLength() in 2048..8192 && exponent.bitLength() <= 32)
        val key = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(modulus, exponent))
        val verified = Signature.getInstance("SHA256withRSA").run {
            initVerify(key)
            update("${parts[0]}.${parts[1]}".toByteArray())
            verify(decode(parts[2]))
        }
        require(verified)
        val claims = JSONObject(String(decode(parts[1]), Charsets.UTF_8))
        require(claims.getString("iss") == ISSUER && claims.getString("nonce") == nonce)
        val audience = when (val aud = claims.get("aud")) {
            is String -> listOf(aud)
            is JSONArray -> (0 until aud.length()).map(aud::getString)
            else -> emptyList()
        }
        require(clientId in audience && (audience.size == 1 || claims.optString("azp") == clientId))
        require(!claims.has("azp") || claims.optString("azp") == clientId)
        require(claims.getLong("exp") > now && claims.optLong("nbf", now) <= now + 60)
        require(claims.optLong("iat", now) <= now + 60)
        val subject = claims.getString("sub")
        require(subject.isNotBlank() && (priorSubject == null || priorSubject == subject))
        return subject
    }

    /** Reads within size limits even if a server never terminates a line. */
    fun readLine(reader: Reader, limit: Int): String? {
        val line = StringBuilder()
        while (true) {
            val value = reader.read()
            if (value == -1) return if (line.isEmpty()) null else line.toString().trimEnd('\r')
            if (value == 10) return line.toString().trimEnd('\r')
            if (line.length >= limit) throw IOException("Line too long")
            line.append(value.toChar())
        }
    }

    fun completedText(reader: Reader, checkActive: () -> Unit = {}): String {
        val output = StringBuilder()
        val data = StringBuilder()
        var total = 0
        while (true) {
            checkActive()
            val line = readLine(reader, 262144) ?: break
            total += line.length + 1
            require(total <= 2097152)
            if (line.startsWith("data:")) {
                if (data.isNotEmpty()) data.append('\n')
                data.append(line.removePrefix("data:").removePrefix(" "))
                continue
            }
            if (line.isNotEmpty() || data.isEmpty()) continue
            val payload = data.toString()
            data.setLength(0)
            if (payload == "[DONE]") break
            val event = JSONObject(payload)
            when (event.optString("type")) {
                "response.output_text.delta", "response.refusal.delta" ->
                    output.append(event.optString("delta").take((4000 - output.length).coerceAtLeast(0)))
                "response.completed" -> return output.toString().trim().ifBlank { "ChatGPT no devolvió texto." }
                "response.failed", "response.incomplete", "error" -> throw IOException("Response not completed")
            }
        }
        throw IOException("Response stream ended without completion")
    }
}
