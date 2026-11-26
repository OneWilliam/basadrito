package org.basadrito.app.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Puente entre la composición y el hit-test de la barra de título nativa.
 * Registra las zonas con controles propios para que JBR ceda esos eventos a Compose
 * y conserve el arrastre en el resto de la franja.
 */
class WindowHitTestState {
    private val regions = mutableMapOf<String, ClosedFloatingPointRange<Float>>()

    fun update(key: String, start: Float, end: Float) {
        regions[key] = start..end
    }

    fun clear(key: String) {
        regions.remove(key)
    }

    fun isInteractive(x: Float): Boolean = regions.values.any { x in it }
}

val LocalWindowHitTestState = staticCompositionLocalOf<WindowHitTestState?> { null }

/** La cabecera de escritorio ya ofrece volver; las pantallas ocultan su propio breadcrumb. */
val LocalShellBackAvailable = staticCompositionLocalOf { false }

/** Marca los límites horizontales de un grupo interactivo dentro de la barra de título. */
@Composable
fun Modifier.windowHitRegion(key: String): Modifier {
    val state = LocalWindowHitTestState.current
    DisposableEffect(state, key) {
        onDispose { state?.clear(key) }
    }
    return onGloballyPositioned { coordinates ->
        val start = coordinates.positionInRoot().x
        state?.update(key, start, start + coordinates.size.width)
    }
}
