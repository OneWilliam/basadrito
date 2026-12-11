package org.basadrito.app

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardWatchEventKinds.ENTRY_CREATE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

internal suspend fun watchDesktopActivation(marker: Path, showWindow: () -> Unit) {
    withContext(Dispatchers.IO) {
        try {
            marker.fileSystem.newWatchService().use { watcher ->
                marker.parent.register(watcher, ENTRY_CREATE)
                while (isActive) {
                    if (Files.deleteIfExists(marker)) withContext(Dispatchers.Main) { showWindow() }
                    val key = runInterruptible { watcher.take() }
                    key.pollEvents()
                    if (!key.reset()) break
                }
            }
        } catch (_: IOException) {
            // The launcher session directory may disappear during shutdown.
        }
    }
}
