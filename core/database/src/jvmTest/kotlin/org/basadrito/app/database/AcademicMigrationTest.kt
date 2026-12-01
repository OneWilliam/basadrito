package org.basadrito.app.database

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.nio.file.Files
import kotlin.test.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.basadrito.app.data.cache.*
import org.basadrito.app.domain.academic.*
import org.basadrito.app.domain.auth.AccountId
import org.basadrito.app.domain.calendar.*

class AcademicMigrationTest {
    @Test
    fun academicSectionsAndMonthlyClassesRoundTrip() = runTest {
        val database =
            openAcademicDatabase(
                Files.createTempDirectory("basadrito-sections").resolve("db").toString()
            )
        val owner =
            AccountOwner(
                RoomAccountIdentityStore(database)
                    .resolve(
                        org.basadrito.app.domain.auth.UniversityCode("fixture-12"),
                        MoodleIdentity(UNJBG_MOODLE_PROVIDER, 12),
                    ) {
                        true
                    }
                    .id
            )
        try {
            val lesson =
                AcademicClass(
                    "Curso",
                    "Aula",
                    "Lunes",
                    "08:00",
                    "10:00",
                    "2026-10-19T08:00:00",
                    "2026-10-19T10:00:00",
                )
            val snapshot =
                AcademicSnapshot(
                    credits = CreditProgress(3.0, 10.0),
                    classes = listOf(lesson),
                    attendance = listOf(CourseAttendance("Curso", 4, 5)),
                    teachers = mapOf(1 to "Docente"),
                    tasks =
                        listOf(
                            AcademicTask(9, 1, "Entrega", null, null, SubmissionState.NEW, false)
                        ),
                    updatedAtMillis = AcademicSection.entries.associateWith { 100L },
                    tasksPartial = true,
                )
            val academic = RoomAcademicCache(database)
            assertTrue(academic.replace(owner, snapshot) { true })
            assertEquals(snapshot, academic.read(owner))
            val agenda = RoomAgendaCache(database)
            val month = CalendarMonth(2026, 10)
            val monthly = CalendarMonthData(listOf(lesson), 101L)
            assertTrue(agenda.replaceMonth(owner, month, monthly) { true })
            assertEquals(monthly, agenda.observeMonth(owner, month).first())
        } finally {
            database.close()
        }
    }

    @Test
    fun versionFiveMigratesWithoutDeletingExistingTasks() = runTest {
        val path = Files.createTempDirectory("basadrito-migrate-v5").resolve("db").toString()
        val schema =
            requireNotNull(javaClass.getResourceAsStream("/academic-v5.sql")).bufferedReader().use {
                it.readLines()
            }
        BundledSQLiteDriver().open(path).use { connection ->
            fun execute(sql: String) = connection.prepare(sql).use { it.step() }
            schema.filter { it.isNotBlank() }.forEach(::execute)
            execute(
                "INSERT INTO accounts(id, universityCode) VALUES('fixture-account', 'fixture-code')"
            )
            execute(
                "INSERT INTO academic_snapshots(accountKey, tasksAtMillis) VALUES('fixture-account', 100)"
            )
            execute(
                "INSERT INTO academic_tasks(accountKey, taskId, courseId, name, submission) VALUES('fixture-account', 9, 1, 'Entrega', 'NEW')"
            )
        }
        val database = openAcademicDatabase(path)
        try {
            val restored =
                assertNotNull(
                    RoomAcademicCache(database).read(AccountOwner(AccountId("fixture-account")))
                )
            assertEquals("Entrega", restored.tasks!!.single().name)
            assertFalse(restored.tasksPartial)
        } finally {
            database.close()
        }
    }

