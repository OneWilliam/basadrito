package org.basadrito.app.data

import kotlin.test.*
import kotlinx.coroutines.test.runTest
import org.basadrito.app.data.moodle.dto.*
import org.basadrito.app.data.repository.canConfirmDraft
import org.basadrito.app.data.repository.confirmOnce

class ConfirmSubmissionTest {
    @Test
    fun submissionDoesNotRequireEditing() {
        val area = SubmissionFileArea(files = listOf(MoodleFile(filename = "archivo.pdf")))
        val draft =
            Submission(
                status = "draft",
                plugins = listOf(SubmissionPlugin(type = "file", fileAreas = listOf(area))),
            )
        val attempt = LastAttempt(draft, canEdit = false, canSubmit = true)
        assertTrue(attempt.canConfirmDraft())
        assertFalse(attempt.copy(canSubmit = false).canConfirmDraft())
        assertFalse(attempt.copy(graded = true).canConfirmDraft())
        assertFalse(attempt.copy(submission = draft.copy(plugins = emptyList())).canConfirmDraft())
        assertFalse(attempt.copy(submission = draft.copy(status = "submitted")).canConfirmDraft())
    }

    @Test
    fun lostResponseOnlyChecksStatus() = runTest {
        var count = 0
        confirmOnce(
            {
                count++
                Result.failure(Exception())
            },
            { Result.success("submitted") },
        )
        assertEquals(1, count)
        assertFailsWith<IllegalStateException> {
            confirmOnce({ Result.success(Unit) }, { Result.success("draft") })
        }
    }
}
