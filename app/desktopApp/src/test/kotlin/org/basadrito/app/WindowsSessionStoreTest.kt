package org.basadrito.app

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.basadrito.app.data.moodle.dto.MoodleSession
import org.basadrito.app.data.session.SavedSession

class WindowsSessionStoreTest {
    @Test
    fun encryptedSessionRoundTripsAndHonorsClearGuard() = runBlocking {
        if (!System.getProperty("os.name").startsWith("Windows", ignoreCase = true))
            return@runBlocking
        val directory = Files.createTempDirectory("basadrito-session-test-").toFile()
        try {
            val store = WindowsSessionStore(directory)
            val session =
                SavedSession(
                    MoodleSession("fixture-secret", 123),
                    emptyList(),
                    universityCode = "2099-000001",
                )
            assertFalse(store.save(session) { false })
            assertNull(store.load())
            assertTrue(store.save(session) { true })
            assertFalse(
                directory
                    .resolve("academic-session.cng")
                    .readBytes()
                    .decodeToString()
                    .contains("fixture-secret")
            )
            assertEquals(session, WindowsSessionStore(directory).load())
            store.clear { false }
            assertEquals(session, store.load())
            val file = directory.resolve("academic-session.cng")
            file.writeBytes(
                file.readBytes().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
            )
            assertFailsWith<Exception> { store.load() }
            store.clear()
            assertNull(store.load())
        } finally {
            directory.deleteRecursively()
        }
    }
}
