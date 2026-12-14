package org.basadrito.app.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import org.basadrito.app.designsystem.*

val mcpTools: Map<String, String> =
    linkedMapOf(
        "cursos" to "Lista de cursos",
        "items_curso" to "Actividades y recursos del aula",
        "leer_archivo" to "Contenido de archivos y adjuntos",
        "tareas" to "Todas las tareas",
        "tareas_pendientes" to "Tareas pendientes",
        "promedio" to "Promedio",
        "creditos" to "Créditos",
        "asistencia" to "Asistencia",
        "proxima_clase" to "Próxima clase",
        "fecha_calendario" to "Agenda y entregas del día",
    )

data class McpClient(
    val id: String,
    val name: String,
    val permanent: Boolean,
    val sessions: Int = 0,
    val activity: String? = null,
    val tool: String? = null,
    val allowed: Set<String> = mcpTools.keys,
)

data class McpStatus(
    val enabled: Boolean,
    val port: Int,
    val running: Boolean = false,
    val error: String? = null,
    val clients: List<McpClient> = emptyList(),
    val signedIn: Boolean = false,
) {
    val url
        get() = "http://127.0.0.1:$port/mcp"
}

interface McpControls {
    val state: StateFlow<McpStatus>

    fun configure(enabled: Boolean, port: Int)

    fun copyUrl()

    fun addClient(name: String): Boolean

    fun setTools(id: String, allowed: Set<String>)

    fun revoke(id: String)
}

val LocalMcp = staticCompositionLocalOf<McpControls?> { null }

