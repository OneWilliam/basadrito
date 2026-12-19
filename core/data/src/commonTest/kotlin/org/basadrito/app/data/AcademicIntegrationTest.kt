package org.basadrito.app.data

import io.ktor.client.engine.mock.*
import io.ktor.http.*
import io.ktor.http.content.OutgoingContent
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.runTest
import org.basadrito.app.data.cache.*
import org.basadrito.app.data.di.IntegrationClients
import org.basadrito.app.data.diagnostics.AcademicDiagnostics
import org.basadrito.app.data.diagnostics.AcademicOperation
import org.basadrito.app.data.http.createHttpClient
import org.basadrito.app.data.intranet.format.addDays
import org.basadrito.app.data.moodle.dto.MoodleSession
import org.basadrito.app.data.repository.*
import org.basadrito.app.data.session.AcademicSession
import org.basadrito.app.domain.academic.*
import org.basadrito.app.domain.auth.AccessMode
import org.basadrito.app.domain.calendar.*
import org.basadrito.app.domain.courses.*
import org.basadrito.app.domain.diagnostics.DiagnosticEvent

class AcademicIntegrationTest {
    @Test
    fun sessionChangeCancelsSyllabusStream() = runTest {
        val session = AcademicSession {
            IntegrationClients(createHttpClient(MockEngine { respond("%PDF-fixture") }))
        }
        val academic =
            AcademicRepositoryImpl(session, CoursesRepositoryImpl(session), AcademicStore())
        try {
            session.activateFixture(session.begin(), MoodleSession("fixture", 12))
            var received = 0
            assertFailsWith<CancellationException> {
                academic.streamSyllabus("section", "teacher") { chunk ->
                    received += chunk.size
                    session.clear()
                }
            }
            assertTrue(received > 0)
        } finally {
            session.close()
        }
    }

    private class AcademicStore : AcademicCache {
        val data = MutableStateFlow<Map<AccountOwner, AcademicSnapshot>>(emptyMap())

        override fun observe(owner: AccountOwner) = data.map { it[owner] }

        override suspend fun read(owner: AccountOwner) = data.value[owner]

        override suspend fun replace(
            owner: AccountOwner,
            snapshot: AcademicSnapshot,
            isCurrent: () -> Boolean,
        ): Boolean {
            if (!isCurrent()) return false
            data.update { it + (owner to snapshot) }
            return true
        }
    }

    private class AgendaStore : AgendaCache {
        val own = MutableStateFlow<Map<AccountOwner, List<PersonalItem>>>(emptyMap())
        val months =
            MutableStateFlow<Map<Pair<AccountOwner, CalendarMonth>, CalendarMonthData>>(emptyMap())

        override fun observeMonth(owner: AccountOwner, month: CalendarMonth) = months.map {
            it[owner to month]
        }

        override suspend fun replaceMonth(
            owner: AccountOwner,
            month: CalendarMonth,
            data: CalendarMonthData,
            isCurrent: () -> Boolean,
        ): Boolean {
            if (!isCurrent()) return false
            months.update { it + ((owner to month) to data) }
            return true
        }

        override fun observePersonal(owner: AccountOwner) = own.map { it[owner].orEmpty() }

        override suspend fun savePersonal(
            owner: AccountOwner,
            item: PersonalItem,
            isCurrent: () -> Boolean,
        ) {
            check(isCurrent())
            own.update {
                it + (owner to (it[owner].orEmpty().filterNot { row -> row.id == item.id } + item))
            }
        }

        override suspend fun deletePersonal(
            owner: AccountOwner,
            id: String,
            isCurrent: () -> Boolean,
        ) {
            check(isCurrent())
            own.update { it + (owner to it[owner].orEmpty().filterNot { row -> row.id == id }) }
        }
    }

