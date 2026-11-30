package org.basadrito.app.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

@Composable
fun MoodleTaskWarnings(partial: Boolean) {
    if (!partial) return
    Text(
        "Algunas actividades de Moodle no están disponibles. Se muestran las tareas accesibles; algunas guardadas podrían estar desactualizadas.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
    )
}
