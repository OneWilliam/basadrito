package org.basadrito.app.data.diagnostics

import io.ktor.client.plugins.ResponseException
import org.basadrito.app.data.http.HttpStatusFailure
import org.basadrito.app.data.moodle.MoodleQueryFailure
import org.basadrito.app.data.moodle.MoodleWarningsFailure
import org.basadrito.app.domain.diagnostics.DiagnosticEvent
import org.basadrito.app.domain.diagnostics.DiagnosticOperation
import org.basadrito.app.domain.diagnostics.DiagnosticTarget
import org.basadrito.app.domain.diagnostics.DiagnosticTargetKind
import org.basadrito.app.domain.diagnostics.Diagnostics

enum class AcademicOperation {
    COURSES,
    CREDITS,
    WEEK_SCHEDULE,
    MONTH_SCHEDULE,
    ATTENDANCE,
    TEACHERS,
    ASSIGNMENTS,
    SUBMISSION_STATUS,
    COURSE_GRADES,
    COURSE_CONTENTS,
}

typealias AcademicDiagnostics = Diagnostics

object ConsoleAcademicDiagnostics : Diagnostics {
    override fun report(event: DiagnosticEvent) = println(event.logLine())
}

internal fun AcademicDiagnostics.report(
    operation: AcademicOperation,
    error: Throwable,
    correlationId: String? = null,
) {
    val chain = generateSequence(error) { it.cause }.take(8).toList()
    val query = chain.filterIsInstance<MoodleQueryFailure>().firstOrNull()
    val warnings = chain.filterIsInstance<MoodleWarningsFailure>().firstOrNull()
    report(
        DiagnosticEvent(
            operation = DiagnosticOperation.ACADEMIC,
            errorType = chain.last()::class.simpleName ?: "Exception",
            source = "ACADEMIC",
            action = operation.name,
            httpStatus =
                chain.filterIsInstance<ResponseException>().firstOrNull()?.response?.status?.value
                    ?: chain.filterIsInstance<HttpStatusFailure>().firstOrNull()?.status,
            providerCode = query?.safeCode ?: warnings?.safeCode,
            warningCount = warnings?.count,
            warningItem = warnings?.safeItem,
            correlationId = correlationId,
            warningTargets =
                warnings?.targets.orEmpty().map {
                    DiagnosticTarget(DiagnosticTargetKind.valueOf(it.item.name), it.id)
                },
        )
    )
}
