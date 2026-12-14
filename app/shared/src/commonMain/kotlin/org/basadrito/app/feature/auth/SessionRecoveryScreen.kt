package org.basadrito.app.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.basadrito.app.feature.dashboard.LoadingRows

@Composable
fun SessionRecoveryScreen(state: AuthUiState, onRetry: () -> Unit, onSignIn: () -> Unit) {
    if (state.isLoading) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier.safeDrawingPadding().padding(24.dp).semantics {
                    contentDescription = "Preparando inicio"
                },
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text("Inicio", style = MaterialTheme.typography.headlineMedium)
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val titles =
                        listOf(
                            "Progreso del semestre",
                            "Tu asistencia",
                            "Tu semana",
                            "Clases de hoy",
                        )
                    val columns = if (maxWidth >= 840.dp) 2 else 1
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        titles.chunked(columns).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                row.forEach { title ->
                                    Surface(
                                        Modifier.weight(1f),
                                        shape = RoundedCornerShape(20.dp),
                                    ) {
                                        Column(
                                            Modifier.padding(18.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Text(
                                                title,
                                                style = MaterialTheme.typography.titleMedium,
                                            )
                                            LoadingRows(2)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Text(state.errorMessage ?: "No se pudo recuperar el acceso guardado.")
            TextButton(onClick = onRetry) { Text("Reintentar") }
            TextButton(onClick = onSignIn) { Text("Usar otra cuenta") }
        }
    }
}
