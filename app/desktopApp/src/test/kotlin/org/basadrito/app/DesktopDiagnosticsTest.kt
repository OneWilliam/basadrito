package org.basadrito.app

import java.nio.file.Files
import kotlin.test.*
import org.basadrito.app.domain.diagnostics.*

class DesktopDiagnosticsTest {
    @Test
    fun avoidsPersonalDetails() {
        val root = Files.createTempDirectory("basadrito-test").toFile()
        val log = root.resolve("logs/basadrito.log")
        try {
            DesktopDiagnostics(root)
                .report(
                    DiagnosticEvent(
                        DiagnosticOperation.ASSIGNMENT_SUBMIT,
                        "IOException",
                        providerCode = "https://example.invalid/?token=secret",
                        correlationId = "secret",
                        warningTargets =
                            listOf(DiagnosticTarget(DiagnosticTargetKind.COURSE, 87654321)),
                    )
                )
            val line = log.readText()
            assertContains(line, "[ERROR] operation=ASSIGNMENT_SUBMIT")
            assertFalse(line.contains("secret") || line.contains("87654321"))
            assertTrue(line.endsWith("\n"))
        } finally {
            log.delete()
            log.parentFile.delete()
            root.delete()
        }
    }

    @Test
    fun darkIconUsesDifferentArtwork() {
        val black = requireNotNull(AppIcon.image(32))
        val red = requireNotNull(AppIcon.image(32, true))
        assertTrue((0 until 32).any { x -> black.getRGB(x, 16) != red.getRGB(x, 16) })
    }
}
