package org.basadrito.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.basadrito.app.designsystem.BasadritoTheme
import org.basadrito.app.designsystem.LocalGlassPalette
import org.basadrito.app.designsystem.ThemeMode
import org.jetbrains.compose.storytale.Story

/**
 * Envuelve un story con el tema real de la app. El knob `dark` alterna las dos paletas y el knob
 * "Ancho de prueba" fija un viewport inicial que se ajusta con el mouse: tira del borde derecho
 * para el ancho y del inferior para el alto. Las pantallas cortan con maxWidth >= 840.dp, así que
 * el canvas reproduce los cortes adaptativos sin redimensionar la ventana.
 */
@Composable
fun Story.StoryGallery(dark: Boolean = false, content: @Composable () -> Unit) {
    val device by
        parameter(
            values = listOf("Libre", "Teléfono 360", "Tablet 720", "Escritorio 1280"),
            defaultValueIndex = 0,
            label = "Ancho de prueba",
        )
    val presetWidth: Dp? =
        when (device) {
            "Teléfono 360" -> 360.dp
            "Tablet 720" -> 720.dp
            "Escritorio 1280" -> 1280.dp
            else -> null
        }
    BasadritoTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
        val base = Modifier.fillMaxSize().background(LocalGlassPalette.current.base)
        if (presetWidth == null) {
            Box(base) { content() }
        } else {
            ResizableCanvas(presetWidth, base) { content() }
        }
    }
}

/** Canvas con bordes de arrastre: ancho por la derecha, alto por abajo, ambos en la esquina. */
@Composable
private fun ResizableCanvas(
    presetWidth: Dp,
    base: Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    var width by remember(presetWidth) { mutableStateOf(presetWidth) }
    var height by remember(presetWidth) { mutableStateOf<Dp?>(null) }
    val handle = Color.Gray.copy(alpha = 0.55f)
    val handleHit = 12.dp

    Box(base, contentAlignment = Alignment.Center) {
        val canvas =
            Modifier.width(width)
                .background(LocalGlassPalette.current.base)
                .border(BorderStroke(1.dp, Color.Gray.copy(alpha = 0.4f)))
        val currentHeight = height
        Box(if (currentHeight == null) canvas.fillMaxHeight() else canvas.height(currentHeight)) {
            content()
        }
        // Borde derecho: arrastra el ancho.
        Box(
            Modifier.align(Alignment.CenterEnd).width(handleHit).fillMaxHeight().pointerInput(
                presetWidth
            ) {
                detectDragGestures { change, drag ->
                    change.consume()
                    val delta = with(density) { drag.x.toDp() }
                    width = (width + delta).coerceAtLeast(240.dp)
                }
            }
        )
        // Borde inferior: arrastra el alto.
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(handleHit).pointerInput(
                presetWidth
            ) {
                detectDragGestures { change, drag ->
                    change.consume()
                    val delta = with(density) { drag.y.toDp() }
                    val current = height ?: with(density) { size.height.toDp() }
                    height = (current + delta).coerceAtLeast(200.dp)
                }
            }
        )
        // Esquina inferior derecha: arrastra ambos a la vez.
        Box(
            Modifier.align(Alignment.BottomEnd)
                .size(handleHit * 2)
                .pointerInput(presetWidth) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        val dx = with(density) { drag.x.toDp() }
                        val dy = with(density) { drag.y.toDp() }
                        val currentHeight = height ?: with(density) { size.height.toDp() }
                        width = (width + dx).coerceAtLeast(240.dp)
                        height = (currentHeight + dy).coerceAtLeast(200.dp)
                    }
                }
                .background(handle)
        )
    }
}
