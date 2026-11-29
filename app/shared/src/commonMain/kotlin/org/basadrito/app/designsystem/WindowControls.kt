package org.basadrito.app.designsystem

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Acciones de la ventana nativa para dibujar los controles dentro de la cabecera.
 * En Android no hay ventana: el local queda nulo y la cabecera no los pinta.
 */
class WindowControls(
    val minimize: () -> Unit,
    val toggleMaximize: () -> Unit,
    val close: () -> Unit,
    val isMaximized: () -> Boolean = { false },
)

val LocalWindowControls = staticCompositionLocalOf<WindowControls?> { null }
