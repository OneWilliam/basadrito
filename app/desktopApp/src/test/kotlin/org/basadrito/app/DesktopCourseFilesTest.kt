package org.basadrito.app

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.basadrito.app.domain.auth.AccountId
import org.basadrito.app.domain.auth.AccountIdentity
import org.basadrito.app.domain.auth.UniversityCode

class DesktopCourseFilesTest {
    @Test
    fun filesAndDeletionJournalRemainIsolatedByAccount() = runBlocking {
        val root = Files.createTempDirectory("basadrito-test-").toFile()
        val files = DesktopCourseFiles(root)
        val first = AccountIdentity(AccountId("account-a"), UniversityCode("2099-000001"))
        val second = AccountIdentity(AccountId("account-b"), UniversityCode("2099-000002"))
        try {
            val a =
                files.save(first.id.value, 1, "one.txt", "text/plain") { write ->
                    write("first".encodeToByteArray())
                    Result.success(Unit)
                }
            val b =
                files.save(second.id.value, 1, "two.txt", "text/plain") { write ->
                    write("second".encodeToByteArray())
                    Result.success(Unit)
                }
            files.markPending(first)
            assertEquals(listOf(first), DesktopCourseFiles(root).pending().map { it.account })
            files.delete(first.id)
            files.clearPending(first.id)
            assertFalse(root.resolve("course-downloads/account-a/1/${a.id}").exists())
            assertEquals("second", root.resolve("course-downloads/account-b/1/${b.id}").readText())
            assertTrue(files.pending().isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun failedTransferRemovesTemporaryFile() = runBlocking {
        val root = Files.createTempDirectory("basadrito-test-").toFile()
        try {
            val result = runCatching {
                DesktopCourseFiles(root).save("account-a", 1, "one.txt", "text/plain") { write ->
                    write("partial".encodeToByteArray())
                    Result.failure(IllegalStateException("fixture"))
                }
            }
            assertTrue(result.isFailure)
            assertTrue(root.resolve("course-downloads/account-a/1").listFiles().orEmpty().isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }
}
