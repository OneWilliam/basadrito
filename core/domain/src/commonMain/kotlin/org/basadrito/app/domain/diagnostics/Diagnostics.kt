package org.basadrito.app.domain.diagnostics

enum class DiagnosticOperation {
    ASSIGNMENT_INSPECTION,
    ASSIGNMENT_SELECTION,
    ASSIGNMENT_DRAFT,
    ASSIGNMENT_DETAIL,
    ASSIGNMENT_SUBMIT,
    FILE_OPEN,
    FILE_CLEANUP,
    FILE_DOWNLOAD,
    FILE_LIST,
    CONTENT_OPEN,
    NOTIFICATION_DELIVERY,
    NOTIFICATION_CLEAR,
    ACADEMIC_OBSERVATION,
    ACADEMIC_REFRESH,
    COURSE_OBSERVATION,
    COURSE_REFRESH,
    AUTHENTICATION,
    STORAGE,
    ACADEMIC,
}

enum class DiagnosticTargetKind {
    COURSE,
    MODULE,
    ASSIGNMENT,
}

data class DiagnosticTarget(val kind: DiagnosticTargetKind, val id: Long)

data class DiagnosticEvent(
    val operation: DiagnosticOperation,
    val errorType: String,
    val source: String? = null,
    val action: String? = null,
    val httpStatus: Int? = null,
    val providerCode: String? = null,
    val warningCount: Int? = null,
    val warningItem: String? = null,
    val correlationId: String? = null,
    val warningTargets: List<DiagnosticTarget> = emptyList(),
) {
    fun logLine(includeWarningIds: Boolean = false): String {
        val base =
            "operation=${operation.name} type=$errorType source=${source ?: "none"} action=${action ?: "none"} http=${httpStatus ?: "none"} code=${providerCode ?: "none"} warnings=${warningCount ?: 0} item=${warningItem ?: "none"} correlation=${correlationId ?: "none"}"
        return if (includeWarningIds && warningTargets.isNotEmpty())
            base +
                " targets=" +
                warningTargets.joinToString(",") { "${it.kind.name.lowercase()}:${it.id}" }
        else base
    }
}

fun interface Diagnostics {
    fun report(event: DiagnosticEvent)
}

object NoDiagnostics : Diagnostics {
    override fun report(event: DiagnosticEvent) = Unit
}
