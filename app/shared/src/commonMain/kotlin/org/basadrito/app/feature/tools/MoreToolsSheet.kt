package org.basadrito.app.feature.tools

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.basadrito.app.designsystem.DeskIcon
import org.basadrito.app.designsystem.DeskIconKind
import org.basadrito.app.designsystem.LocalDarkAppearance
import org.basadrito.app.designsystem.LocalGlassPalette

/*
 * "05. Acceso rápido" (Figma 478:1524). Panel que se abre sobre la página actual:
 * handle, buscador, rejilla de extras, accesos directos y recientes.
 *
 * Tintes del nodo: no tienen rol en LocalGlassPalette (que solo guarda acento, indigo e info),
 * así que se reproducen tal cual y el resto del panel usa roles. El texto sí usa roles:
 * strong para títulos y muted para los subtítulos (#515259 en el diseño).
 */
private val SheetSurface = Color(0xFFFFFFFF) // Hoja        #ffffff
private val SheetHandle = Color(0xFFDDD9E8) // Handle      #ddd9e8
private val SheetScrim = Color(0xFF14102B) // Overlay     rgba(20,16,43,.42)
private val SoftSurface = Color(0xFFF4F2FA) // Accesos barra y Recientes #f4f2fa
private val SearchBorderColor = Color(0xFFE2DFEA) // Buscar borde #e2dfea
private val PromediosSoft = Color(0xFFFDE9EC) // Extra/Promedios fondo
private val PromediosTile = Color(0xFFE5566B) // Extra/Promedios icono
private val MapaSoft = Color(0xFFECE9FF) // Extra/Mapa AR fondo
private val MapaTile = Color(0xFF6C63E0) // Extra/Mapa AR icono
private val ComunidadesSoft = Color(0xFFE3EEFF) // Extra/Comunidades fondo
private val ComunidadesTile = Color(0xFF4C86E0) // Extra/Comunidades icono
private val ConsultorSoft = Color(0xFFE4F5EC) // Extra/Consultor fondo
private val ConsultorTile = Color(0xFF2FA67A) // Extra/Consultor icono

/**
 * Medidas del nodo 478:1524: hoja de 732 px con radio 32, padding 24 y 22 entre bloques; rejilla
 * 2x2 con 12 de separación; tarjetas de 96; barra de accesos con 12 de padding; filas de recientes
 * con 14/8; buscador de 48 de alto con borde de 1.5.
 */
private val SheetHeight = 732.dp
private val SheetRadius = 32.dp
private val SheetPadding = 24.dp
private val BlockGap = 22.dp
private val InnerGap = 12.dp
private val CardHeight = 96.dp
private val CardRadius = 20.dp
private val TileSize = 32.dp
private val TileRadius = 12.dp
private val ShortcutRadius = 20.dp
private val RecentRadius = 16.dp
private val SearchHeight = 48.dp
private val SearchRadius = 16.dp
private val SearchBorderWidth = 1.5.dp
/** Aire inferior para que el contenido no quede bajo la barra flotante (84 en el diseño). */
private val BottomRoom = 96.dp

private data class QuickAccess(
    val title: String,
    val subtitle: String,
    val icon: DeskIconKind,
    val tint: Color,
    val soft: Color,
    val enabled: Boolean,
    val onClick: () -> Unit,
)

private data class QuickShortcut(
    val title: String,
    val icon: DeskIconKind,
    val enabled: Boolean,
    val onClick: () -> Unit,
)

/**
 * "Acceso rápido": panel inferior sobre la página en la que estabas (dashboard, cursos,
 * calendario…). No es un destino: el contenido de debajo sigue montado y atenuado, y al cerrar se
 * vuelve exactamente a esa página. Se cierra con el scrim, arrastrando hacia abajo o con la X de la
 * barra.
 */