    @Test
    fun courseDownloadsRequireActiveSessionAndRejectInvalidSyllabus() = runTest {
        var validPdf = true
        val session = AcademicSession {
            IntegrationClients(
                createHttpClient(
                    MockEngine { request ->
                        when {
                            request.url.encodedPath.endsWith("descargar-silabo") ->
                                respond(if (validPdf) "%PDF-fixture" else "<html>login</html>")
                            request.url.encodedPath.startsWith("/webservice/pluginfile.php/") ->
                                respond("archivo")
                            request.url.encodedPath.endsWith("/webservice/rest/server.php") ->
                                respond(
                                    """[{"id":1,"name":"Unidad","modules":[{"id":3,"name":"Archivo","contents":[{"type":"file","filename":"a.pdf","fileurl":"https://aula.unjbg.edu.pe/pluginfile.php/12/a.pdf"}]}]}]"""
                                )
                            else -> error("Solicitud inesperada")
                        }
                    }
                )
            )
        }
        val academic =
            AcademicRepositoryImpl(session, CoursesRepositoryImpl(session), AcademicStore())
        try {
            assertTrue(academic.streamSyllabus("section", "teacher") {}.isFailure)
            session.activateFixture(session.begin(), MoodleSession("fixture", 12))
            var syllabus = ByteArray(0)
            academic.streamSyllabus("section", "teacher") { syllabus += it }.getOrThrow()
            assertEquals("%PDF-fixture", syllabus.decodeToString())
            validPdf = false
            assertTrue(academic.streamSyllabus("section", "teacher") {}.isFailure)
            var courseFile = ByteArray(0)
            academic
                .streamCourseFile(1, CourseFile("a.pdf", "application/pdf", 3)) { courseFile += it }
                .getOrThrow()
            assertEquals("archivo", courseFile.decodeToString())
            assertTrue(
                academic
                    .streamCourseFile(1, CourseFile("no-existe.pdf", "application/pdf", 3)) {}
                    .isFailure
            )
        } finally {
            session.close()
        }
    }

    @Test
    fun courseResourcesExposeFilesWithoutEmbeddedCredentials() = runTest {
        val session = AcademicSession {
            IntegrationClients(
                createHttpClient(
                    MockEngine { request ->
                        val body =
                            (request.body as? OutgoingContent.ByteArrayContent)
                                ?.bytes()
                                ?.decodeToString()
                                .orEmpty()
                        assertEquals(
                            "core_course_get_contents",
                            parseQueryString(body)["wsfunction"],
                        )
                        respond(
                            """[{"id":1,"name":"Unidad","modules":[{"id":3,"name":"Lectura","modname":"resource","contents":[{"type":"file","filename":"guia.pdf","mimetype":"application/pdf","fileurl":"https://aula.unjbg.edu.pe/pluginfile.php/12/guia.pdf?token=old&wstoken=old"}]}]}]"""
                        )
                    }
                )
            )
        }
        val academic =
            AcademicRepositoryImpl(session, CoursesRepositoryImpl(session), AcademicStore())
        try {
            session.activateFixture(session.begin(), MoodleSession("fixture", 12))
            val file =
                academic.courseContents(1).getOrThrow().single().modules.single().files.single()
            assertEquals("guia.pdf", file.name)
            assertEquals(3, file.moduleId)
        } finally {
            session.close()
        }
    }

    @Test
    fun firstPartialResponseIsSavedAsPartialAndAvailableOffline() = runTest {
        val session = AcademicSession {
            IntegrationClients(
                createHttpClient(
                    MockEngine { request ->
                        val body =
                            (request.body as? OutgoingContent.ByteArrayContent)
                                ?.bytes()
                                ?.decodeToString()
                                .orEmpty()
                        val function = parseQueryString(body)["wsfunction"]
                        val json =
                            when (function) {
                                "core_enrol_get_users_courses" ->
                                    """[{"id":1,"fullname":"Curso","shortname":"C"}]"""
                                "core_enrol_get_enrolled_users" -> """[]"""
                                "mod_assign_get_assignments" ->
                                    """{"courses":[{"id":1,"assignments":[{"id":9,"name":"Disponible"}]}],"warnings":[{"item":"module","itemid":990001,"warningcode":"1","message":"No access rights in module context"}]}"""
                                "mod_assign_get_submission_status" ->
                                    """{"lastattempt":{"submission":{"status":"new"},"graded":false}}"""
                                else ->
                                    return@MockEngine respond(
                                        "unavailable",
                                        HttpStatusCode.ServiceUnavailable,
                                    )
                            }
                        respond(
                            json,
                            headers = headersOf(HttpHeaders.ContentType, "application/json"),
                        )
                    }
                )
            )
        }
        val cache = AcademicStore()
        val academic = AcademicRepositoryImpl(session, CoursesRepositoryImpl(session), cache)
        try {
            session.activateFixture(session.begin(), MoodleSession("fixture", 12))
            academic.refresh()
            val feed = academic.observe().first { it.tasksPartial }
            assertEquals("Disponible", feed.snapshot.tasks!!.single().name)
            assertTrue(AcademicSection.TASKS in feed.failedSections)
            assertEquals("Disponible", cache.data.value[testOwner(12)]!!.tasks!!.single().name)
            assertTrue(cache.data.value[testOwner(12)]!!.tasksPartial)
            assertTrue(AcademicSection.TASKS in cache.data.value[testOwner(12)]!!.updatedAtMillis)
            val offline = session.begin()
            offline.mode = AccessMode.LOCAL_ONLY
            session.activateFixture(offline, MoodleSession("fixture", 12))
            val restored = academic.observe().first { it.snapshot.tasks != null }
            assertTrue(restored.tasksPartial)
            assertEquals("Disponible", restored.snapshot.tasks!!.single().name)
        } finally {
            session.close()
        }
    }

