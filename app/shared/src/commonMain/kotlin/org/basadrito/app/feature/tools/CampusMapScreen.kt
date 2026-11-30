package org.basadrito.app.feature.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.Instant
import org.basadrito.app.designsystem.*
import org.basadrito.app.domain.academic.AcademicFeed
import org.basadrito.app.domain.courses.CourseSummary
import org.basadrito.app.feature.dashboard.courseDisplayName

/**
 * "Mapa AR del campus". El mapa es una ilustración dibujada con Compose; las ubicaciones, el aula y
 * la próxima clase provienen del horario real. La distancia y la realidad aumentada no tienen
 * fuente en escritorio.
 */
@Composable
internal fun CampusMapScreen(
    courses: List<CourseSummary>,
    academic: AcademicFeed,
    now: Instant,
    onBack: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val places =
        remember(courses, academic.snapshot.classes, now) {
            campusPlaces(courses, academic.snapshot.classes, now)
        }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("Todo") }
    var selectedName by rememberSaveable { mutableStateOf("") }
    var layers by rememberSaveable { mutableStateOf(true) }
    var zoom by rememberSaveable { mutableStateOf(1f) }
    val visible =
        remember(places, query, filter) {
            places.filter { place ->
                (query.isBlank() ||
                    place.name.matchesQuery(query) ||
                    place.course.orEmpty().matchesQuery(query)) && place.matchesFilter(filter)
            }
        }
    val active =
        places.firstOrNull { selectedName.isNotBlank() && it.name == selectedName }
            ?: visible.firstOrNull()
            ?: places.firstOrNull()
    val nearby = places.filter { it.name != active?.name }.take(3)

    Column(Modifier.fillMaxSize()) {
        if (!LocalShellBackAvailable.current) {
            DesktopOutlinePill(
                label = "Más herramientas",
                onClick = onBack,
                leading = {
                    DeskIcon(DeskIconKind.ARROW_LEFT, Modifier.size(13.dp), palette.muted)
                },
            )
            Spacer(Modifier.height(10.dp))
        }
        DesktopPageHeader(
            title = "Mapa AR del campus",
            subtitle =
                "Ubica aulas, laboratorios y servicios de la UNJBG. La realidad aumentada se abre desde tu celular.",
        )
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            CampusMapPanel(
                modifier = Modifier.weight(2.05f).fillMaxHeight(),
                places = places,
                visible = visible,
                selected = active,
                query = query,
                onQuery = { query = it },
                filter = filter,
                onFilter = { filter = it },
                layers = layers,
                onLayers = { layers = !layers },
                zoom = zoom,
                onZoomIn = { zoom = (zoom + 0.2f).coerceAtMost(1.6f) },
                onZoomOut = { zoom = (zoom - 0.2f).coerceAtLeast(1f) },
                onCenter = {
                    zoom = 1f
                    selectedName = visible.firstOrNull()?.name ?: ""
                },
                onSelect = { selectedName = it.name },
            )
            Column(
                Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SelectedPlaceCard(active, now)
                AugmentedRealityCard()
                NearbyPlacesCard(
                    nearby = nearby,
                    hasPlaces = places.isNotEmpty(),
                    onSelect = {
                        query = ""
                        filter = "Todo"
                        selectedName = it.name
                    },
                )
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun MapSideCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalGlassPalette.current
    DesktopCard(
        modifier = modifier.fillMaxWidth(),
        radius = 24.dp,
        padding = 20.dp,
        color = palette.panel,
        borderColor = palette.panelBorder,
        content = content,
    )
}

@Composable
private fun SelectedPlaceCard(place: CampusPlace?, now: Instant) {
    val palette = LocalGlassPalette.current
    MapSideCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(48.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(palette.indigo.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                DeskIcon(DeskIconKind.MAP_PIN, Modifier.size(22.dp), palette.indigo)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    place?.name ?: "Sin ubicación",
                    color = palette.strong,
                    fontSize = 19.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    place?.let { "${it.kind.label} · ${it.course ?: "Horario UNJBG"}" }
                        ?: "El horario de Intranet no reporta aulas todavía",
                    color = palette.faint,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            DeskIcon(DeskIconKind.CLOCK, Modifier.size(15.dp), palette.muted)
            Text(
                "A pie: — · sin dato en el horario",
                color = palette.muted,
                fontSize = 11.sp,
                lineHeight = 15.sp,
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            DeskIcon(DeskIconKind.CALENDAR, Modifier.size(15.dp), palette.muted)
            val current = place
            val row = current?.nextClass
            Text(
                when {
                    current == null -> "Sin próxima clase registrada"
                    row == null -> "Sin próxima clase para ${current.course ?: "este ambiente"}"
                    else ->
                        "${current.course ?: courseDisplayName(row.course)} · " +
                            "${relativeDayLabel(row, now).replaceFirstChar { it.uppercase() }} " +
                            "${row.startTime} – ${row.endTime}"
                },
                color = palette.muted,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier.fillMaxWidth()
                .height(40.dp)
                .clip(RoundedCornerShape(50))
                .background(palette.track.copy(alpha = 0.5f))
                .semantics { contentDescription = "Cómo llegar. Disponible en la app móvil." }
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                DeskIcon(DeskIconKind.MAP_PIN, Modifier.size(15.dp), palette.faint)
                Text(
                    "Cómo llegar",
                    color = palette.faint,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("Disponible en la app móvil", color = palette.faint, fontSize = 10.sp)
    }
}

@Composable
private fun AugmentedRealityCard() {
    DesktopAccentCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            QrCode(Modifier.size(112.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Ver en realidad aumentada",
                    color = Color.White,
                    fontSize = 17.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                )
                Text(
                    "Escanea el código con la app Basadrito de tu celular y sigue las flechas sobre la cámara.",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    maxLines = 4,
                )
                Row(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.18f))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    DeskIcon(DeskIconKind.SPARKLES, Modifier.size(12.dp), Color.White)
                    Text(
                        "Solo en móvil",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun NearbyPlacesCard(
    nearby: List<CampusPlace>,
    hasPlaces: Boolean,
    onSelect: (CampusPlace) -> Unit,
) {
    val palette = LocalGlassPalette.current
    MapSideCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Lugares cercanos",
                Modifier.weight(1f),
                color = palette.strong,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "Ver todos",
                color = palette.faint,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier =
                    Modifier.semantics {
                        contentDescription = "Ver todos los lugares. No disponible todavía."
                    },
            )
        }
        Spacer(Modifier.height(10.dp))
        when {
            !hasPlaces -> DesktopEmpty("Sin ubicaciones del horario para mostrar.")
            nearby.isEmpty() -> DesktopEmpty("No hay otras ubicaciones registradas en tu horario.")
            else ->
                nearby.forEach { place ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(role = Role.Button) { onSelect(place) }
                            .semantics {
                                contentDescription =
                                    "${place.name}. ${place.kind.label}. Distancia sin dato."
                            }
                            .padding(vertical = 8.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            Modifier.size(34.dp)
                                .clip(CircleShape)
                                .background(palette.indigo.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            DeskIcon(DeskIconKind.PIN, Modifier.size(16.dp), palette.indigo)
                        }
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                place.name,
                                color = palette.strong,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${place.kind.label} · ${place.course ?: "Horario UNJBG"}",
                                color = palette.faint,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            "—",
                            color = palette.muted,
                            fontSize = 11.sp,
                            modifier =
                                Modifier.semantics { contentDescription = "Distancia sin dato" },
                        )
                        DeskIcon(DeskIconKind.CHEVRON_RIGHT, Modifier.size(14.dp), palette.faint)
                    }
                }
        }
    }
}

/* ------------------------------------------------------------------ mapa */

private data class MapRect(val x: Float, val y: Float, val w: Float, val h: Float) {
    val cx: Float
        get() = x + w / 2f

    val cy: Float
        get() = y + h / 2f
}

private val campusBlocks =
    listOf(
        MapRect(0.06f, 0.14f, 0.34f, 0.21f),
        MapRect(0.57f, 0.14f, 0.28f, 0.21f),
        MapRect(0.06f, 0.55f, 0.28f, 0.22f),
        MapRect(0.57f, 0.55f, 0.25f, 0.22f),
        MapRect(0.06f, 0.84f, 0.34f, 0.09f),
        MapRect(0.57f, 0.84f, 0.28f, 0.09f),
    )

@Composable
private fun CampusMapPanel(
    modifier: Modifier,
    places: List<CampusPlace>,
    visible: List<CampusPlace>,
    selected: CampusPlace?,
    query: String,
    onQuery: (String) -> Unit,
    filter: String,
    onFilter: (String) -> Unit,
    layers: Boolean,
    onLayers: () -> Unit,
    zoom: Float,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onCenter: () -> Unit,
    onSelect: (CampusPlace) -> Unit,
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(30.dp)
    Box(
        modifier
            .clip(shape)
            .background(palette.card)
            .border(BorderStroke(1.dp, palette.panelBorder), shape)
    ) {
        BoxWithConstraints(
            Modifier.fillMaxSize().graphicsLayer(scaleX = zoom, scaleY = zoom).semantics {
                contentDescription = "Mapa estilizado del campus UNJBG"
            }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val street = palette.panel
                drawRect(
                    street,
                    Offset(0f, size.height * 0.44f),
                    Size(size.width, size.height * 0.055f),
                )
                drawRect(
                    street,
                    Offset(0f, size.height * 0.795f),
                    Size(size.width, size.height * 0.035f),
                )
                drawRect(
                    street,
                    Offset(size.width * 0.475f, 0f),
                    Size(size.width * 0.055f, size.height),
                )
                drawRect(
                    street,
                    Offset(size.width * 0.895f, 0f),
                    Size(size.width * 0.03f, size.height),
                )
                campusBlocks.forEachIndexed { index, rect ->
                    val accent = desktopCourseAccent(index)
                    drawRoundRect(
                        accent.copy(alpha = if (layers) 0.26f else 0.14f),
                        Offset(size.width * rect.x, size.height * rect.y),
                        Size(size.width * rect.w, size.height * rect.h),
                        CornerRadius(18.dp.toPx()),
                    )
                }
                // Área verde entre pabellones.
                drawRoundRect(
                    palette.info.copy(alpha = 0.18f),
                    Offset(size.width * 0.375f, size.height * 0.55f),
                    Size(size.width * 0.085f, size.height * 0.22f),
                    CornerRadius(24.dp.toPx()),
                )
                // "Tú estás aquí" en el cruce principal.
                val you = Offset(size.width * 0.5025f, size.height * 0.4675f)
                drawCircle(palette.strong.copy(alpha = 0.16f), 14.dp.toPx(), you)
                drawCircle(palette.strong, 5.dp.toPx(), you)
            }
            if (layers) {
                visible.forEach { place ->
                    val slot = places.indexOf(place)
                    if (slot !in campusBlocks.indices) return@forEach
                    val rect = campusBlocks[slot]
                    Column(
                        Modifier.offset(
                            x = maxWidth * rect.x + 14.dp,
                            y = maxHeight * (rect.y + rect.h) - 26.dp,
                        )
                    ) {
                        Text(
                            place.name,
                            color = palette.strong,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(place.kind.label, color = palette.faint, fontSize = 8.sp, maxLines = 1)
                    }
                }
            }
            visible.forEach { place ->
                val slot = places.indexOf(place)
                if (slot !in campusBlocks.indices) return@forEach
                val rect = campusBlocks[slot]
                val isSelected = place.name == selected?.name
                val pinSize = if (isSelected) 38.dp else 28.dp
                Box(
                    Modifier.offset(
                            x = maxWidth * rect.cx - pinSize / 2,
                            y = maxHeight * rect.cy - pinSize / 2,
                        )
                        .size(pinSize)
                        .clip(CircleShape)
                        .background(if (isSelected) palette.strong else palette.panel)
                        .border(BorderStroke(1.dp, palette.cardBorder), CircleShape)
                        .clickable(role = Role.Button) { onSelect(place) }
                        .semantics {
                            contentDescription =
                                "${place.name}, ${place.kind.label}." +
                                    (if (isSelected) " Seleccionado." else "")
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    DeskIcon(
                        DeskIconKind.PIN,
                        Modifier.size(if (isSelected) 20.dp else 15.dp),
                        if (isSelected) palette.base else palette.strong,
                    )
                }
                if (isSelected) {
                    Box(
                        Modifier.offset(
                                x = maxWidth * rect.cx - 46.dp,
                                y = maxHeight * rect.cy - 56.dp,
                            )
                            .widthIn(min = 64.dp)
                            .clip(RoundedCornerShape(50))
                            .background(palette.strong)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            place.name,
                            color = palette.base,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        // Controles fijos (no se escalan con el zoom).
        Column(Modifier.align(Alignment.TopStart).padding(18.dp).widthIn(max = 360.dp)) {
            DesktopSearchField(
                query = query,
                onQuery = onQuery,
                placeholder = "Buscar aula, laboratorio o servicio",
                modifier = Modifier.fillMaxWidth(),
                leading = { DeskIcon(DeskIconKind.SEARCH, Modifier.size(16.dp), palette.faint) },
            )
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("Todo", "Aulas", "Laboratorios", "Servicios", "Biblioteca").forEach { option
                    ->
                    DesktopPill(
                        option,
                        selected = filter == option,
                        height = 30.dp,
                        onClick = { onFilter(option) },
                    )
                }
            }
        }
        Column(
            Modifier.align(Alignment.TopEnd).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                Modifier.clip(RoundedCornerShape(50))
                    .background(palette.panel)
                    .border(BorderStroke(1.dp, palette.cardBorder), RoundedCornerShape(50))
            ) {
                DesktopIconCircle(
                    "Acercar el mapa",
                    onClick = if (zoom < 1.6f) onZoomIn else null,
                    size = 34.dp,
                    background = Color.Transparent,
                    enabled = zoom < 1.6f,
                ) {
                    DeskIcon(
                        DeskIconKind.PLUS,
                        Modifier.size(15.dp),
                        if (zoom < 1.6f) palette.strong else palette.faint,
                    )
                }
                DesktopIconCircle(
                    "Alejar el mapa",
                    onClick = if (zoom > 1f) onZoomOut else null,
                    size = 34.dp,
                    background = Color.Transparent,
                    enabled = zoom > 1f,
                ) {
                    Text(
                        "−",
                        color = if (zoom > 1f) palette.strong else palette.faint,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            DesktopIconCircle("Centrar el mapa", onCenter, size = 34.dp) {
                DeskIcon(DeskIconKind.TARGET, Modifier.size(15.dp), palette.muted)
            }
            DesktopIconCircle(
                "Mostrar u ocultar capas",
                onLayers,
                size = 34.dp,
                background = if (layers) palette.strong else palette.panel,
            ) {
                DeskIcon(
                    DeskIconKind.LAYERS,
                    Modifier.size(15.dp),
                    if (layers) palette.base else palette.muted,
                )
            }
        }
        if (places.isEmpty()) {
            Column(
                Modifier.align(Alignment.Center)
                    .padding(24.dp)
                    .widthIn(max = 320.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.panel)
                    .border(BorderStroke(1.dp, palette.panelBorder), RoundedCornerShape(20.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    "Sin ubicaciones del horario",
                    color = palette.strong,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "El mapa es decorativo hasta que Intranet reporte tus aulas y laboratorios.",
                    color = palette.muted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
            }
        } else if (visible.isEmpty()) {
            Column(
                Modifier.align(Alignment.Center)
                    .padding(24.dp)
                    .widthIn(max = 300.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.panel)
                    .border(BorderStroke(1.dp, palette.panelBorder), RoundedCornerShape(20.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    "Sin resultados",
                    color = palette.strong,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Prueba con otro filtro o borra la búsqueda.",
                    color = palette.muted,
                    fontSize = 11.sp,
                )
            }
        }
        Row(
            Modifier.align(Alignment.BottomEnd)
                .padding(18.dp)
                .clip(RoundedCornerShape(50))
                .background(palette.panel)
                .border(BorderStroke(1.dp, palette.cardBorder), RoundedCornerShape(50))
                .padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DeskIcon(DeskIconKind.SPARKLES, Modifier.size(13.dp), palette.indigo)
            Text(
                "Realidad aumentada disponible en la app móvil",
                color = palette.muted,
                fontSize = 9.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun QrCode(modifier: Modifier = Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(14.dp)).background(Color.White).padding(8.dp).semantics {
            contentDescription = "Código QR para abrir el mapa en realidad aumentada"
        }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val modules = 21
            val cell = size.minDimension / modules
            val ink = Color(0xFF141416)
            fun finder(ox: Int, oy: Int) {
                drawRect(ink, Offset(ox * cell, oy * cell), Size(cell * 7, cell * 7))
                drawRect(
                    Color.White,
                    Offset((ox + 1) * cell, (oy + 1) * cell),
                    Size(cell * 5, cell * 5),
                )
                drawRect(ink, Offset((ox + 2) * cell, (oy + 2) * cell), Size(cell * 3, cell * 3))
            }
            var seed = 0x2F6E2B1
            fun next(): Int {
                seed = seed * 1103515245 + 12345
                return (seed ushr 16) and 0x7FFF
            }
            for (y in 0 until modules) {
                for (x in 0 until modules) {
                    val inFinder =
                        (x < 7 && y < 7) ||
                            (x >= modules - 7 && y < 7) ||
                            (x < 7 && y >= modules - 7)
                    if (inFinder) continue
                    if (next() % 100 < 46) {
                        drawRect(ink, Offset(x * cell, y * cell), Size(cell * 0.92f, cell * 0.92f))
                    }
                }
            }
            finder(0, 0)
            finder(modules - 7, 0)
            finder(0, modules - 7)
        }
    }
}

private fun String.matchesQuery(query: String): Boolean {
    fun fold(text: String) =
        text
            .lowercase()
            .replace('á', 'a')
            .replace('é', 'e')
            .replace('í', 'i')
            .replace('ó', 'o')
            .replace('ú', 'u')
            .replace('ü', 'u')
    return fold(this).contains(fold(query.trim()))
}

private fun CampusPlace.matchesFilter(filter: String): Boolean =
    when (filter) {
        "Aulas" -> kind == PlaceKind.AULA || kind == PlaceKind.AMBIENTE
        "Laboratorios" -> kind == PlaceKind.LABORATORIO
        "Servicios" -> kind == PlaceKind.SERVICIO || kind == PlaceKind.AUDITORIO
        "Biblioteca" -> kind == PlaceKind.BIBLIOTECA
        else -> true
    }