@Composable
internal fun QuickAccessSheet(
    recents: List<RecentEntry>,
    onAverages: () -> Unit,
    onMap: () -> Unit,
    onConsultant: () -> Unit,
    onCourses: () -> Unit,
    onCalendar: () -> Unit,
    onCourse: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val dark = LocalDarkAppearance.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    // 0 = hoja arriba, 1 = hoja fuera de pantalla. Empieza fuera y sube al aparecer.
    var fraction by remember { mutableFloatStateOf(1f) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        animate(1f, 0f, animationSpec = spring(stiffness = 380f)) { value, _ -> fraction = value }
    }

    // Los extras sin servicio real (mapa, comunidades) se ocultan desde ToolAvailability.
    val extras =
        buildList {
            add(
                QuickAccess(
                    "Promedios",
                    "Calcula y proyecta",
                    DeskIconKind.CALCULATOR,
                    PromediosTile,
                    PromediosSoft,
                    enabled = true,
                    onClick = onAverages,
                )
            )
            if (ToolAvailability.CAMPUS_MAP) {
                add(
                    QuickAccess(
                        "Mapa AR",
                        "Campus UNJBG",
                        DeskIconKind.MAP_PIN,
                        MapaTile,
                        MapaSoft,
                        enabled = true,
                        onClick = onMap,
                    )
                )
            }
            if (ToolAvailability.COMMUNITIES) {
                add(
                    QuickAccess(
                        "Comunidades",
                        "Grupos de interés",
                        DeskIconKind.USERS,
                        ComunidadesTile,
                        ComunidadesSoft,
                        enabled = false,
                        onClick = {},
                    )
                )
            }
            add(
                QuickAccess(
                    "Consultor",
                    "Dudas UNJBG",
                    DeskIconKind.CHAT,
                    ConsultorTile,
                    ConsultorSoft,
                    enabled = true,
                    onClick = onConsultant,
                )
            )
        }
    // Accesos del diseño; Progreso se oculta mientras no tenga destino.
    val shortcuts =
        buildList {
            add(QuickShortcut("Notas", DeskIconKind.CHART, enabled = true, onClick = onCourses))
            add(
                QuickShortcut(
                    "Asistencia",
                    DeskIconKind.CHECK_CIRCLE,
                    enabled = true,
                    onClick = onCourses,
                )
            )
            if (ToolAvailability.PROGRESS) {
                add(QuickShortcut("Progreso", DeskIconKind.TREND, enabled = false, onClick = {}))
            }
            add(QuickShortcut("Horario", DeskIconKind.CLOCK, enabled = true, onClick = onCalendar))
        }

    val needle = query.trim()
    fun matches(vararg texts: String) =
        needle.isEmpty() || texts.any { it.contains(needle, ignoreCase = true) }
    val visibleExtras = extras.filter { matches(it.title, it.subtitle) }
    val visibleShortcuts = shortcuts.filter { matches(it.title) }
    val visibleRecents = recents.filter { matches(it.title, it.detail) }
    val noResults =
        needle.isNotEmpty() &&
            visibleExtras.isEmpty() &&
            visibleShortcuts.isEmpty() &&
            visibleRecents.isEmpty()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sheetHeight = if (maxHeight < SheetHeight) maxHeight else SheetHeight
        val sheetPx = with(density) { sheetHeight.toPx() }

        val scrimInteraction = remember { MutableInteractionSource() }
        Box(
            Modifier.fillMaxSize()
                .background(SheetScrim.copy(alpha = 0.42f * (1f - fraction)))
                .clickable(
                    interactionSource = scrimInteraction,
                    indication = null,
                    onClickLabel = "Cerrar acceso rápido",
                ) {
                    onClose()
                }
                .semantics {
                    contentDescription = "Contenido atenuado. Toca para cerrar acceso rápido."
                }
        )
        Column(
            Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(sheetHeight)
                .graphicsLayer { translationY = fraction * size.height }
                .clip(RoundedCornerShape(topStart = SheetRadius, topEnd = SheetRadius))
                .background(if (dark) palette.panel else SheetSurface)
                .draggable(
                    orientation = Orientation.Vertical,
                    state =
                        rememberDraggableState { delta ->
                            if (sheetPx > 0f)
                                fraction = (fraction + delta / sheetPx).coerceIn(0f, 1f)
                        },
                    onDragStopped = { velocity ->
                        val dismiss = fraction > 0.32f || velocity > 1200f
                        scope.launch {
                            animate(fraction, if (dismiss) 1f else 0f, velocity) { value, _ ->
                                fraction = value
                            }
                            if (dismiss) onClose()
                        }
                    },
                )
                .semantics(mergeDescendants = false) { paneTitle = "Acceso rápido" }
        ) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Column(
                    Modifier.fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = SheetPadding,
                            end = SheetPadding,
                            top = SheetPadding,
                            bottom = BottomRoom,
                        ),
                    verticalArrangement = Arrangement.spacedBy(BlockGap),
                ) {
                    if (visibleExtras.isNotEmpty()) {
                        SheetSection("Extras") { ExtrasGrid(visibleExtras) }
                    }
                    if (visibleShortcuts.isNotEmpty()) {
                        SheetSection("Accesos directos") { ShortcutBar(visibleShortcuts) }
                    }
                    if (visibleRecents.isNotEmpty()) {
                        SheetSection("Recientes") {
                            RecentsList(visibleRecents, onCourse)
                        }
                    }
                    if (noResults) {
                        Text(
                            "Sin resultados para «$needle»",
                            color = palette.muted,
                            fontSize = 12.sp,
                        )
                    }
                    QuickAccessSearch(query) { query = it }
                }
                // Handle 40x4 centrado, a 8 px del borde superior.
                Box(
                    Modifier.align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                        .size(width = 40.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(SheetHandle)
                        .semantics { contentDescription = "Arrastra hacia abajo para cerrar" }
                )
            }
        }
    }
}

/** Bloque de la hoja: título 15 bold y 12 de separación con su contenido. */
@Composable
private fun SheetSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(InnerGap)) {
        Text(
            title,
            color = LocalGlassPalette.current.strong,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
        )
        content()
    }
}