@Composable
internal fun McpSettings(controls: McpControls) {
    val status by controls.state.collectAsState()
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    var draft by remember(status.port) { mutableStateOf(status.port.toString()) }
    val port = draft.toIntOrNull()?.takeIf { it in 1024..65535 }
    var copied by remember(status.port) { mutableStateOf(false) }
    var editing by remember(status.port) { mutableStateOf(false) }
    var adding by remember(status.signedIn) { mutableStateOf(false) }
    var removing by remember { mutableStateOf<McpClient?>(null) }
    val online = status.clients.count { it.sessions > 0 }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2500)
            copied = false
        }
    }
    Surface(shape = RoundedCornerShape(20.dp), color = colors.surface) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DeskIcon(
                    DeskIconKind.LINK,
                    Modifier.size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.primaryContainer)
                        .padding(9.dp),
                    colors.primary,
                )
                Column(Modifier.weight(1f)) {
                    Text("Servidor MCP", style = typography.titleMedium)
                    Text(
                        status.error
                            ?: when {
                                status.running -> "En línea · Solo este equipo"
                                status.enabled -> "Esperando inicio de sesión"
                                else -> "Desactivado"
                            },
                        color = if (status.error != null) colors.error else colors.onSurfaceVariant,
                        style = typography.bodySmall,
                    )
                }
                Switch(status.enabled, { controls.configure(it, status.port) })
            }
            Text(
                "Acceso de lectura a cursos, tareas, archivos de Moodle, asistencia y agenda de esta cuenta.",
                style = typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surfaceContainerLowest)
                    .padding(12.dp)
            ) {
                Text(
                    "Dirección local",
                    style = typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
                Text(status.url, fontFamily = FontFamily.Monospace, style = typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton({
                        controls.copyUrl()
                        copied = true
                    }) {
                        Text(if (copied) "URL copiada" else "Copiar URL")
                    }
                    TextButton({
                        editing = !editing
                        draft = status.port.toString()
                    }) {
                        Text(if (editing) "Cancelar" else "Cambiar puerto")
                    }
                    if (status.error != null)
                        TextButton({ controls.configure(status.enabled, status.port) }) {
                            Text("Reintentar")
                        }
                }
                if (editing) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            draft,
                            { draft = it.filter(Char::isDigit).take(5) },
                            Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("Puerto") },
                            isError = port == null,
                        )
                        Button(
                            {
                                controls.configure(status.enabled, port ?: status.port)
                                editing = false
                            },
                            enabled = port != null && port != status.port,
                        ) {
                            Text("Aplicar")
                        }
                    }
                    Text(
                        if (port == null) "Usa un puerto entre 1024 y 65535."
                        else
                            "Cambiar el puerto cierra las sesiones. Actualiza la URL en cada cliente.",
                        style = typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Clientes", Modifier.weight(1f), style = typography.titleMedium)
                DesktopBadge(if (online == 1) "1 conectado" else "$online conectados")
            }
            if (status.clients.isEmpty()) {
                Text(
                    "Aún no hay clientes. Crea una clave por aplicación para permitir que vuelva a conectarse sin preguntar.",
                    style = typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            status.clients.forEach { client ->
                key(client.id) {
                    var editingTools by remember { mutableStateOf(false) }
                    HorizontalDivider(color = colors.outlineVariant)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        DeskIcon(
                            if (client.sessions > 0) DeskIconKind.CHECK_CIRCLE
                            else DeskIconKind.LOCK,
                            Modifier.size(20.dp),
                            if (client.sessions > 0) colors.primary else colors.onSurfaceVariant,
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                client.name,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = typography.titleSmall,
                            )
                            val count =
                                when (client.sessions) {
                                    0 -> "Sin conexión"
                                    1 -> "1 sesión abierta"
                                    else -> "${client.sessions} sesiones abiertas"
                                }
                            Text(
                                count + if (client.permanent) " · Permanente" else " · Temporal",
                                style = typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                            if (client.activity != null)
                                Text(
                                    listOfNotNull(client.activity, client.tool).joinToString(" · "),
                                    style = typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            TextButton({ editingTools = !editingTools }) {
                                Text(
                                    if (editingTools) "Listo"
                                    else "Permisos · ${client.allowed.size}/${mcpTools.size}"
                                )
                            }
                            TextButton({ removing = client }) {
                                Text(
                                    if (client.permanent) "Revocar" else "Cerrar",
                                    color = colors.error,
                                )
                            }
                        }
                    }
                    if (editingTools) {
                        Text(
                            "Los cambios se aplican a todas las sesiones de este cliente. Algunas herramientas comparten datos, como las entregas en la agenda.",
                            style = typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                        Row {
                            TextButton({ controls.setTools(client.id, mcpTools.keys) }) {
                                Text("Activar todo")
                            }
                            TextButton({ controls.setTools(client.id, emptySet()) }) {
                                Text("Desactivar todo")
                            }
                        }
                        mcpTools.forEach { (name, label) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(label, Modifier.weight(1f), style = typography.bodyMedium)
                                Switch(
                                    name in client.allowed,
                                    { enabled ->
                                        controls.setTools(
                                            client.id,
                                            if (enabled) client.allowed + name
                                            else client.allowed - name,
                                        )
                                    },
                                    modifier = Modifier.semantics { contentDescription = label },
                                )
                            }
                        }
                    }
                }
            }
            OutlinedButton(
                { adding = true },
                enabled = status.signedIn && status.clients.count { it.permanent } < 32,
            ) {
                DeskIcon(DeskIconKind.PLUS, Modifier.size(16.dp), colors.primary)
                Spacer(Modifier.width(8.dp))
                Text("Añadir cliente")
            }
            Text(
                "La clave sigue vigente al cerrar la app. Revócala si dejas de usar el cliente. Una sesión HTTP puede seguir abierta si el cliente se cierra sin avisar.",
                style = typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
    if (adding) {
        var name by remember { mutableStateOf("") }
        var failed by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Añadir cliente") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "El cliente podrá consultar tus datos académicos y archivos hasta que revoques la clave. Podría compartirlos con su proveedor de IA."
                    )
                    OutlinedTextField(
                        name,
                        {
                            name = it.take(64)
                            failed = false
                        },
                        label = { Text("Nombre del cliente") },
                        singleLine = true,
                        placeholder = { Text("Ej. Codex") },
                    )
                    if (failed) Text("No se pudo crear la clave.", color = colors.error)
                }
            },
            confirmButton = {
                TextButton(
                    {
                        failed = !controls.addClient(name)
                        if (!failed) adding = false
                    },
                    enabled = name.isNotBlank(),
                ) {
                    Text("Crear clave")
                }
            },
            dismissButton = { TextButton({ adding = false }) { Text("Cancelar") } },
        )
    }
    removing?.let { client ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("¿Retirar el acceso de ${client.name}?") },
            text = {
                Text(
                    if (client.permanent) "Se cerrarán sus sesiones y la clave dejará de funcionar."
                    else "El cliente deberá volver a solicitar permiso."
                )
            },
            confirmButton = {
                TextButton({
                    controls.revoke(client.id)
                    removing = null
                }) {
                    Text("Retirar acceso", color = colors.error)
                }
            },
            dismissButton = { TextButton({ removing = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
fun McpKeyDialog(name: String, url: String, copy: () -> Unit, done: () -> Unit) {
    var copied by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Conectar $name") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Configura el cliente una sola vez con esta dirección y la clave de acceso.")
                Text(
                    url,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Pega la clave en el campo Bearer token. En Codex, usa la variable BASADRITO_MCP_TOKEN y configura bearer_token_env_var con ese nombre."
                )
                Text(
                    "Solo podrás copiarla desde esta ventana. No la pegues en el chat ni en la URL.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton({
                    copy()
                    copied = true
                }) {
                    Text(if (copied) "Clave copiada" else "Copiar clave")
                }
            }
        },
        confirmButton = { TextButton(done) { Text(if (copied) "Listo" else "Cerrar sin copiar") } },
    )
}
