package org.basadrito.app.database

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.nio.file.Files
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.basadrito.app.data.cache.*
import org.basadrito.app.domain.courses.CourseSummary

class RoomCourseCacheTest {
    private suspend fun owner(
        db: AcademicDatabase,
        userId: Int,
        provider: String = "moodle:unjbg",
    ): AccountOwner {
        val account =
            RoomAccountIdentityStore(db).resolve(
                org.basadrito.app.domain.auth.UniversityCode("fixture-$provider-$userId"),
                MoodleIdentity(provider, userId),
            ) {
                true
            }
        return AccountOwner(account.id)
    }

    @Test
    fun observationEmitsAtomicReplacementsEmptySnapshotAndSelectiveDelete() = runTest {
        val path =
            Files.createTempDirectory("basadrito-room-observe").resolve("academic.db").toString()
        val database = openAcademicDatabase(path)
        val owner = owner(database, 12)
        val other = owner(database, 99)
        val cache = RoomCourseCache(database)
        val events = Channel<CachedCourses?>(Channel.UNLIMITED)
        val observation = backgroundScope.launch {
            cache.observe(owner).collect { events.send(it) }
        }
        try {
            assertNull(events.receive())
            val first = CachedCourses((1..30).map { CourseSummary(it, "Curso $it", "C$it") }, 123)
            cache.replace(owner, first) { true }
            assertEquals(first, events.receive())
            cache.replace(
                other,
                CachedCourses(listOf(CourseSummary(99, "Otra cuenta", "B")), 456),
            ) {
                true
            }
            val empty = CachedCourses(emptyList(), 789)
            cache.replace(owner, empty) { true }
            assertEquals(empty, events.receive())
            cache.delete(owner)
            assertNull(events.receive())
            assertEquals("Otra cuenta", cache.read(other)!!.courses.single().name)
        } finally {
            observation.cancel()
            cache.close()
        }
    }

    @Test
    fun sqliteFailureIsExposedAsStorageFailureInsteadOfAnAbsentRow() = runTest {
        val path =
            Files.createTempDirectory("basadrito-room-error-test").resolve("academic.db").toString()
        val database = openAcademicDatabase(path)
        val owner = owner(database, 12)
        val cache = RoomCourseCache(database)
        try {
            cache.replace(owner, CachedCourses(emptyList(), 123)) { true }
            BundledSQLiteDriver().open(path).use { connection ->
                connection.prepare("DROP TABLE courses").use { it.step() }
            }
            assertFailsWith<CacheStorageException> { cache.read(owner) }
        } finally {
            cache.close()
        }
    }

    @Test
    fun accountsAndProvidersRemainSeparateAcrossReopenAndDelete() = runTest {
        val path =
            Files.createTempDirectory("basadrito-room-test").resolve("academic.db").toString()
        val database = openAcademicDatabase(path)
        val first = owner(database, 12)
        val second = owner(database, 99)
        val otherSite = owner(database, 12, "moodle:other")
        var cache = RoomCourseCache(database)
        try {
            for ((owner, name) in listOf(first to "A", second to "B", otherSite to "C")) {
                assertTrue(
                    cache.replace(owner, CachedCourses(listOf(CourseSummary(1, name, name)), 123)) {
                        true
                    }
                )
            }
            cache.close()
            cache = RoomCourseCache(openAcademicDatabase(path))
            assertEquals("A", cache.read(first)!!.courses.single().name)
            assertEquals("B", cache.read(second)!!.courses.single().name)
            assertEquals("C", cache.read(otherSite)!!.courses.single().name)
            cache.delete(first)
            assertNull(cache.read(first))
            assertEquals("B", cache.read(second)!!.courses.single().name)
        } finally {
            cache.close()
        }
    }

    @Test
    fun emptySnapshotIsValidAndAccountSwitchRollsBackWholeReplacement() = runTest {
        val path =
            Files.createTempDirectory("basadrito-room-guard-test").resolve("academic.db").toString()
        val database = openAcademicDatabase(path)
        val owner = owner(database, 12)
        val cache = RoomCourseCache(database)
        try {
            val old = CachedCourses(listOf(CourseSummary(1, "Anterior", "A")), 123)
            cache.replace(owner, old) { true }
            var checks = 0
            assertFailsWith<CancellationException> {
                cache.replace(owner, CachedCourses(emptyList(), 456)) { ++checks == 1 }
            }
            assertEquals(old, cache.read(owner))
            assertFalse(cache.replace(owner, CachedCourses(emptyList(), 456)) { false })
            assertEquals(old, cache.read(owner))
            assertTrue(cache.replace(owner, CachedCourses(emptyList(), 789)) { true })
            assertEquals(CachedCourses(emptyList(), 789), cache.read(owner))
        } finally {
            cache.close()
        }
    }
}