    @Test
    fun versionNineMigratesAttendanceWithoutLosingExistingRows() = runTest {
        val path = Files.createTempDirectory("basadrito-migrate-v9").resolve("db").toString()
        val schema =
            requireNotNull(javaClass.getResourceAsStream("/academic-v9.sql")).bufferedReader().use {
                it.readLines()
            }
        BundledSQLiteDriver().open(path).use { connection ->
            fun execute(sql: String) = connection.prepare(sql).use { it.step() }
            schema.filter { it.isNotBlank() }.forEach(::execute)
            execute(
                "INSERT INTO accounts(id, universityCode) VALUES('fixture-account', 'fixture-code')"
            )
            execute(
                "INSERT INTO academic_snapshots(accountKey, attendanceAtMillis) VALUES('fixture-account', 100)"
            )
            execute(
                "INSERT INTO academic_attendance(accountKey, position, course, attended, dictated) " +
                    "VALUES('fixture-account', 0, 'Curso antiguo', 8, 10)"
            )
        }
        val database = openAcademicDatabase(path)
        try {
            val restored =
                assertNotNull(
                    RoomAcademicCache(database).read(AccountOwner(AccountId("fixture-account")))
                )
            assertEquals(listOf(CourseAttendance("Curso antiguo", 8, 10)), restored.attendance)
            assertEquals(100L, restored.updatedAtMillis[AcademicSection.ATTENDANCE])
            // Las filas previas no tenían período: no se inventa uno.
            assertNull(restored.attendancePeriods)
            assertEquals("", restored.currentAttendancePeriodId)
        } finally {
            database.close()
        }
    }

    @Test
    fun attendanceKeepsEveryPeriodAndTheCurrentOne() = runTest {
        val database =
            openAcademicDatabase(
                Files.createTempDirectory("basadrito-attendance-periods").resolve("db").toString()
            )
        val owner =
            AccountOwner(
                RoomAccountIdentityStore(database)
                    .resolve(
                        org.basadrito.app.domain.auth.UniversityCode("fixture-12"),
                        MoodleIdentity(UNJBG_MOODLE_PROVIDER, 12),
                    ) {
                        true
                    }
                    .id
            )
        try {
            val first =
                AttendancePeriod(
                    "period-2026-i",
                    "2026-I",
                    listOf(CourseAttendance("Curso A", 8, 10, "period-2026-i", "2026-I")),
                )
            val second =
                AttendancePeriod(
                    "period-2026-ii",
                    "2026-II",
                    listOf(CourseAttendance("Curso A", 10, 12, "period-2026-ii", "2026-II")),
                )
            val snapshot =
                AcademicSnapshot(
                    attendance = second.entries,
                    attendancePeriods = listOf(second, first),
                    currentAttendancePeriodId = second.id,
                    updatedAtMillis = mapOf(AcademicSection.ATTENDANCE to 100L),
                )
            assertTrue(RoomAcademicCache(database).replace(owner, snapshot) { true })
            val restored = assertNotNull(RoomAcademicCache(database).read(owner))
            assertEquals(listOf(second.id, first.id), restored.attendancePeriods?.map { it.id })
            assertEquals(second.entries, restored.attendance)
            assertEquals(second.id, restored.currentAttendancePeriodId)
            assertEquals(
                first.entries,
                restored.attendancePeriods?.single { it.id == first.id }?.entries,
            )
        } finally {
            database.close()
        }
    }

    @Test
    fun partialTasksSurviveReopenAndRemainScopedToTheirAccount() = runTest {
        val path = Files.createTempDirectory("basadrito-partial").resolve("db").toString()
        var database = openAcademicDatabase(path)
        val owner =
            AccountOwner(
                RoomAccountIdentityStore(database)
                    .resolve(
                        org.basadrito.app.domain.auth.UniversityCode("fixture-12"),
                        MoodleIdentity(UNJBG_MOODLE_PROVIDER, 12),
                    ) {
                        true
                    }
                    .id
            )
        val task = AcademicTask(9, 1, "Entrega", null, null, SubmissionState.NEW, false)
        RoomAcademicCache(database).replace(
            owner,
            AcademicSnapshot(
                tasks = listOf(task),
                tasksPartial = true,
                updatedAtMillis = mapOf(AcademicSection.TASKS to 100L),
            ),
        ) {
            true
        }
        database.close()
        database = openAcademicDatabase(path)
        try {
            val restored = assertNotNull(RoomAcademicCache(database).read(owner))
            assertEquals(listOf(task), restored.tasks)
            assertTrue(restored.tasksPartial)
            assertEquals(100L, restored.updatedAtMillis[AcademicSection.TASKS])
        } finally {
            database.close()
        }
    }

