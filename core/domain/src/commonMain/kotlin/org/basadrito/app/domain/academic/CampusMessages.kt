package org.basadrito.app.domain.academic

data class CampusPerson(
    val id: Int,
    val name: String,
    val role: String = "",
    val photo: String? = null,
    val description: String = "",
    val canMessage: Boolean = true,
)

data class CampusMessage(val id: Long, val mine: Boolean, val body: String, val timestamp: Long)

data class CampusThread(val person: CampusPerson, val preview: String, val unread: Int)

interface CampusMessages {
    suspend fun search(name: String): Result<List<CampusPerson>> = Result.success(emptyList())
    suspend fun people(course: Int): Result<List<CampusPerson>>

    suspend fun recent(offset: Int): Result<List<CampusThread>>

    suspend fun history(peer: Int, offset: Int): Result<List<CampusMessage>>

    suspend fun send(peer: Int, text: String): Result<Unit>

    suspend fun avatar(url: String): Result<ByteArray>
}
