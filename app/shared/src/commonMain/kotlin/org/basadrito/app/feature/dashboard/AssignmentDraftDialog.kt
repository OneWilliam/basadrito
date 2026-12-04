package org.basadrito.app.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import org.basadrito.app.domain.academic.AcademicTask
import org.basadrito.app.domain.academic.AssignmentUploadFile
import org.basadrito.app.domain.academic.AssignmentUploadPolicy

@Composable
internal fun AssignmentDraftDialog(
    task: AcademicTask,
    policy: AssignmentUploadPolicy?,
    file: AssignmentUploadFile?,
    busy: Boolean,
    error: String?,
    canSelect: Boolean,
    onSelect: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(task.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (policy?.drafts == false)
                        "Esta tarea no usa borradores: al guardar, Moodle registra la entrega " +
                            "de inmediato."
                    else "El archivo se guardará como borrador. No se enviará para calificación."
                )
                when {
                    busy -> Text("Consultando o guardando…")
                    error != null -> Text(error, color = MaterialTheme.colorScheme.error)
                    policy?.canStartFileDraft == false -> Text(policy.explanation.orEmpty())
                    file != null -> Text("Archivo: ${file.name}")
                }
                if (policy?.canStartFileDraft == true && !busy && canSelect) {
                    TextButton(onClick = onSelect) {
                        Text(if (file == null) "Seleccionar archivo" else "Cambiar archivo")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onSave,
                enabled = file != null && policy?.canStartFileDraft == true && !busy,
            ) {
                Text(if (policy?.drafts == false) "Adjuntar y enviar" else "Guardar borrador")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancelar") } },
    )
}
