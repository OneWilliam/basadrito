package org.basadrito.app.feature.tools

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.basadrito.app.domain.academic.CourseContentSection

@Composable
internal fun ConsultantModePicker(modes: ConsultantModes, onDismiss: () -> Unit, onSelected: () -> Unit) {
    var configuring by remember { mutableStateOf(false) }
    var key by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    var model by remember { mutableStateOf(modes.routerModel) }
    var paid by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var connecting by remember { mutableStateOf(false) }
    var disconnecting by remember { mutableStateOf(false) }
    var disconnectTarget by remember { mutableStateOf<String?>(null) }
    var connectionMessage by remember { mutableStateOf<String?>(null) }
    fun disconnect(target: String) {
        disconnectTarget = null
        disconnecting = true
        connectionMessage = null
        scope.launch {
            try {
                if (target == "OpenRouter") {
                    modes.disconnectRouter()
                    connectionMessage = "Clave local eliminada. Puedes revocarla en OpenRouter."
                } else {
                    modes.disconnectChatGpt()
                    connectionMessage = "Conexión local eliminada. Revoca también el acceso desde ChatGPT."
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) {
                connectionMessage =
                    if (target == "OpenRouter") "No se pudo eliminar la clave."
                    else "No se pudo quitar la conexión local. Reintenta."
            } finally {
                disconnecting = false
            }
        }
    }
    if (disconnectTarget != null) {
        val target = disconnectTarget.orEmpty()
        AlertDialog(
            onDismissRequest = { disconnectTarget = null },
            title = { Text("¿Desvincular $target?") },
            text = {
                Text(
                    if (target == "OpenRouter")
                        "Se eliminará la clave de OpenRouter guardada en este dispositivo. También puedes revocarla desde OpenRouter."
                    else
                        "Se eliminará la sesión de ChatGPT guardada en este dispositivo. También puedes revocar el acceso desde ChatGPT."
                )
            },
            confirmButton = {
                TextButton(enabled = !disconnecting, onClick = { disconnect(target) }) {
                    Text("Desvincular")
                }
            },
            dismissButton = {
                TextButton(onClick = { disconnectTarget = null }) { Text("Cancelar") }
            },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (configuring) "Tu clave Gemini" else "Elige cómo usar el Consultor") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (configuring) {
                    Text("La clave solo dura mientras el Consultor esté abierto. Gemini puede aplicar límites o cargos a tu proyecto. No uses credenciales de la UNJBG.")
                    OutlinedTextField(
                        value = key,
                        onValueChange = { key = it; invalid = false },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Clave API de Gemini") },
                        singleLine = true,
                        isError = invalid,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    if (invalid) Text("Revisa el formato de tu clave Gemini.")
                    TextButton(onClick = { uri.openUri("https://aistudio.google.com/apikey") }) { Text("Abrir Google AI Studio") }
                } else {
                    OutlinedButton(onClick = { modes.chooseBasic(); onSelected() }, modifier = Modifier.fillMaxWidth()) { Text("Básico") }
                    Text("Consulta tus datos disponibles sin enviarlos a otro servicio.")
                    if (modes.supportsRouter) {
                        Button(
                            enabled = !connecting && validRouterModel(model, paid),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                connecting = true
                                scope.launch {
                                    try {
                                        val result = modes.chooseRouter(model, paid)
                                        if (result.ready) onSelected() else connectionMessage = result.message
                                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                    catch (_: Exception) { connectionMessage = "No se pudo acceder a la conexión." }
                                    finally { connecting = false }
                                }
                            },
                        ) { Text(if (modes.routerConnected) "Usar OpenRouter" else "Continuar con OpenRouter") }
                        Text(
                            if (modes.routerConnected)
                                "Elige el modelo de OpenRouter para tus consultas."
                            else
                                "Modelos gratuitos con límite de uso. Se abrirá el navegador para autorizar; la clave se guarda cifrada en este dispositivo."
                        )
                        // El modelo solo se muestra cuando OpenRouter ya está conectado.
                        if (modes.routerConnected) {
                            modes.lastUsage?.let { Text("Última consulta · $it", style = MaterialTheme.typography.bodySmall) }
                            var catalog by remember { mutableStateOf<List<String>?>(null) }
                            var browsing by remember { mutableStateOf(false) }
                            var loading by remember { mutableStateOf(false) }
                            TextButton(enabled = !loading && !connecting, onClick = {
                                if (catalog != null) browsing = !browsing
                                else scope.launch {
                                    loading = true
                                    try {
                                        catalog = modes.availableModels()
                                        browsing = true
                                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        connectionMessage = "No se cargó el catálogo. Puedes escribir el modelo."
                                    } finally {
                                        loading = false
                                    }
                                }
                            }) { Text(if (loading) "Cargando…" else if (browsing) "Cerrar catálogo" else "Elegir modelo") }
                            if (browsing) {
                                var filter by remember { mutableStateOf("") }
                                OutlinedTextField(filter, { filter = it }, singleLine = true,
                                    label = { Text("Filtrar modelos con herramientas") })
                                val rows = catalog.orEmpty().filter { it.contains(filter, ignoreCase = true) }
                                androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = 200.dp)) {
                                    if (rows.isEmpty()) item { Text("Sin coincidencias") }
                                    items(rows.size) { index ->
                                        val id = rows[index]
                                        TextButton(enabled = !connecting, onClick = {
                                            model = id
                                            paid = false
                                            browsing = false
                                        }) { Text(id + if (id.endsWith(":free")) " · Gratis" else " · Créditos") }
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = model,
                                onValueChange = { model = it.trim(); paid = false },
                                label = { Text("Modelo de OpenRouter") },
                                singleLine = true,
                                enabled = !connecting,
                                isError = !validRouterModel(model, true),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (model != FREE_ROUTER) {
                                TextButton(enabled = !connecting, onClick = { model = FREE_ROUTER; paid = false }) { Text("Volver a selección gratuita") }
                                if (!model.endsWith(":free")) Row {
                                    Checkbox(checked = paid, enabled = !connecting, onCheckedChange = { paid = it })
                                    Text("Permitir que este modelo use mis créditos en esta sesión")
                                }
                            }
                        }
                        TextButton(onClick = { uri.openUri("https://openrouter.ai/models") }) { Text("Consultar modelos y precios") }
                        if (modes.routerConnected) {
                            TextButton(onClick = { uri.openUri("https://openrouter.ai/activity") }) { Text("Ver consumo en OpenRouter") }
                            TextButton(enabled = !connecting && !disconnecting, onClick = {
                                disconnectTarget = "OpenRouter"
                            }) { Text("Desvincular OpenRouter") }
                            TextButton(onClick = { uri.openUri("https://openrouter.ai/keys") }) { Text("Administrar claves") }
                        }
                    }
                    OutlinedButton(onClick = { configuring = true }, enabled = modes.supportsByok, modifier = Modifier.fillMaxWidth()) { Text("Usar mi clave de Gemini") }
                    Text(if (modes.supportsByok) "Elige qué contexto compartir antes de enviar." else "La clave propia no está disponible en esta plataforma.")
                    OutlinedButton(
                        onClick = {
                            connecting = true
                            connectionMessage = null
                            scope.launch {
                                try {
                                    val result = modes.connectChatGpt()
                                    if (result.ready) onSelected() else connectionMessage = result.message
                                } finally { connecting = false }
                            }
                        },
                        enabled = modes.supportsChatGpt && !connecting,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            when {
                                connecting -> "Esperando autorización…"
                                modes.chatGptConnected -> "Usar ChatGPT"
                                else -> "Continuar con ChatGPT"
                            }
                        )
                    }
                    Text(
                        when {
                            connecting ->
                                "Si es tu primer registro, OpenAI puede pedirte autorizar una segunda vez en el navegador; vuelve a Basadrito al terminar."
                            !modes.supportsChatGpt ->
                                "La conexión con ChatGPT todavía no está disponible en esta plataforma."
                            modes.chatGptConnected ->
                                "ChatGPT está conectado. La sesión se guarda cifrada hasta que la desvincules. No se importan tus chats."
                            else ->
                                "Autoriza en el navegador y vuelve a Basadrito. ChatGPT comprobará tu acceso. La sesión se guarda cifrada hasta desvincularla. No se importan tus chats."
                        }
                    )
                    connectionMessage?.let { Text(it) }
                    if (modes.supportsChatGpt && modes.chatGptConnected) {
                        TextButton(onClick = { uri.openUri("https://chatgpt.com/settings/usage") }) { Text("Administrar uso de ChatGPT") }
                        TextButton(enabled = !connecting && !disconnecting, onClick = {
                            disconnectTarget = "ChatGPT"
                        }) { Text("Desvincular ChatGPT") }
                    }
                }
            }
        },
        confirmButton = {
            if (configuring) TextButton(onClick = {
                if (modes.chooseByok(key)) { key = ""; onSelected() } else invalid = true
            }) { Text("Usar esta clave") }
        },
        dismissButton = {
            TextButton(onClick = {
                if (configuring) { key = ""; invalid = false; configuring = false } else onDismiss()
            }) { Text(if (configuring) "Atrás" else "Cerrar") }
        },
    )
}