/** Rejilla 2x2 con 12 de separación; las tarjetas se reparten el ancho. */
@Composable
private fun ExtrasGrid(extras: List<QuickAccess>) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(InnerGap)) {
        extras.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(InnerGap)) {
                row.forEach { QuickAccessCard(it, Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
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
                    Modifier.clickable(
                        role = Role.Button,
                        onClickLabel = "Abrir ${access.title}",
                        onClick = access.onClick,
                    )
                } else Modifier
            )
            .semantics(mergeDescendants = true) {
                contentDescription =
                    if (access.enabled) "${access.title}. ${access.subtitle}"
                    else "${access.title}. ${access.subtitle}. Próximamente."
            }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.size(TileSize).clip(RoundedCornerShape(TileRadius)).background(access.tint),
            contentAlignment = Alignment.Center,
        ) {
            DeskIcon(access.icon, Modifier.size(24.dp), Color.White)
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                access.title,
                color = palette.strong,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(access.subtitle, color = palette.muted, fontSize = 12.sp, maxLines = 1)
        }
    }
}

/** Accesos directos en una barra única: fondo suave, radio 20, padding 12 e icono 24 + texto 12. */
@Composable
private fun ShortcutBar(shortcuts: List<QuickShortcut>) {
    val palette = LocalGlassPalette.current
    val dark = LocalDarkAppearance.current
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(ShortcutRadius))
            .background(if (dark) palette.card else SoftSurface)
            .padding(12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        shortcuts.forEach { shortcut ->
            Column(
                Modifier.clip(RoundedCornerShape(12.dp))
                    .then(
                        if (shortcut.enabled) {
                            Modifier.clickable(
                                role = Role.Button,
                                onClickLabel = "Abrir ${shortcut.title}",
                                onClick = shortcut.onClick,
                            )
                        } else Modifier
                    )
                    .semantics(mergeDescendants = true) {
                        contentDescription =
                            if (shortcut.enabled) shortcut.title
                            else "${shortcut.title}. Próximamente."
                    }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DeskIcon(
                    shortcut.icon,
                    Modifier.size(24.dp),
                    if (shortcut.enabled) palette.strong else palette.faint,
                )
                Text(
                    shortcut.title,
                    color = if (shortcut.enabled) palette.strong else palette.faint,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Recientes: filas de fondo suave, radio 16, padding 14/8, icono 24 y 8 de separación. */
@Composable
private fun RecentsList(recents: List<RecentEntry>, onCourse: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        recents.forEach { entry ->
            RecentEntryRow(entry, onClick = entry.courseId?.let { id -> { onCourse(id) } })
        }
    }
}

@Composable
private fun RecentEntryRow(entry: RecentEntry, onClick: (() -> Unit)?) {
    val palette = LocalGlassPalette.current
    val dark = LocalDarkAppearance.current
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(RecentRadius))
            .background(if (dark) palette.card else SoftSurface)
            .then(
                if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick)
                else Modifier
            )
            .semantics(mergeDescendants = true) {
                contentDescription = "${entry.title}. ${entry.detail}"
            }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(24.dp).clip(RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            DeskIcon(
                entry.icon,
                Modifier.size(24.dp),
                if (entry.kind == RecentKind.CLASS) palette.info else palette.accent,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                entry.title,
                color = palette.strong,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                entry.detail,
                color = palette.muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Buscador: 48 de alto, borde 1.5, radio 16, padding 14, icono 24 y texto 14. */
@Composable
private fun QuickAccessSearch(query: String, onQueryChange: (String) -> Unit) {
    val palette = LocalGlassPalette.current
    val dark = LocalDarkAppearance.current
    val shape = RoundedCornerShape(SearchRadius)
    val interaction = remember { MutableInteractionSource() }
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier =
            Modifier.fillMaxWidth()
                .height(SearchHeight)
                .clip(shape)
                .background(if (dark) palette.card else SheetSurface)
                .border(
                    BorderStroke(
                        SearchBorderWidth,
                        if (dark) palette.cardBorder else SearchBorderColor,
                    ),
                    shape,
                )
                .semantics { contentDescription = "Buscar en acceso rápido" },
        textStyle = TextStyle(color = palette.strong, fontSize = 14.sp),
        singleLine = true,
        cursorBrush = SolidColor(palette.accent),
        interactionSource = interaction,
        decorationBox = { input ->
            Row(
                Modifier.fillMaxSize().padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DeskIcon(DeskIconKind.SEARCH, Modifier.size(24.dp), palette.faint)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text("Buscar", color = palette.faint, fontSize = 14.sp, maxLines = 1)
                    }
                    input()
                }
                if (query.isNotEmpty()) {
                    Box(
                        Modifier.size(24.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClickLabel = "Borrar búsqueda") {
                                onQueryChange("")
                            }
                            .semantics { contentDescription = "Borrar búsqueda" },
                        contentAlignment = Alignment.Center,
                    ) {
                        DeskIcon(DeskIconKind.CLOSE, Modifier.size(16.dp), palette.muted)
                    }
                }
            }
        },
    )
}
