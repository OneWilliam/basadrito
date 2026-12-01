package org.basadrito.app.data.intranet

import org.basadrito.app.data.diagnostics.AcademicDiagnostics
import org.basadrito.app.data.diagnostics.AcademicOperation
import org.basadrito.app.data.diagnostics.ConsoleAcademicDiagnostics
import org.basadrito.app.data.http.apiCall
import org.basadrito.app.data.intranet.dto.AcademicRecord
import org.basadrito.app.data.intranet.dto.AttendanceEntry
import org.basadrito.app.data.intranet.dto.AttendanceHistory
import org.basadrito.app.data.intranet.dto.CourseGradeDetail
import org.basadrito.app.data.intranet.dto.IntranetGrade
import org.basadrito.app.data.intranet.dto.MallaCourse
import org.basadrito.app.data.intranet.dto.PeriodOption
import org.basadrito.app.data.intranet.dto.ScheduleEntry
import org.basadrito.app.data.intranet.dto.StudentProfile
import org.basadrito.app.data.intranet.format.isoWeekRange
import org.basadrito.app.data.intranet.parser.GradeDetailParser
import org.basadrito.app.data.intranet.parser.IntranetHtmlParser
import org.basadrito.app.data.intranet.parser.IntranetJsonParser
import org.basadrito.app.domain.diagnostics.DiagnosticEvent
import org.basadrito.app.domain.diagnostics.DiagnosticOperation

