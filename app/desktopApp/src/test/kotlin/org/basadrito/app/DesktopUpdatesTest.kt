package org.basadrito.app

import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.*

class DesktopUpdatesTest {
    @Test
    fun acceptsOnlyProgressAndCompletionForCurrentRequest() = runBlocking {
        val directory = createTempDirectory().toFile()
        try {
            val seen = CompletableDeferred<Int>()
            val progress = directory.resolve("progress")
            val response = directory.resolve("response")
            progress.writeText("stale\n90\n")
            response.writeText("stale\ncurrent")
            withTimeout(10000) {
                val result = async { checkDesktopUpdate(directory) { seen.complete(it) } }
                val request = directory.resolve("request")
                while (!request.isFile) delay(10)
                val id = request.readText()
                progress.writeText("$id\n42\n")
                assertEquals(42, seen.await())
                response.writeText("$id\nready:0.1.0-beta.6")
                assertEquals("ready:0.1.0-beta.6", result.await())
            }
        } finally {
            directory.deleteRecursively()
        }
    }
}
