package org.basadrito.app.feature.settings

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf

data class AppUpdateControls(
    val version: String,
    val status: String?,
    val checking: Boolean,
    val progress: Int? = null,
    val onRestart: (() -> Unit)? = null,
    val onCheck: () -> Unit,
)

val LocalAppUpdateControls = compositionLocalOf<AppUpdateControls?> { null }

@Composable
fun AppUpdateDialog(
    title: String,
    message: String,
    confirm: String,
    dismiss: String,
    enabled: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (enabled) onDismiss() },
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm, enabled = enabled) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = enabled) { Text(dismiss) } },
    )
}
