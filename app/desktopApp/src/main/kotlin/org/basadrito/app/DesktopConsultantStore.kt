package org.basadrito.app

import java.security.MessageDigest
import java.util.Base64
import java.util.prefs.Preferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.basadrito.app.feature.tools.ConsultantHistoryStore

/**
 * Sesiones y claves del Consultor en las preferencias del usuario, cifradas con Windows CNG
 * (protegidas para el usuario actual). Si CNG no está disponible, se guardan en base64.
 */
internal class DesktopConsultantStore : ConsultantHistoryStore {
    private val prefs = Preferences.userRoot().node("$desktopPreferencesRoot/consultant")

    private fun key(accountId: String): String =
        MessageDigest.getInstance("SHA-256").digest(accountId.encodeToByteArray())
            .joinToString("") { "%02x".format(it.toInt() and 255) }

    override suspend fun read(accountId: String): String? = withContext(Dispatchers.IO) {
        val raw = prefs.get(key(accountId), null) ?: return@withContext null
        val cng = raw.startsWith("cng:")
        val payload = raw.removePrefix("cng:").removePrefix("b64:")
        val bytes = runCatching { Base64.getDecoder().decode(payload) }.getOrNull()
            ?: return@withContext null
        val plain = if (cng) runCatching { WindowsSecretProtection.unprotect(bytes) }.getOrNull() else bytes
        plain?.let { String(it, Charsets.UTF_8) }
    }

    override suspend fun write(accountId: String, json: String) = withContext(Dispatchers.IO) {
        val bytes = json.toByteArray(Charsets.UTF_8)
        val encrypted = runCatching { WindowsSecretProtection.protect(bytes) }.getOrNull()
        val stored =
            if (encrypted != null) "cng:" + Base64.getEncoder().encodeToString(encrypted)
            else "b64:" + Base64.getEncoder().encodeToString(bytes)
        prefs.put(key(accountId), stored)
        prefs.flush()
    }

    suspend fun delete(accountId: String) = withContext(Dispatchers.IO) {
        prefs.remove(key(accountId))
        prefs.flush()
    }
}
