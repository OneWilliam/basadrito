package org.basadrito.app.data.diagnostics

import org.basadrito.app.domain.diagnostics.DiagnosticEvent
import org.basadrito.app.domain.diagnostics.DiagnosticOperation
import org.basadrito.app.domain.diagnostics.Diagnostics

enum class StorageAction {
    READ,
    WRITE,
    CLEAR,
}

enum class StorageArea {
    COURSE_CACHE,
    ACADEMIC_CACHE,
    AGENDA,
    ACCOUNT_IDENTITY,
    SESSION_STORE,
}

typealias StorageDiagnostics = Diagnostics

object ConsoleStorageDiagnostics : Diagnostics {
    override fun report(event: DiagnosticEvent) =
        println(
            "operation=${event.operation.name} source=${event.source} action=${event.action} type=${event.errorType}"
        )
}

internal fun StorageDiagnostics.report(area: StorageArea, action: StorageAction, error: Exception) =
    report(
        DiagnosticEvent(
            DiagnosticOperation.STORAGE,
            generateSequence(error as Throwable) { it.cause }.take(8).last()::class.simpleName
                ?: "Exception",
            source = area.name,
            action = action.name,
        )
    )
