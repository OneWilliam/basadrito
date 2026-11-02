package org.basadrito.app.data.diagnostics

import io.ktor.client.plugins.ResponseException
import org.basadrito.app.data.moodle.MoodleQueryFailure
import org.basadrito.app.data.moodle.MoodleWarningsFailure
import org.basadrito.app.data.moodle.MoodleWarningTarget
import org.basadrito.app.data.http.HttpStatusFailure

enum class AcademicOperation { COURSES, CREDITS, WEEK_SCHEDULE, MONTH_SCHEDULE, ATTENDANCE, TEACHERS, ASSIGNMENTS, SUBMISSION_STATUS }

/** Fixed fields only: never record exception messages, URLs, response bodies or credentials. */
data class AcademicDiagnostic(
    val operation: AcademicOperation,
    val errorType: String,
    val httpStatus: Int? = null,
    val moodleCode: String? = null,
    val warningCount: Int? = null,
    val warningItem: String? = null,
    val warningTargets: List<MoodleWarningTarget> = emptyList(),
) {
    fun logLine(includeWarningIds: Boolean = false): String {
        val base = "operation=${operation.name} type=$errorType http=${httpStatus ?: "none"} moodle=${moodleCode ?: "none"} warnings=${warningCount ?: 0} item=${warningItem ?: "none"}"
        return if (includeWarningIds && warningTargets.isNotEmpty()) base + " targets=" +
            warningTargets.joinToString(",") { "${it.item.name.lowercase()}:${it.id}" } else base
    }
}

fun interface AcademicDiagnostics { fun report(diagnostic: AcademicDiagnostic) }

object ConsoleAcademicDiagnostics : AcademicDiagnostics {
    override fun report(diagnostic: AcademicDiagnostic) = println(diagnostic.logLine())
}

internal fun AcademicDiagnostics.report(operation: AcademicOperation, error: Throwable) {
    val chain = generateSequence(error) { it.cause }.take(8).toList()
    val query = chain.filterIsInstance<MoodleQueryFailure>().firstOrNull()
    val warnings = chain.filterIsInstance<MoodleWarningsFailure>().firstOrNull()
    report(AcademicDiagnostic(operation, chain.last()::class.simpleName ?: "Exception",
        chain.filterIsInstance<ResponseException>().firstOrNull()?.response?.status?.value
            ?: chain.filterIsInstance<HttpStatusFailure>().firstOrNull()?.status,
        query?.safeCode ?: warnings?.safeCode, warnings?.count, warnings?.safeItem, warnings?.targets.orEmpty()))
}