class IntranetDataSource(
    private val auth: IntranetLoginClient,
    private val api: IntranetClient,
    private val diagnostics: AcademicDiagnostics = ConsoleAcademicDiagnostics,
) {

    suspend fun login(username: String, password: String): Result<Unit> =
        auth.login(username, password)

    suspend fun isAuthenticated(): Boolean = auth.isAuthenticated()

    suspend fun checkAccess(): Result<Unit> = auth.checkAccess()

    suspend fun getProfile(): Result<StudentProfile> = apiCall {
        IntranetHtmlParser.parseProfile(api.getText(PATH_PROFILE).getOrThrow())
    }

    suspend fun getPeriods(): Result<List<PeriodOption>> = apiCall {
        IntranetHtmlParser.parsePeriods(api.getText(PATH_GRADES).getOrThrow())
    }

    suspend fun getSchedule(startIso: String, endIso: String): Result<List<ScheduleEntry>> =
        apiCall {
            val json = api.getText("$PATH_SCHEDULE?start=$startIso&end=$endIso").getOrThrow()
            IntranetJsonParser.parseSchedule(json)
        }

    suspend fun getWeekSchedule(todayIso: String): Result<List<ScheduleEntry>> = apiCall {
        val (monday, sunday) = isoWeekRange(todayIso)
        val json = api.getText("$PATH_SCHEDULE?start=$monday&end=$sunday").getOrThrow()
        IntranetJsonParser.parseSchedule(json)
    }

    suspend fun getGrades(periodId: String, periodName: String): Result<List<IntranetGrade>> =
        apiCall {
            val html = api.getText("$PATH_GRADES/periodo/$periodId/get").getOrThrow()
            IntranetHtmlParser.parseGrades(html, periodName)
        }

    suspend fun getGradeDetails(periodId: String): Result<List<CourseGradeDetail>> = apiCall {
        val html = api.getText("$PATH_GRADES/periodo/$periodId/get").getOrThrow()
        GradeDetailParser.parse(html)
    }

    suspend fun getMalla(): Result<List<MallaCourse>> = apiCall {
        IntranetHtmlParser.parseMalla(api.getText(PATH_MALLA).getOrThrow())
    }

    suspend fun getAcademicHistory(currentPeriodId: String? = null): Result<List<AcademicRecord>> =
        apiCall {
            val periods = IntranetHtmlParser.parsePeriods(api.getText(PATH_GRADES).getOrThrow())

            periods.flatMap { period ->
                val html = api.getText("$PATH_GRADES/periodo/${period.id}/get").getOrThrow()
                IntranetHtmlParser.parsePeriodRecords(
                    html,
                    period.name,
                    isCurrent = currentPeriodId?.let { it == period.id },
                )
            }
        }

    /** The caller supplies the selected period; the first option is not assumed to be current. */
    suspend fun getPeriodRecords(
        period: PeriodOption,
        isCurrent: Boolean? = null,
    ): Result<List<AcademicRecord>> = apiCall {
        require(period.id.isNotBlank()) { "Selecciona un período académico." }
        val html = api.getText("$PATH_GRADES/periodo/${period.id}/get").getOrThrow()
        IntranetHtmlParser.parsePeriodRecords(html, period.name, isCurrent)
    }

    suspend fun getAcademicProgress(cycles: IntRange): Result<List<AcademicRecord>> = apiCall {
        val records = mutableListOf<AcademicRecord>()
        for (cycle in cycles) {
            require(cycle > 0) { "Nivel académico inválido." }
            val json = api.getText("$PATH_PROGRESS/nivel/$cycle/get").getOrThrow()
            records += IntranetJsonParser.parseProgress(json, cycle)
        }
        records
    }

    /**
     * Asistencia de todos los períodos publicados en `/alumno/inasistencias`.
     *
     * @param skipPeriods períodos con datos frescos en el almacenamiento local: se omiten para no
     *   repetir N peticiones en cada actualización.
     *
     * Un período que falla no descarta al resto; solo se propaga el error si *todos* los períodos
     * solicitados fallaron.
     */
    suspend fun getAttendance(skipPeriods: Set<String> = emptySet()): Result<AttendanceHistory> =
        apiCall {
            val page = api.getText(PATH_ATTENDANCE).getOrThrow()
            val periods = IntranetHtmlParser.parseAttendancePeriods(page)

            if (periods.isEmpty()) {
                val rows = IntranetHtmlParser.parseAttendance(page)
                require(rows.isNotEmpty() || !page.contains("select-term")) {
                    "No se pudo identificar el período de asistencia."
                }
                return@apiCall AttendanceHistory(entries = rows)
            }

            val currentPeriodId =
                IntranetHtmlParser.parseSelectedAttendancePeriod(page).takeIf { it.isNotBlank() }
                    ?: periods.first().id
            val rows = mutableListOf<AttendanceEntry>()
            var requested = 0
            var failed = 0
            var failure: Throwable? = null

            for (period in periods) {
                if (period.id in skipPeriods) continue
                requested++
                api.getText("$PATH_ATTENDANCE/periodo/${period.id}/get")
                    .fold(
                        onSuccess = { json ->
                            try {
                                val parsed = IntranetJsonParser.parseAttendance(json)
                                // Un payload con contenido que no produce filas es un fallo de
                                // parseo, no un período vacío.
                                if (parsed.isEmpty() && json.hasAttendancePayload()) {
                                    diagnostics.report(
                                        DiagnosticEvent(
                                            operation = DiagnosticOperation.ACADEMIC,
                                            errorType = "AttendancePayloadWithoutRows",
                                            source = "ACADEMIC",
                                            action = AcademicOperation.ATTENDANCE.name,
                                            warningCount = 1,
                                            warningItem =
                                                "periodId=${period.id} bytes=${json.length}",
                                        )
                                    )
                                }
                                rows += parsed.map {
                                    it.copy(periodId = period.id, periodLabel = period.name)
                                }
                            } catch (error: Exception) {
                                failed++
                                failure = error
                            }
                        },
                        onFailure = { error ->
                            failed++
                            failure = error
                        },
                    )
            }

            if (requested > 0 && failed == requested)
                throw failure ?: error("No se pudo consultar la asistencia.")
            AttendanceHistory(
                currentPeriodId = currentPeriodId,
                entries = rows,
                partial = failed in 1 until requested,
                refreshed = requested > 0 && failed < requested,
            )
        }

    suspend fun streamSyllabus(
        studentSectionId: String,
        syllabusTeacherId: String,
        write: suspend (ByteArray) -> Unit,
    ): Result<Unit> =
        api.streamBytes(
            "$PATH_GRADES/descargar-silabo?syllabusTeacherId=$syllabusTeacherId&studentSectionId=$studentSectionId",
            write,
        )

    private companion object {
        const val PATH_PROFILE = "/perfil"
        const val PATH_SCHEDULE = "/alumno/horario-semana/get"
        const val PATH_GRADES = "/alumno/notas"
        const val PATH_MALLA = "/alumno/malla-curricular"
        const val PATH_ATTENDANCE = "/alumno/inasistencias"
        const val PATH_PROGRESS = "/alumno/progreso"
    }
}

/** `[]` y `null` son listas vacías legítimas; cualquier otro contenido debería producir filas. */
private fun String.hasAttendancePayload(): Boolean {
    val trimmed = trim()
    return trimmed.isNotEmpty() && trimmed != "[]" && trimmed != "null"
}