    @Test
    fun providerDataReachesAcademicAndCalendarContractsAndPartialFailureKeepsCredits() = runTest {
        var rejectCredits = false
        var rejectAssignments = false
        var submissionWarning = false
        var requests = 0
        var scheduleRange: Pair<String, String>? = null
        val session = AcademicSession {
            IntegrationClients(
                createHttpClient(
                    MockEngine { request ->
                        requests++
                        val body =
                            (request.body as? OutgoingContent.ByteArrayContent)
                                ?.bytes()
                                ?.decodeToString()
                                .orEmpty()
                        val function = parseQueryString(body)["wsfunction"]
                        val path = request.url.encodedPath
                        val json =
                            when {
                                function == "core_enrol_get_users_courses" ->
                                    """[{"id":1,"fullname":"19.00001 - Curso","shortname":"19.00001"}]"""
                                function == "core_enrol_get_enrolled_users" ->
                                    """[{"id":5,"fullname":"Docente fixture","roles":[{"shortname":"editingteacher"}]}]"""
                                function == "mod_assign_get_assignments" ->
                                    if (rejectAssignments)
                                        """{"courses":[{"id":1,"assignments":[{"id":9,"name":"Otra entrega","duedate":1792702800}]}],"warnings":[{"item":"module","itemid":990001,"warningcode":"1","message":"fixture-secret"}]}"""
                                    else
                                        """{"courses":[{"id":1,"assignments":[{"id":8,"name":"Entrega fixture","duedate":1792702800}]}]}"""
                                function == "mod_assign_get_submission_status" ->
                                    if (submissionWarning)
                                        """{"warnings":[{"warningcode":"fixture-secret","message":"fixture-token"}]}"""
                                    else
                                        """{"lastattempt":{"submission":{"status":"new"},"graded":false}}"""
                                path.endsWith("malla-curricular") -> {
                                    if (rejectCredits)
                                        return@MockEngine respond(
                                            "unavailable",
                                            HttpStatusCode.ServiceUnavailable,
                                        )
                                    """<table><tr><td>Ciclo I</td><td></td></tr><tr><td>19.00001</td><td>Curso</td><td>4</td><td>2</td><td>0</td><td>2</td></tr></table>"""
                                }
                                path.contains("/progreso/nivel/") ->
                                    """[{"courseCode":"19.00001","courseName":"Curso","credits":"4","status":true}]"""
                                path.endsWith("horario-semana/get") -> {
                                    scheduleRange =
                                        request.url.parameters["start"].orEmpty() to
                                            request.url.parameters["end"].orEmpty()
                                    """[{"title":"19.00001 - Curso","description":"Aula 1","start":"2026-10-22T08:00:00","end":"2026-10-22T10:00:00"}]"""
                                }
                                path.endsWith("inasistencias") ->
                                    """<select class="select-term"><option value="P1">Actual</option></select>"""
                                path.contains("/inasistencias/periodo/") ->
                                    """[{"courseName":"19.00001 - Curso","dictated":10,"assisted":9}]"""
                                else -> error("Unexpected fixture request")
                            }
                        respond(
                            json,
                            headers = headersOf(HttpHeaders.ContentType, "application/json"),
                        )
                    }
                )
            )
        }
        val cache = AcademicStore()
        val agenda = AgendaStore()
        val courses = CoursesRepositoryImpl(session)
        val diagnostics = mutableListOf<DiagnosticEvent>()
        val academic =
            AcademicRepositoryImpl(
                session,
                courses,
                cache,
                academicDiagnostics = AcademicDiagnostics(diagnostics::add),
            )
        val personal = PersonalAgendaRepositoryImpl(session, agenda)
        val calendar = CalendarRepositoryImpl(session, academic, personal, agenda)
        try {
            session.activateFixture(session.begin(), MoodleSession("fixture", 12))
            academic.refresh()
            val range = assertNotNull(scheduleRange)
            assertEquals(addDays(range.first, 13), range.second)
            val first = academic.observe().first { it.snapshot.credits != null }
            assertEquals(CreditProgress(4.0, 4.0), first.snapshot.credits)
            assertEquals("Docente fixture", first.snapshot.teachers!![1])
            assertEquals(90.0, first.snapshot.attendance!!.single().percentage)
            assertEquals(1, first.snapshot.tasks!!.single().courseId)
            assertTrue(first.snapshot.tasks!!.single().pending!!)
            personal
                .save(PersonalItem("", "Mi tarea", kind = PersonalKind.TASK, date = "2026-10-22"))
                .getOrThrow()
            val month = CalendarMonth(2026, 10)
            calendar.refresh(month)
            val unified =
                calendar.observe(month).first {
                    it.events.any { event -> event.origin == CalendarOrigin.CLASS }
                }
            assertTrue(unified.events.any { it.origin == CalendarOrigin.MOODLE })
            assertTrue(unified.events.any { it.origin == CalendarOrigin.PERSONAL_TASK })
            rejectCredits = true
            rejectAssignments = true
            academic.refresh()
            val partial = academic.observe().first { AcademicSection.CREDITS in it.failedSections }
            assertEquals(first.snapshot.credits, partial.snapshot.credits)
            assertTrue(AcademicSection.TASKS in partial.failedSections)
            assertEquals(setOf(8, 9), partial.snapshot.tasks!!.map { it.id }.toSet())
            assertEquals(
                setOf(8, 9),
                cache.data.value[testOwner(12)]!!.tasks!!.map { it.id }.toSet(),
            )
            assertTrue(cache.data.value[testOwner(12)]!!.tasksPartial)
            assertTrue(partial.tasksPartial)
            val partialCalendar = calendar.observe(month).first { it.tasksPartial }
            assertTrue(partialCalendar.tasksPartial)
            val assignmentError = diagnostics.single {
                it.action == AcademicOperation.ASSIGNMENTS.name
            }
            assertEquals("1", assignmentError.providerCode)
            assertEquals(1, assignmentError.warningCount)
            assertEquals("module", assignmentError.warningItem)
            assertFalse(assignmentError.logLine().contains("990001"))
            assertTrue(assignmentError.logLine(includeWarningIds = true).contains("module:990001"))
            assertFalse(
                assignmentError.logLine(includeWarningIds = true).contains("fixture-secret")
            )
            assertEquals(
                503,
                diagnostics.single { it.action == AcademicOperation.CREDITS.name }.httpStatus,
            )
            assertFalse(diagnostics.any { "fixture" in it.logLine() || "token" in it.logLine() })
            rejectCredits = false
            rejectAssignments = false
            submissionWarning = true
            academic.refresh()
            val incomplete =
                academic.observe().first {
                    it.snapshot.tasks?.singleOrNull()?.submission == SubmissionState.UNKNOWN
                }
            assertFalse(cache.data.value[testOwner(12)]!!.tasksPartial)
            assertTrue(AcademicSection.TASKS in incomplete.failedSections)
            val submissionError = diagnostics.single {
                it.action == AcademicOperation.SUBMISSION_STATUS.name
            }
            assertEquals("other", submissionError.providerCode)
            assertEquals(1, submissionError.warningCount)
            assertFalse(submissionError.logLine().contains("fixture"))
            val beforeOffline = requests
            val offline = session.begin()
            offline.mode = AccessMode.LOCAL_ONLY
            session.activateFixture(offline, MoodleSession("fixture", 12))
            calendar.refresh(month)
            assertTrue(calendar.observe(month).first().events.isNotEmpty())
            assertEquals(beforeOffline, requests)
        } finally {
            session.close()
        }
    }