    @Test
    fun newSchemaScopesAgendaToAccounts() = runTest {
        val database =
            openAcademicDatabase(
                Files.createTempDirectory("basadrito-accounts").resolve("db").toString()
            )
        val identities = RoomAccountIdentityStore(database)
        val first =
            AccountOwner(
                identities
                    .resolve(
                        org.basadrito.app.domain.auth.UniversityCode("fixture-12"),
                        MoodleIdentity(UNJBG_MOODLE_PROVIDER, 12),
                    ) {
                        true
                    }
                    .id
            )
        val second =
            AccountOwner(
                identities
                    .resolve(
                        org.basadrito.app.domain.auth.UniversityCode("fixture-99"),
                        MoodleIdentity(UNJBG_MOODLE_PROVIDER, 99),
                    ) {
                        true
                    }
                    .id
            )
        try {
            val agenda = RoomAgendaCache(database)
            val item =
                PersonalItem(
                    "event",
                    "Primera cuenta",
                    kind = PersonalKind.EVENT,
                    date = "2026-10-22",
                )
            agenda.savePersonal(first, item) { true }
            agenda.savePersonal(second, item.copy(title = "Segunda cuenta")) { true }
            assertEquals("Primera cuenta", agenda.observePersonal(first).first().single().title)
            assertEquals("Segunda cuenta", agenda.observePersonal(second).first().single().title)
            val courses = RoomCourseCache(database)
            courses.replace(
                first,
                CachedCourses(
                    listOf(org.basadrito.app.domain.courses.CourseSummary(1, "A", "A")),
                    100,
                ),
            ) {
                true
            }
            courses.replace(
                second,
                CachedCourses(
                    listOf(org.basadrito.app.domain.courses.CourseSummary(1, "B", "B")),
                    100,
                ),
            ) {
                true
            }
            val academic = RoomAcademicCache(database)
            academic.replace(
                first,
                AcademicSnapshot(
                    credits = CreditProgress(3.0, 10.0),
                    updatedAtMillis = mapOf(AcademicSection.CREDITS to 100L),
                ),
            ) {
                true
            }
            val files = RoomCourseFileCache(database)
            val file = DownloadedCourseFile("archivo.pdf", "Sílabo", "application/pdf")
            files.save(first, 1, file) { true }
            assertEquals(listOf(file), files.list(first, 1))
            assertTrue(files.list(second, 1).isEmpty())
            var fileChecks = 0
            assertFailsWith<kotlin.coroutines.cancellation.CancellationException> {
                files.save(second, 1, file) { ++fileChecks == 1 }
            }
            assertTrue(files.list(second, 1).isEmpty())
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
            assertTrue(files.list(first, 1).isEmpty())
            assertEquals("Segunda cuenta", agenda.observePersonal(second).first().single().title)
            assertEquals("B", courses.read(second)!!.courses.single().name)
        } finally {
            database.close()
        }
    }

    @Test
    fun failedAccountGuardRollsBackAcademicAndPersonalChanges() = runTest {
        val database =
            openAcademicDatabase(
                Files.createTempDirectory("basadrito-guards").resolve("db").toString()
            )
        val owner =
            AccountOwner(
                RoomAccountIdentityStore(database)
                    .resolve(
                        org.basadrito.app.domain.auth.UniversityCode("fixture-12"),
                        MoodleIdentity(UNJBG_MOODLE_PROVIDER, 12),
                    ) {
                        true
                    }
                    .id
            )
        try {
            val cache = RoomAcademicCache(database)
            val data =
                AcademicSnapshot(
                    credits = CreditProgress(3.0, 10.0),
                    updatedAtMillis = mapOf(AcademicSection.CREDITS to 100L),
                )
            cache.replace(owner, data) { true }
            var checks = 0
            assertFailsWith<kotlin.coroutines.cancellation.CancellationException> {
                cache.replace(owner, data.copy(credits = CreditProgress(5.0, 10.0))) {
                    ++checks == 1
                }
            }
            assertEquals(data, cache.read(owner))
            val agenda = RoomAgendaCache(database)
            checks = 0
            assertFailsWith<kotlin.coroutines.cancellation.CancellationException> {
                agenda.savePersonal(
                    owner,
                    PersonalItem("x", "No guardar", kind = PersonalKind.TASK),
                ) {
                    ++checks == 1
                }
            }
            assertTrue(agenda.observePersonal(owner).first().isEmpty())
        } finally {
            database.close()
        }
    }
}
