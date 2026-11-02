package org.basadrito.app.database

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.basadrito.app.data.cache.*
import org.basadrito.app.domain.academic.*
import org.basadrito.app.domain.calendar.*
import java.nio.file.Files
import kotlin.test.*

class AcademicMigrationTest {
    @Test fun newSchemaScopesAgendaToAccounts() = runTest {
        val database = openAcademicDatabase(Files.createTempDirectory("basadrito-accounts").resolve("db").toString())
        val identities = RoomAccountIdentityStore(database)
        val first = AccountOwner(identities.resolve(org.basadrito.app.domain.auth.UniversityCode("fixture-12"), MoodleIdentity(UNJBG_MOODLE_PROVIDER, 12)) { true }.id)
        val second = AccountOwner(identities.resolve(org.basadrito.app.domain.auth.UniversityCode("fixture-99"), MoodleIdentity(UNJBG_MOODLE_PROVIDER, 99)) { true }.id)
        try {
            val agenda = RoomAgendaCache(database)
            val item = PersonalItem("event", "Primera cuenta", kind = PersonalKind.EVENT, date = "2026-10-22")
            agenda.savePersonal(first, item) { true }
            agenda.savePersonal(second, item.copy(title = "Segunda cuenta")) { true }
            assertEquals("Primera cuenta", agenda.observePersonal(first).first().single().title)
            assertEquals("Segunda cuenta", agenda.observePersonal(second).first().single().title)
            val courses = RoomCourseCache(database)
            courses.replace(first, CachedCourses(listOf(org.basadrito.app.domain.courses.CourseSummary(1, "A", "A")), 100)) { true }
            courses.replace(second, CachedCourses(listOf(org.basadrito.app.domain.courses.CourseSummary(1, "B", "B")), 100)) { true }
            val academic = RoomAcademicCache(database)
            academic.replace(first, AcademicSnapshot(credits = CreditProgress(3.0, 10.0),
                updatedAtMillis = mapOf(AcademicSection.CREDITS to 100L))) { true }
            val month = CalendarMonth(2026, 10)
            agenda.replaceMonth(first, month, CalendarMonthData(emptyList(), 100)) { true }
            var checks = 0
            assertFailsWith<kotlin.coroutines.cancellation.CancellationException> {
                identities.delete(first.id) { ++checks == 1 }
            }
            assertEquals("Primera cuenta", agenda.observePersonal(first).first().single().title)
            assertEquals("A", courses.read(first)!!.courses.single().name)
            identities.delete(first.id) { true }
            assertTrue(agenda.observePersonal(first).first().isEmpty())
            assertNull(agenda.observeMonth(first, month).first())
            assertNull(courses.read(first))
            assertNull(academic.read(first))
            assertEquals("Segunda cuenta", agenda.observePersonal(second).first().single().title)
            assertEquals("B", courses.read(second)!!.courses.single().name)
        } finally { database.close() }
    }
    @Test fun failedAccountGuardRollsBackAcademicAndPersonalChanges() = runTest {
        val database = openAcademicDatabase(Files.createTempDirectory("basadrito-guards").resolve("db").toString())
        val owner = AccountOwner(RoomAccountIdentityStore(database).resolve(org.basadrito.app.domain.auth.UniversityCode("fixture-12"), MoodleIdentity(UNJBG_MOODLE_PROVIDER, 12)) { true }.id)
        try {
            val cache = RoomAcademicCache(database)
            val data = AcademicSnapshot(credits = CreditProgress(3.0, 10.0), updatedAtMillis = mapOf(AcademicSection.CREDITS to 100L))
            cache.replace(owner, data) { true }
            var checks = 0
            assertFailsWith<kotlin.coroutines.cancellation.CancellationException> {
                cache.replace(owner, data.copy(credits = CreditProgress(5.0, 10.0))) { ++checks == 1 }
            }
            assertEquals(data, cache.read(owner))
            val agenda = RoomAgendaCache(database)
            checks = 0
            assertFailsWith<kotlin.coroutines.cancellation.CancellationException> {
                agenda.savePersonal(owner, PersonalItem("x", "No guardar", kind = PersonalKind.TASK)) { ++checks == 1 }
            }
            assertTrue(agenda.observePersonal(owner).first().isEmpty())
        } finally { database.close() }
    }
}
