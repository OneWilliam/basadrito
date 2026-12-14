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
                val tint = MaterialTheme.colorScheme.surfaceVariant
                Spacer(
                    Modifier.fillMaxWidth(.4f)
                        .height(28.dp)
                        .background(tint, RoundedCornerShape(12.dp))
                )
                Spacer(
                    Modifier.fillMaxWidth(.6f)
                        .height(16.dp)
                        .background(tint, RoundedCornerShape(8.dp))
                )
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val count = if (maxWidth >= 720.dp) 3 else 1
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        repeat(3) {
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                repeat(count) {
                                    Spacer(
                                        Modifier.weight(1f)
                                            .height(128.dp)
                                            .background(
                                                tint.copy(alpha = .5f),
                                                RoundedCornerShape(20.dp),
                                            )
                                    )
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