@Composable
internal fun ConsultantExternalConfirmation(
    modes: ConsultantModes,
    courses: List<Pair<Int, String>>,
    loadContents: suspend (Int) -> Result<List<CourseContentSection>>,
    onConfirmed: (AuthorizedConsultantQuestion) -> Unit,
) {
    val pending = modes.pending ?: return
    val warning = consultantQuestionWarning(pending)
    var selected by remember(pending) { mutableStateOf(emptySet<String>()) }
    val provider = modes.providerLabel
    val scope = rememberCoroutineScope()
    var picking by remember(pending) { mutableStateOf(false) }
    var loading by remember(pending) { mutableStateOf(false) }
    var status by remember(pending) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = modes::dismissConfirmation,
        title = { Text(if (warning == null) "¿Enviar a $provider?" else "Revisa tu pregunta") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(warning ?: "Se enviará tu pregunta y solo los datos que marques. Evita compartir credenciales.")
                if (modes.mode == ConsultantMode.ROUTER) Text("Modelo · ${modes.routerModel}")
                Text(pending)
                if (warning == null) modes.contextOptions.forEach { (name, data) ->
                    Row {
                        Checkbox(checked = name in selected, onCheckedChange = {
                            selected = if (it) selected + name else selected - name
                        })
                        Text(name)
                    }
                    if (name in selected) Text(data, style = MaterialTheme.typography.bodySmall)
                }
                if (warning == null && courses.isNotEmpty()) {
                    TextButton(enabled = !loading, onClick = { picking = !picking }) {
                        Text(if (picking) "Cerrar cursos" else "Consultar materiales de Moodle")
                    }
                    if (picking) courses.forEach { (id, name) ->
                        TextButton(enabled = !loading, onClick = {
                            loading = true
                            status = "Consultando $name…"
                            scope.launch {
                                try {
                                    val sections = withTimeoutOrNull(12000) { loadContents(id).getOrNull() }
                                    val titles = sections.orEmpty().flatMap { section ->
                                        section.modules.map { module -> "${section.name} · ${module.name}" }
                                    }.take(15).joinToString("\n").take(1100)
                                    status = if (modes.addCourseContext(pending, "Moodle · $name", titles)) {
                                        picking = false
                                        "Marca los títulos del curso para incluirlos. Los archivos se quedan en tu dispositivo."
                                    } else "No se encontraron títulos que se puedan compartir."
                                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                catch (_: Exception) { status = "No se pudo consultar Moodle." }
                                finally { loading = false }
                            }
                        }) { Text(name) }
                    }
                    if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            if (warning == null) TextButton(enabled = !loading, onClick = { modes.authorize(selected)?.let(onConfirmed) }) { Text("Enviar a $provider") }
        },
        dismissButton = { TextButton(onClick = modes::dismissConfirmation) { Text("Cancelar") } },
    )
}
