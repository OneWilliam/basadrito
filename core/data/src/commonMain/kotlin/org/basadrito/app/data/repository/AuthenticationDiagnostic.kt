package org.basadrito.app.data.repository

import io.ktor.client.plugins.ResponseException
import org.basadrito.app.data.http.HttpStatusFailure
import org.basadrito.app.data.intranet.IntranetLoginFailure
import org.basadrito.app.data.moodle.MoodleLoginFailure
import org.basadrito.app.data.moodle.MoodleTokenRejected
import org.basadrito.app.domain.diagnostics.DiagnosticEvent
import org.basadrito.app.domain.diagnostics.DiagnosticOperation
import org.basadrito.app.domain.diagnostics.Diagnostics

enum class AuthenticationProvider {
    MOODLE,
    INTRANET,
}

typealias AuthenticationDiagnostics = Diagnostics

object ConsoleAuthenticationDiagnostics : Diagnostics {
    override fun report(event: DiagnosticEvent) =
        println(
            "operation=${event.operation.name} provider=${event.source} step=${event.action} type=${event.errorType} " +
                "http=${event.httpStatus ?: "none"} code=${event.providerCode ?: "none"}"
        )
}

/**
 * Moodle's token endpoint answers HTTP 200 even when it rejects the login. Keeping its `errorcode`
 * (never the message, which can echo the user) is what distinguishes wrong credentials from a
 * disabled service or a blocked account.
 */
internal fun authenticationDiagnostic(
    provider: AuthenticationProvider,
    error: Exception,
): DiagnosticEvent {
    val chain = generateSequence(error as Throwable) { it.cause }.take(8).toList()
    val intranet = chain.filterIsInstance<IntranetLoginFailure>().firstOrNull()
    val moodle = chain.filterIsInstance<MoodleLoginFailure>().firstOrNull()
    val tokenRejected = chain.filterIsInstance<MoodleTokenRejected>().firstOrNull()
    return DiagnosticEvent(
        operation = DiagnosticOperation.AUTHENTICATION,
        source = provider.name,
        action = intranet?.step?.name ?: moodle?.step?.name ?: "LOGIN",
        errorType = chain.last()::class.simpleName ?: "Exception",
        httpStatus =
            intranet?.httpStatus
                ?: chain
                    .filterIsInstance<ResponseException>()
                    .firstOrNull()
                    ?.response
                    ?.status
                    ?.value
                ?: chain.filterIsInstance<HttpStatusFailure>().firstOrNull()?.status,
        providerCode = tokenRejected?.safeCode(),
    )
}
