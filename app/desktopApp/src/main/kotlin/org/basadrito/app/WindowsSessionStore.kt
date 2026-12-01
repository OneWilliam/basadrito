package org.basadrito.app

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.basadrito.app.data.http.AppJson
import org.basadrito.app.data.session.SavedSession
import org.basadrito.app.data.session.SessionStore

/** Stores only a CNG-protected session; plaintext and passwords are never written to disk. */
internal class WindowsSessionStore(private val directory: File) : SessionStore {
    private val file = File(directory, "academic-session.cng")
    private val lock = Any()

    override suspend fun load(): SavedSession? =
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                if (!file.exists()) return@synchronized null
                require(file.length() in 1..MAX_SIZE)
                val plain = WindowsSecretProtection.unprotect(file.readBytes())
                try {
                    AppJson.decodeFromString<SavedSession>(plain.decodeToString()).also {
                        require(
                            it.version == 1 && it.moodle.userId > 0 && it.moodle.token.isNotBlank()
                        )
                    }
                } finally {
                    plain.fill(0)
                }
            }
        }

    override suspend fun save(session: SavedSession, isCurrent: () -> Boolean): Boolean =
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                if (!isCurrent()) return@synchronized false
                Files.createDirectories(directory.toPath())
                val plain =
                    AppJson.encodeToString(SavedSession.serializer(), session).encodeToByteArray()
                val encrypted =
                    try {
                        WindowsSecretProtection.protect(plain)
                    } finally {
                        plain.fill(0)
                    }
                require(encrypted.size <= MAX_SIZE)
                val temp = Files.createTempFile(directory.toPath(), "session-", ".tmp")
                try {
                    Files.write(temp, encrypted)
                    if (!isCurrent()) return@synchronized false
                    Files.move(
                        temp,
                        file.toPath(),
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING,
                    )
                    true
                } finally {
                    Files.deleteIfExists(temp)
                }
            }
        }

    override fun clear(isCurrent: () -> Boolean) =
        synchronized(lock) {
            if (isCurrent()) Files.deleteIfExists(file.toPath())
            Unit
        }

    private companion object {
        const val MAX_SIZE = 512 * 1024L
    }
}
