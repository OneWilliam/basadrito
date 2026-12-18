package org.basadrito.app.data.repository

import org.basadrito.app.data.http.apiCall
import org.basadrito.app.data.moodle.moodleIntroText
import org.basadrito.app.data.session.AcademicSession
import org.basadrito.app.domain.auth.AccessMode

/** Hilo con mensajes sin leer, tal como lo necesita un aviso local. */
data class WatchedThread(
    val peerId: Int,
    val peerName: String,
    val unread: Int,
    val preview: String,
)

/** Resumen de mensajes sin leer de la cuenta activa. */
data class WatchedMessages(
    val accountId: String,
    val totalUnread: Int,
    val threads: List<WatchedThread>,
)

/**
 * Consulta ligera de mensajes para avisos en segundo plano (WorkManager o servicio en primer
 * plano). Solo lee: el contador de no leídos y, únicamente si hay alguno, las conversaciones para
 * saber quién escribió. No marca nada como leído ni modifica datos en Moodle.
 */
class MessageWatcher(private val session: AcademicSession) {
    fun hasSession(): Boolean = session.authenticated() != null

    suspend fun check(): Result<WatchedMessages> = apiCall {
        val connection = requireNotNull(session.authenticated()) { "Sin sesión activa." }
        require(connection.mode != AccessMode.LOCAL_ONLY) { "La sesión es solo local." }
        val moodle = requireNotNull(connection.moodle) { "Sin sesión de Moodle." }
        val accountId = requireNotNull(connection.account?.id?.value) { "Sin cuenta activa." }
        val counts = connection.clients.moodle.api.unreadConversationCounts(moodle)
        val total = counts.total
        val threads =
            if (total > 0) {
                connection.clients.moodle.api
                    .conversations(moodle, 0)
                    .conversations
                    .mapNotNull { thread ->
                        val peer =
                            thread.members.firstOrNull { it.id > 0 && it.id != moodle.userId }
                                ?: return@mapNotNull null
                        if (thread.unreadcount <= 0) return@mapNotNull null
                        WatchedThread(
                            peerId = peer.id,
                            peerName = peer.fullname,
                            unread = thread.unreadcount,
                            preview =
                                moodleIntroText(thread.messages.firstOrNull()?.text.orEmpty()),
                        )
                    }
            } else emptyList()
        session.requireCurrent(connection)
        WatchedMessages(accountId, total, threads)
    }
}
