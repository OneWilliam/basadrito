package org.basadrito.app.feature.tools

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.basadrito.app.designsystem.DeskIcon
import org.basadrito.app.designsystem.DeskIconKind
import org.basadrito.app.designsystem.LocalDarkAppearance
import org.basadrito.app.designsystem.LocalGlassPalette

/*
 * "05. Acceso rápido" (Figma 478:1524). Hoja inferior con la rejilla de extras.
 *
 * Tintes del nodo: no tienen rol en LocalGlassPalette (que solo guarda acento, indigo e info),
 * así que se reproducen tal cual y el resto de la hoja usa roles. El texto sí usa roles:
 * strong para títulos y muted para los subtítulos (#515259 en el diseño).
 */
private val SheetSurface = Color(0xFFFFFFFF)          // Hoja        #ffffff
private val SheetHandle = Color(0xFFDDD9E8)           // Handle      #ddd9e8
private val SheetScrim = Color(0xFF14102B)            // Overlay     rgba(20,16,43,.42)
private val PromediosSoft = Color(0xFFFDE9EC)         // Extra/Promedios fondo
private val PromediosTile = Color(0xFFE5566B)         // Extra/Promedios icono
private val MapaSoft = Color(0xFFECE9FF)              // Extra/Mapa AR fondo
private val MapaTile = Color(0xFF6C63E0)              // Extra/Mapa AR icono
private val ComunidadesSoft = Color(0xFFE3EEFF)       // Extra/Comunidades fondo
private val ComunidadesTile = Color(0xFF4C86E0)       // Extra/Comunidades icono
private val ConsultorSoft = Color(0xFFE4F5EC)         // Extra/Consultor fondo
private val ConsultorTile = Color(0xFF2FA67A)         // Extra/Consultor icono

/** Hoja y rejilla del diseño: 732 px de alto, 32 de radio, 24 de padding y 12 de separación. */
private val SheetHeight = 732.dp
private val SheetRadius = 32.dp
private val SheetPadding = 24.dp
private val CardHeight = 96.dp
private val CardRadius = 20.dp
private val TileSize = 32.dp
private val TileRadius = 12.dp
private val GridGap = 12.dp
/** Espacio que se deja arriba para que la cabecera de FeatureScreen siga visible. */
private val HeaderReserve = 88.dp

private data class QuickAccess(
    val title: String,
    val subtitle: String,
    val icon: DeskIconKind,
    val tint: Color,
    val soft: Color,
    val enabled: Boolean,
    val onClick: () -> Unit,
)

/**
 * Pantalla móvil de "Más herramientas": la hoja "Acceso rápido" sobre el contenido atenuado.
 * Se cierra con el scrim, arrastrando hacia abajo o con el botón de volver de la cabecera;
 * [onClose] devuelve a la vista anterior con la navegación que ya existe.
 */
@Composable
internal fun QuickAccessSheet(
    onAverages: () -> Unit,
    onMap: () -> Unit,
    onConsultant: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val dark = LocalDarkAppearance.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    // 0 = hoja arriba, 1 = hoja fuera de pantalla. Empieza fuera y sube al aparecer.
    var fraction by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(Unit) { animate(1f, 0f, animationSpec = spring(stiffness = 380f)) { value, _ -> fraction = value } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val available = (maxHeight - HeaderReserve).coerceAtLeast(280.dp)
        val sheetHeight = if (available < SheetHeight) available else SheetHeight
        val sheetPx = with(density) { sheetHeight.toPx() }

        val scrimInteraction = remember { MutableInteractionSource() }
        Box(
            Modifier.fillMaxSize()
                .background(SheetScrim.copy(alpha = 0.42f * (1f - fraction)))
                .clickable(
                    interactionSource = scrimInteraction,
                    indication = null,
                    onClickLabel = "Cerrar acceso rápido",
                ) { onClose() }
                .semantics { contentDescription = "Contenido atenuado. Toca para cerrar acceso rápido." },
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(sheetHeight)
                .graphicsLayer { translationY = fraction * size.height }
                .clip(RoundedCornerShape(topStart = SheetRadius, topEnd = SheetRadius))
                .background(if (dark) palette.panel else SheetSurface)
                .draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { delta ->
                        if (sheetPx > 0f) fraction = (fraction + delta / sheetPx).coerceIn(0f, 1f)
                    },

                    onDragStopped = { velocity ->
                        val dismiss = fraction > 0.32f || velocity > 1200f
                        scope.launch {
                            animate(fraction, if (dismiss) 1f else 0f, velocity) { value, _ -> fraction = value }
                            if (dismiss) onClose()
                        }
                    },
                )
                .semantics(mergeDescendants = false) { paneTitle = "Acceso rápido" },
        ) {
            // Handle 40x4 centrado, a 8 px del borde superior.
            Box(
                Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp).size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp)).background(SheetHandle)
                    .semantics { contentDescription = "Arrastra hacia abajo para cerrar" },
            )
            Column(
                Modifier.fillMaxWidth().padding(start = SheetPadding, end = SheetPadding, top = SheetPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Extras", color = palette.strong, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(GridGap)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(GridGap)) {
                        QuickAccessCard(QuickAccess("Promedios", "Calcula y proyecta", DeskIconKind.CALCULATOR,
                            PromediosTile, PromediosSoft, enabled = true, onClick = onAverages), Modifier.weight(1f))
                        QuickAccessCard(QuickAccess("Mapa AR", "Campus UNJBG", DeskIconKind.MAP_PIN,
                            MapaTile, MapaSoft, enabled = true, onClick = onMap), Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(GridGap)) {
                        // Comunidades no tiene servicio todavía: se muestra como el diseño, sin destino.
                        QuickAccessCard(QuickAccess("Comunidades", "Grupos de interés", DeskIconKind.USERS,
                            ComunidadesTile, ComunidadesSoft, enabled = false, onClick = {}), Modifier.weight(1f))
                        QuickAccessCard(QuickAccess("Consultor", "Dudas UNJBG", DeskIconKind.CHAT,
                            ConsultorTile, ConsultorSoft, enabled = true, onClick = onConsultant), Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Tarjeta de acceso: 96 de alto, radio 20, padding 12, tile 32 + texto (14 / 12). */
@Composable
private fun QuickAccessCard(access: QuickAccess, modifier: Modifier = Modifier) {
    val palette = LocalGlassPalette.current
    val dark = LocalDarkAppearance.current
    val shape = RoundedCornerShape(CardRadius)
    Column(
        modifier
            .height(CardHeight)
            .clip(shape)
            .background(if (dark) access.tint.copy(alpha = 0.16f) else access.soft)
            .then(
                if (access.enabled) {
                    Modifier.clickable(role = Role.Button, onClickLabel = "Abrir ${access.title}", onClick = access.onClick)
                } else Modifier
            )
            .semantics(mergeDescendants = true) {
                contentDescription = if (access.enabled) "${access.title}. ${access.subtitle}"
                else "${access.title}. ${access.subtitle}. Próximamente."
            }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.size(TileSize).clip(RoundedCornerShape(TileRadius)).background(access.tint),
            contentAlignment = Alignment.Center,
        ) { DeskIcon(access.icon, Modifier.size(24.dp), Color.White) }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(access.title, color = palette.strong, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(access.subtitle, color = palette.muted, fontSize = 12.sp, maxLines = 1)
        }
    }
}
