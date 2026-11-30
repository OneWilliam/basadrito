package org.basadrito.app

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.basadrito.app.domain.auth.AccountId
import org.basadrito.app.domain.auth.AccountIdentity
import org.basadrito.app.domain.auth.UniversityCode
import org.junit.Assert.*
import org.junit.Test

class AndroidCourseFilesTest {
    @Test
    fun streamedChunksAreSavedAndCanBeDiscarded() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val account = AccountId(UUID.randomUUID().toString())
        val files = AndroidCourseFiles(context)
        try {
            val saved =
                files.save(account.value, 1, "sample.txt", "text/plain") { write ->
                    write("primer ".encodeToByteArray())
                    write("bloque".encodeToByteArray())
                    Result.success(Unit)
                }
            val target = File(context.filesDir, "course-downloads/${account.value}/1/${saved.id}")
            assertEquals("primer bloque", target.readText())
            files.discard(account.value, 1, saved)
            assertFalse(target.exists())
        } finally {
            files.delete(account)
        }
    }

    @Test
    fun pendingDeletionSurvivesNewAdapterAndCanBeCleared() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val account =
            AccountIdentity(AccountId(UUID.randomUUID().toString()), UniversityCode("2099-000001"))
        val files = AndroidCourseFiles(context)
        try {
            files.markPending(account)
            assertTrue(AndroidCourseFiles(context).pending().any { it.account == account })
            AndroidCourseFiles(context).clearPending(account.id)
            assertFalse(files.pending().any { it.account.id == account.id })
        } finally {
            files.clearPending(account.id)
        }
    }

    @Test
    fun failedSourceRemovesItsTemporaryFile() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val account = AccountId(UUID.randomUUID().toString())
        val files = AndroidCourseFiles(context)
        try {
            val result = runCatching {
                files.save(account.value, 1, "sample.txt", "text/plain") { write ->
                    write("sample".encodeToByteArray())
                    Result.failure(IllegalStateException("fixture"))
                }
            }
            assertTrue(result.exceptionOrNull() is IllegalStateException)
            val directory = File(context.filesDir, "course-downloads/${account.value}/1")
            assertTrue(directory.listFiles().orEmpty().isEmpty())
        } finally {
            files.delete(account)
        }
    }

    @Test
    fun cancelledDownloadRemovesItsTemporaryFile() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val account = AccountId(UUID.randomUUID().toString())
        val files = AndroidCourseFiles(context)
        val writing = CompletableDeferred<Unit>()
        try {
            val job = launch {
                files.save(account.value, 1, "sample.txt", "text/plain") { write ->
                    write("partial".encodeToByteArray())
                    writing.complete(Unit)
                    CompletableDeferred<Unit>().await()
                    Result.success(Unit)
                }
            }
            withTimeout(10_000) { writing.await() }
            job.cancelAndJoin()
            val directory = File(context.filesDir, "course-downloads/${account.value}/1")
            assertTrue(directory.listFiles().orEmpty().isEmpty())
        } finally {
            files.delete(account)
        }
    }

    @Test
    fun cancellationAtEndOfTransferLeavesNoPromotedFile() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val account = AccountId(UUID.randomUUID().toString())
        val files = AndroidCourseFiles(context)
        try {
            val job = launch {
                files.save(account.value, 1, "sample.txt", "text/plain") { write ->
                    write("complete".encodeToByteArray())
                    currentCoroutineContext().cancel()
                    Result.success(Unit)
                }
            }
            job.join()
            assertTrue(job.isCancelled)
            val directory = File(context.filesDir, "course-downloads/${account.value}/1")
            assertTrue(directory.listFiles().orEmpty().isEmpty())
        } finally {
            files.delete(account)
        }
    }

    @Test
    fun deletionWaitsForDownloadAndRemovesCompletedFile() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val account = AccountId(UUID.randomUUID().toString())
        val files = AndroidCourseFiles(context)
        val writing = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        try {
            val download = async {
                files.save(account.value, 1, "sample.txt", "text/plain") { write ->
                    write("partial".encodeToByteArray())
                    writing.complete(Unit)
                    finish.await()
                    Result.success(Unit)
                }
            }
            withTimeout(10_000) { writing.await() }
            val deleting = async(start = CoroutineStart.UNDISPATCHED) { files.delete(account) }
            assertFalse(deleting.isCompleted)
            finish.complete(Unit)
            val saved = withTimeout(10_000) { download.await() }
            withTimeout(10_000) { deleting.await() }
            assertFalse(
                File(context.filesDir, "course-downloads/${account.value}/1/${saved.id}").exists()
            )
        } finally {
            finish.complete(Unit)
            files.delete(account)
        }
    }
}