    @Test
    fun calendarClosureFiltersCachedAndRemoteClassRecurrencesWithoutDroppingOtherEvents() =
        runTest {
            val session = AcademicSession {
                IntegrationClients(
                    createHttpClient(
                        MockEngine { request ->
                            assertTrue(request.url.encodedPath.endsWith("horario-semana/get"))
                            assertEquals("2026-12-01", request.url.parameters["start"])
                            respond(
                                """[
                                    {"title":"Curso ficticio","description":"ESIS-Aula 99","start":"2026-12-14T08:40:00","end":"2026-12-14T10:20:00"},
                                    {"title":"Curso ficticio","description":"ESIS-Aula 99","start":"2026-12-28T08:40:00","end":"2026-12-28T10:20:00"}
                                ]""",
                                headers = headersOf(HttpHeaders.ContentType, "application/json"),
                            )
                        }
                    )
                )
            }
            val cached = AgendaStore()
            val month = CalendarMonth(2026, 12)
            val task = AcademicTask(
                19, 1, "Entrega ficticia",
                kotlin.time.Instant.parse("2026-12-28T17:00:00Z").epochSeconds,
                null, SubmissionState.NEW, false,
            )
            val academic = object : AcademicRepository by NoAcademicRepository {
                override fun observe() = flowOf(AcademicFeed(snapshot = AcademicSnapshot(tasks = listOf(task))))
            }
            val personal = PersonalAgendaRepositoryImpl(session, cached)
            val calendar = CalendarRepositoryImpl(session, academic, personal, cached)
            try {
                session.activateFixture(session.begin(), MoodleSession("fixture", 12))
                val owner = testOwner(12)
                val old = AcademicClass(
                    "Curso ficticio", "ESIS-Aula 99", "Lunes", "08:40", "10:20",
                    "2026-12-14T08:40:00", "2026-12-14T10:20:00",
                )
                val repeats = old.copy(
                    startIso = "2026-12-28T08:40:00",
                    endIso = "2026-12-28T10:20:00",
                )
                cached.replaceMonth(owner, month, CalendarMonthData(listOf(old, repeats), 1L)) { true }
                personal.save(
                    PersonalItem("", "Examen personal", kind = PersonalKind.EXAM, date = "2026-12-28"),
                ).getOrThrow()

                fun verify(feed: CalendarFeed) {
                    assertEquals(listOf("2026-12-14"), feed.events.filter { it.origin == CalendarOrigin.CLASS }.map { it.date })
                    assertEquals(
                        setOf(CalendarOrigin.MOODLE, CalendarOrigin.PERSONAL_EXAM),
                        feed.events.filter { it.date == "2026-12-28" }.map { it.origin }.toSet(),
                    )
                    // Projection only: no deletion from the imported source.
                    assertEquals(2, cached.months.value[owner to month]?.classes?.size)
                }
                verify(calendar.observe(month).first())
                calendar.refresh(month)
                assertTrue((cached.months.value[owner to month]?.updatedAtMillis ?: 0) > 1)
                verify(calendar.observe(month).first())
            } finally {
                session.close()
            }
        }

