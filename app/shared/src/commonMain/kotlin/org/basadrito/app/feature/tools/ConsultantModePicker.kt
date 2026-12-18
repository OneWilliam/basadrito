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

@Composable
internal fun ConsultantModePicker(modes: ConsultantModes, onDismiss: () -> Unit, onSelected: () -> Unit) {
    var configuring by remember { mutableStateOf(false) }
    var key by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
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
                    OutlinedButton(onClick = { modes.chooseBasic(); onSelected() }, modifier = Modifier.fillMaxWidth()) { Text("1. Básico") }
                    Text("Consulta tus datos disponibles sin enviarlos a otro servicio.")
                    OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) { Text("2. Modelo local · Bloqueado") }
                    OutlinedButton(onClick = { configuring = true }, enabled = modes.supportsByok, modifier = Modifier.fillMaxWidth()) { Text("3. BYOK · Tu clave Gemini") }
                    Text(if (modes.supportsByok) "Solo se envía la pregunta que apruebes, no tus datos académicos ni tu historial." else "La clave propia no está disponible en esta plataforma.")
                    OutlinedButton(onClick = { uri.openUri("https://chatgpt.com/") }, modifier = Modifier.fillMaxWidth()) { Text("4. Servicio externo · Abrir ChatGPT") }
                    Text("Se abre fuera de Basadrito, con su propio acceso y límites. No comparte tus datos ni tu historial.")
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
internal fun ConsultantExternalConfirmation(modes: ConsultantModes, onConfirmed: (AuthorizedConsultantQuestion) -> Unit) {
    val pending = modes.pending ?: return
    val warning = consultantQuestionWarning(pending)
    AlertDialog(
        onDismissRequest = modes::dismissConfirmation,
        title = { Text(if (warning == null) "¿Enviar a Gemini?" else "Revisa tu pregunta") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(warning ?: "Se enviará únicamente este texto a Google Gemini usando tu clave. No incluyas notas, credenciales ni datos personales.")
                Text(pending, Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState()))
            }
        },
        confirmButton = {
            if (warning == null) TextButton(onClick = { modes.authorize()?.let(onConfirmed) }) { Text("Enviar a Gemini") }
        },
        dismissButton = { TextButton(onClick = modes::dismissConfirmation) { Text("Cancelar") } },
    )
}
