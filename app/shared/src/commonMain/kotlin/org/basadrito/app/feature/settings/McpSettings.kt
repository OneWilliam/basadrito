package org.basadrito.app.feature.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.StateFlow

data class McpStatus(
    val enabled: Boolean,
    val port: Int,
    val running: Boolean = false,
    val error: String? = null,
    val client: String? = null,
) {
    val url
        get() = "http://127.0.0.1:$port/mcp"
}

interface McpControls {
    val state: StateFlow<McpStatus>

    fun configure(enabled: Boolean, port: Int)

    fun copyUrl()
}

val LocalMcp = staticCompositionLocalOf<McpControls?> { null }

@Composable
internal fun McpSettings(controls: McpControls) {
    val status by controls.state.collectAsState()
    var draft by remember(status.port) { mutableStateOf(status.port.toString()) }
    val port = draft.toIntOrNull()?.takeIf { it in 1024..65535 }
    var copied by remember(status) { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Servidor MCP", style = MaterialTheme.typography.titleMedium)
                    Text(
                        status.error
                            ?: when {
                                status.running ->
                                    status.client?.let { "Conectado · $it" } ?: "Esperando conexión"
                                status.enabled -> "Esperando inicio de sesión"
                                else -> "Desactivado"
                            },
                        color =
                            if (status.error != null) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(status.enabled, { controls.configure(it, port ?: status.port) })
            }
            Text(
                "Iniciar con Basadrito en este equipo. Cada conexión requiere tu permiso para leer datos académicos y archivos de Moodle. El acceso caduca tras 30 minutos sin uso.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    draft,
                    { draft = it.filter(Char::isDigit).take(5) },
                    Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("Puerto") },
                    isError = port == null,
                )
                OutlinedButton(
                    { controls.configure(status.enabled, port ?: status.port) },
                    enabled = port != null && (port != status.port || status.error != null),
                ) {
                    Text(
                        if (status.error != null && port == status.port) "Reintentar" else "Aplicar"
                    )
                }
            }
            if (port == null) Text("Usa un puerto entre 1024 y 65535.")
            Text(status.url, style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({
                    controls.copyUrl()
                    copied = true
                }) {
                    Text(if (copied) "URL copiada" else "Copiar URL")
                }
                if (status.client != null)
                    TextButton({ controls.configure(true, status.port) }) { Text("Revocar acceso") }
            }
        }
    }
}
