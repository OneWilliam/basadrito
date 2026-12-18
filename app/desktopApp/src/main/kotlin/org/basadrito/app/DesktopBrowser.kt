package org.basadrito.app

import java.awt.Desktop
import java.net.URI

/** Abre una URL en el navegador del sistema (escritorio). */
internal fun openSystemBrowser(url: String) {
    try {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            Desktop.getDesktop().browse(URI(url))
            return
        }
    } catch (_: Exception) {}
    try {
        ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start()
    } catch (_: Exception) {}
}
