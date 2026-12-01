package org.basadrito.app.database

import java.nio.file.Files
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.*
import kotlinx.coroutines.test.runTest
import org.basadrito.app.data.cache.MoodleIdentity
import org.basadrito.app.domain.auth.UniversityCode

class AccountIdentityTest {
    @Test
    fun resolvingIsStableAndRejectsConflictingLinks() = runTest {
        val db =
            openAcademicDatabase(Files.createTempDirectory("accounts").resolve("db").toString())
        try {
            val store = RoomAccountIdentityStore(db)
            val moodle = MoodleIdentity("moodle:unjbg", 42)
            val first = store.resolve(UniversityCode("2099-000001"), moodle) { true }
            assertEquals(first, store.resolve(first.universityCode, moodle) { true })
            assertEquals(first, store.find(moodle))
            val anotherServer = MoodleIdentity("moodle:other", 42)
            assertEquals(first, store.resolve(first.universityCode, anotherServer) { true })
            assertEquals(first, store.find(anotherServer))
            assertFailsWith<IllegalStateException> {
                store.resolve(UniversityCode("2099-000002"), moodle) { true }
            }
            assertFailsWith<IllegalStateException> {
                store.resolve(first.universityCode, MoodleIdentity(moodle.provider, 43)) { true }
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun changedSessionRollsBackTheWholeLink() = runTest {
        val db =
            openAcademicDatabase(
                Files.createTempDirectory("accounts-guard").resolve("db").toString()
            )
        try {
            val store = RoomAccountIdentityStore(db)
            val moodle = MoodleIdentity("moodle:unjbg", 42)
            var calls = 0
            assertFailsWith<CancellationException> {
                store.resolve(UniversityCode("2099-000001"), moodle) { ++calls == 1 }
            }
            assertNull(store.find(moodle))
        } finally {
            db.close()
        }
    }
}