    @Test
    fun personalTasksAreEditableCompletableAndHiddenAfterLogoutOrAccountSwitch() = runTest {
        val session = AcademicSession {
            IntegrationClients(createHttpClient(MockEngine { error("No HTTP expected") }))
        }
        val store = AgendaStore()
        val repository = PersonalAgendaRepositoryImpl(session, store)
        try {
            session.activateFixture(session.begin(), MoodleSession("A", 12))
            repository.save(PersonalItem("", "A", kind = PersonalKind.TASK)).getOrThrow()
            val task = repository.observe().first().single()
            assertTrue(task.id.isNotBlank())
            repository.save(task.copy(title = "Editada", completed = true)).getOrThrow()
            assertTrue(repository.observe().first().single().completed)
            session.clear()
            assertTrue(repository.observe().first().isEmpty())
            assertTrue(repository.save(task).isFailure)
            session.activateFixture(session.begin(), MoodleSession("B", 99))
            assertTrue(repository.observe().first().isEmpty())
            repository.save(task.copy(title = "B")).getOrThrow()
            repository.delete(task.id).getOrThrow()
            assertTrue(repository.observe().first().isEmpty())
            assertEquals("Editada", store.own.value[testOwner(12)]!!.single().title)
        } finally {
            session.close()
        }
    }
}
