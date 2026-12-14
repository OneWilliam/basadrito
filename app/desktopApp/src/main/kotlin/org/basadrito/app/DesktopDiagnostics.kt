package org.basadrito.app

import java.io.File
import java.time.Instant
import org.basadrito.app.domain.diagnostics.DiagnosticEvent
import org.basadrito.app.domain.diagnostics.Diagnostics

/** Dos archivos locales acotados. Nunca se guardan mensajes, URLs, nombres ni identificadores. */
internal class DesktopDiagnostics(root: File) : Diagnostics {
    private val folder = File(root, "logs")
    private val current = File(folder, "basadrito.log")
    private val previous = File(folder, "previous.log")

    @Synchronized
    override fun report(event: DiagnosticEvent) {
        runCatching {
            if (!folder.isDirectory && !folder.mkdirs()) return
            if (current.length() >= 512 * 1024) {
                java.nio.file.Files.move(
                    current.toPath(),
                    previous.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                )
            }
            val safe =
                event.copy(
                    warningTargets = emptyList(),
                    correlationId = null,
                    source = tag(event.source),
                    action = tag(event.action),
                    errorType = tag(event.errorType) ?: "Exception",
                    providerCode = tag(event.providerCode),
                    warningItem = tag(event.warningItem),
                )
            current.appendText(Instant.now().toString() + " [ERROR] " + safe.logLine() + "\n")
        }
    }

    private fun tag(value: String?) = value?.takeIf {
        it.matches(Regex("[A-Za-z][A-Za-z0-9_]{0,47}"))
    }
}
