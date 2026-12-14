package org.basadrito.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.basadrito.app.feature.settings.AppUpdateControls

internal val desktopBeta = System.getenv("BASADRITO_DESKTOP_BETA") == "1"
internal val desktopPreferencesRoot = if (desktopBeta) "org/basadrito-beta" else "org/basadrito"

@Composable
internal fun desktopUpdateControls(exit: () -> Unit): AppUpdateControls? {
    val directory = System.getenv("BASADRITO_UPDATE_DIRECTORY") ?: return null
    val version =
        System.getenv("BASADRITO_UPDATE_VERSION")?.takeIf { it.isNotBlank() } ?: return null
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Int?>(null) }
    var ready by remember { mutableStateOf<String?>(null) }
    val check: () -> Unit = {
        if (!checking) {
            checking = true
            status = "Buscando y preparando actualizaciones…"
            scope.launch {
                try {
                    val result = checkDesktopUpdate(File(directory)) { progress = it }
                    ready = result?.takeIf { it.startsWith("ready:") }?.substringAfter(':')
                    status =
                        when {
                            result == "current" -> "Tienes la última versión."
                            result?.startsWith("ready:") == true ->
                                "Versión ${result.substringAfter(':')} lista para instalar."
                            else -> "No se pudieron consultar las actualizaciones."
                        }
                } catch (_: IOException) {
                    status = "No se pudieron consultar las actualizaciones."
                } finally {
                    progress = null
                    checking = false
                }
            }
        }
    }
    LaunchedEffect(directory) { check() }
    val restart: (() -> Unit)? = ready?.let { target ->
        {
            try {
                File(directory, "restart").writeText(target)
                exit()
            } catch (_: IOException) {
                status =
                    "No se pudo solicitar el reinicio. Sal de Basadrito para instalar la actualización."
            }
        }
    }
    return AppUpdateControls(version, status, checking, progress, restart, check)
}

internal suspend fun checkDesktopUpdate(directory: File, onProgress: (Int) -> Unit): String? =
    withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val temporary = File(directory, "request.tmp")
        temporary.writeText(id)
        val request = File(directory, "request")
        if (!temporary.renameTo(request)) throw IOException("Could not request update")
        val response = File(directory, "response")
        val progress = File(directory, "progress")
        withTimeoutOrNull(300_000) {
            while (true) {
                val result = if (response.isFile) response.readLines() else emptyList()
                if (result.size == 2 && result[0] == id) return@withTimeoutOrNull result[1]
                val lines = runCatching { progress.readLines() }.getOrNull()
                if (lines?.firstOrNull() == id) {
                    lines
                        .getOrNull(1)
                        ?.toIntOrNull()
                        ?.takeIf { it in 0..100 }
                        ?.let { value ->
                            withContext(Dispatchers.Main) { onProgress(value) }
                        }
                }
                delay(500)
            }
            @Suppress("UNREACHABLE_CODE") null
        }
    }
