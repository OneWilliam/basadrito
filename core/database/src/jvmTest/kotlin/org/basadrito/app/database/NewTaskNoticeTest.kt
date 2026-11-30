package org.basadrito.app.database

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.basadrito.app.data.cache.AccountOwner
import org.basadrito.app.data.cache.MoodleIdentity
import org.basadrito.app.domain.academic.AcademicSection
import org.basadrito.app.domain.academic.AcademicSnapshot
import org.basadrito.app.domain.academic.AcademicTask
import org.basadrito.app.domain.academic.SubmissionState
import org.basadrito.app.domain.auth.UniversityCode

class NewTaskNoticeTest {
    @Test
    fun baselinePartialResponsesAndAccountIsolation() = runTest {
        val db =
            openAcademicDatabase(
                Files.createTempDirectory("basadrito-task-notices").resolve("db").toString()
            )
        try {
            val identities = RoomAccountIdentityStore(db)
            val a =
                AccountOwner(
                    identities
                        .resolve(
                            UniversityCode("2099-000001"),
                            MoodleIdentity("moodle:unjbg", 11),
                        ) {
                            true
                        }
                        .id
                )
            val b =
                AccountOwner(
                    identities
                        .resolve(
                            UniversityCode("2099-000002"),
                            MoodleIdentity("moodle:unjbg", 12),
                        ) {
                            true
                        }
                        .id
                )
            val cache = RoomAcademicCache(db)
            fun task(id: Int) =
                AcademicTask(id, 1, "Tarea $id", null, null, SubmissionState.NEW, false)
            fun snapshot(time: Long, ids: List<Int>, partial: Boolean = false) =
                AcademicSnapshot(
                    tasks = ids.map(::task),
                    tasksPartial = partial,
                    updatedAtMillis = mapOf(AcademicSection.TASKS to time),
                )
            cache.replace(a, snapshot(1, listOf(1))) { true }
            cache.replace(b, snapshot(1, listOf(8))) { true }
            assertTrue(cache.observeNewTasks(a).first().isEmpty())
            cache.replace(a, snapshot(2, listOf(1, 2), partial = true)) { true }
            assertTrue(cache.observeNewTasks(a).first().isEmpty())
            cache.replace(a, snapshot(3, listOf(1, 2, 3))) { true }
            assertEquals(listOf(2, 3), cache.observeNewTasks(a).first().map { it.id })
            assertTrue(cache.observeNewTasks(b).first().isEmpty())
            cache.acknowledgeNewTask(a, 2) { true }
            assertEquals(listOf(3), cache.observeNewTasks(a).first().map { it.id })
            cache.replace(a, snapshot(4, listOf(1, 2))) { true }
            assertTrue(cache.observeNewTasks(a).first().isEmpty())
            cache.replace(a, snapshot(5, listOf(1, 2, 3))) { true }
            assertTrue(cache.observeNewTasks(a).first().isEmpty())
        } finally {
            db.close()
        }
    }
}
