package org.basadrito.app.data.repository

import org.basadrito.app.data.http.apiCall
import org.basadrito.app.data.moodle.MoodleClient
import org.basadrito.app.data.moodle.dto.MoodleSession
import org.basadrito.app.data.moodle.moodleIntroText
import org.basadrito.app.data.session.AcademicSession
import org.basadrito.app.domain.academic.*
import org.basadrito.app.domain.auth.AccessMode

internal class MoodleMessages(private val session: AcademicSession, private val account: String) :
    CampusMessages {
    private suspend fun <T> query(block: suspend MoodleClient.(MoodleSession) -> T): Result<T> =
        apiCall {
            val connection = requireNotNull(session.authenticated())
            check(
                connection.account?.id?.value == account && connection.mode != AccessMode.LOCAL_ONLY
            )
            val result = connection.clients.moodle.api.block(requireNotNull(connection.moodle))
            session.requireCurrent(connection)
            result
        }

    override suspend fun search(name: String) = query { me ->
        searchContacts(me, name.trim())
            .asSequence()
            .filter { it.id > 0 && it.id != me.userId && it.fullname.isNotBlank() }
            .distinctBy { it.id }
            .map { CampusPerson(it.id, it.fullname, photo = it.profileimageurlsmall ?: it.profileimageurl,
                canMessage = it.canmessage != false) }
            .toList()
    }

    override suspend fun people(course: Int) = query { me ->
        getEnrolledUsers(me.token, course)
            .getOrThrow()
            .filter { it.id > 0 }
            .distinctBy { it.id }
            .sortedByDescending { user -> user.roles.any { it.isTeacher } }
            .map { user ->
                val role =
                    user.roles.firstOrNull { it.isTeacher }?.let { "Docente" }
                        ?: user.roles.firstOrNull()?.name?.takeIf { it.isNotBlank() }
                        ?: "Participante"
                CampusPerson(
                    user.id,
                    user.fullname,
                    if (user.id == me.userId) "Tú" else role,
                    user.profileimageurlsmall ?: user.profileimageurl,
                    moodleIntroText(user.description),
                    user.id != me.userId,
                )
            }
    }

    override suspend fun recent(offset: Int) = query { me ->
        conversations(me, offset).conversations.mapNotNull { thread ->
            val peer =
                thread.members.firstOrNull { it.id > 0 && it.id != me.userId }
                    ?: return@mapNotNull null
            CampusThread(
                CampusPerson(
                    peer.id,
                    peer.fullname,
                    photo = peer.profileimageurlsmall ?: peer.profileimageurl,
                    canMessage = peer.canmessage != false,
                ),
                moodleIntroText(thread.messages.firstOrNull()?.text.orEmpty()),
                thread.unreadcount,
            )
        }
    }

    override suspend fun history(peer: Int, offset: Int) = query { me ->
        history(me, peer, offset)
            .messages
            .filter { it.useridfrom == me.userId || it.useridfrom == peer }
            .map {
                CampusMessage(
                    it.id,
                    it.useridfrom == me.userId,
                    moodleIntroText(it.text),
                    it.timecreated,
                )
            }
            .sortedByDescending { it.timestamp }
    }

    override suspend fun send(peer: Int, text: String) = query { sendMessage(it, peer, text) }

    override suspend fun avatar(url: String) = query { me ->
        val bytes = ByteArray(256 * 1024)
        var size = 0
        streamFile(me.token, url) { chunk ->
                require(size + chunk.size <= bytes.size)
                chunk.copyInto(bytes, size)
                size += chunk.size
            }
            .getOrThrow()
        bytes.copyOf(size)
    }
}
