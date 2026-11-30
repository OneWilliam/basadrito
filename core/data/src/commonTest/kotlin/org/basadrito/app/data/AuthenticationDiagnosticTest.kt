package org.basadrito.app.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.basadrito.app.data.moodle.MoodleLoginFailure
import org.basadrito.app.data.moodle.MoodleLoginStep
import org.basadrito.app.data.moodle.MoodleTokenRejected
import org.basadrito.app.data.repository.AuthenticationProvider
import org.basadrito.app.data.repository.authenticationDiagnostic

class AuthenticationDiagnosticTest {
    @Test
    fun `token rejection keeps the moodle error code without leaking credentials`() {
        val rejected =
            MoodleLoginFailure(
                MoodleLoginStep.TOKEN,
                MoodleTokenRejected("invalidlogin", hadMessage = true),
            )

        val event = authenticationDiagnostic(AuthenticationProvider.MOODLE, rejected)

        assertEquals("TOKEN", event.action)
        assertEquals("invalidlogin", event.providerCode)
        assertEquals("MoodleTokenRejected", event.errorType)
        assertNull(event.httpStatus)
    }

    @Test
    fun `token rejection without error code reports a safe fallback`() {
        val rejected =
            MoodleLoginFailure(
                MoodleLoginStep.TOKEN,
                MoodleTokenRejected(errorCode = null, hadMessage = true),
            )

        assertEquals(
            "credentials_rejected",
            authenticationDiagnostic(AuthenticationProvider.MOODLE, rejected).providerCode,
        )
    }

    @Test
    fun `error codes are truncated at the first unsafe character`() {
        val rejected =
            MoodleLoginFailure(
                MoodleLoginStep.TOKEN,
                MoodleTokenRejected(" Invalid Login! <script> ", hadMessage = true),
            )

        assertEquals(
            "invalid",
            authenticationDiagnostic(AuthenticationProvider.MOODLE, rejected).providerCode,
        )
    }
}
