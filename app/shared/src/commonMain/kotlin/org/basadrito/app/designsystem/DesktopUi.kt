package org.basadrito.app.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Primitivas compartidas por los destinos de escritorio (1440 × 1024 del diseño). Las pantallas
 * componen estas piezas; no repiten radios, alturas ni tipografía.
 */
private val cardShape = RoundedCornerShape(22.dp)

@Composable
fun DesktopPageHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val palette = LocalGlassPalette.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                color = palette.strong,
                fontSize = 32.sp,
                lineHeight = 38.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null)
                Text(
                    subtitle,
                    color = palette.muted,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )
    }
}

@Composable
fun DesktopCard(
    modifier: Modifier = Modifier,
    radius: Dp = 22.dp,
    padding: Dp = 20.dp,
    color: Color = LocalGlassPalette.current.card,
    borderColor: Color = LocalGlassPalette.current.cardBorder,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(radius)
    // Fondo y borde en gradiente vertical, como en Figma: la tarjeta baja de tono
    // hacia abajo y el contorno se apaga de #2b2d3a a #171923.
    Column(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(palette.cardTop, palette.cardBottom)))
            .drawBehind {
                val inset = 0.5.dp.toPx()
                drawRoundRect(
                    brush =
                        Brush.verticalGradient(
                            listOf(palette.cardBorderTop, palette.cardBorderBottom)
                        ),
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - inset * 2, size.height - inset * 2),
                    cornerRadius = CornerRadius(radius.toPx() - inset, radius.toPx() - inset),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
            .padding(padding),
        content = content,
    )
}

/** Panel grande translúcido que agrupa tarjetas, como el contenedor de Notas o Cursos. */
@Composable
fun DesktopPanel(
    modifier: Modifier = Modifier,
    radius: Dp = 28.dp,
    padding: Dp = 24.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(radius)
    Column(
        modifier
            .clip(shape)
            .background(palette.panel)
            .border(BorderStroke(1.dp, palette.panelBorder), shape)
            .padding(padding),
        content = content,
    )
}

@Composable
fun DesktopSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier,
        color = LocalGlassPalette.current.strong,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
fun DesktopLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalGlassPalette.current.faint,
) {
    Text(
        text,
        modifier,
        color = color,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
fun DesktopDivider(modifier: Modifier = Modifier) {
    HorizontalRule(modifier, LocalGlassPalette.current.cardBorder)
}

@Composable
private fun HorizontalRule(modifier: Modifier, color: Color) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

@Composable
fun DesktopProgress(
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
    track: Color = LocalGlassPalette.current.track,
) {
    val shape = RoundedCornerShape(50)
    Box(modifier.fillMaxWidth().height(height).clip(shape).background(track)) {
        Box(
            Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(shape)
                .background(color)
        )
    }
}

@Composable
fun DesktopLegendDot(color: Color, label: String) {
    val palette = LocalGlassPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Text(label, color = palette.faint, fontSize = 10.sp)
    }
}

@Composable
fun DesktopPill(
    label: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    height: Dp = 34.dp,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.height(height)
            .clip(shape)
            .background(if (selected) palette.strong else palette.card)
            .border(
                BorderStroke(1.dp, if (selected) Color.Transparent else palette.cardBorder),
                shape,
            )
            .then(
                if (onClick != null)
                    Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                else Modifier
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        leading?.invoke()
        Text(
            label,
            color = if (selected) palette.base else if (enabled) palette.muted else palette.faint,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
fun DesktopOutlinePill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .height(38.dp)
            .clip(shape)
            .background(palette.card)
            .border(BorderStroke(1.dp, palette.cardBorder), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        leading?.invoke()
        Text(
            label,
            color = if (enabled) palette.strong else palette.faint,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
fun DesktopSolidPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .height(38.dp)
            .clip(shape)
            .background(palette.strong)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        leading?.invoke()
        Text(
            label,
            color = palette.base,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
fun DesktopIconCircle(
    description: String,
    onClick: (() -> Unit)? = null,
    size: Dp = 30.dp,
    background: Color = LocalGlassPalette.current.card,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier.size(size)
            .clip(CircleShape)
            .background(background)
            .then(
                if (onClick != null)
                    Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                else Modifier
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
fun DesktopBadge(
    text: String,
    color: Color = LocalGlassPalette.current.accent,
    background: Color = color.copy(alpha = 0.13f),
    modifier: Modifier = Modifier,
) {
    val panel = LocalGlassPalette.current.panel
    val ink =
        androidx.compose.runtime.remember(color, background, panel) {
            val base = background.compositeOver(panel)
            val surface = base.luminance() + .05f
            val end = if (surface > .23f) Color.Black else Color.White
            var tone = color
            for (step in 1..10) {
                val text = tone.compositeOver(base).luminance() + .05f
                if (maxOf(text, surface) / minOf(text, surface) >= 4.5f) break
                tone = lerp(color, end, step / 10f)
            }
            tone
        }
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = ink,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
fun DesktopStat(
    value: String,
    label: String,
    unit: String? = null,
    modifier: Modifier = Modifier,
    valueColor: Color? = null,
    labelMaxLines: Int = 1,
) {
    val palette = LocalGlassPalette.current
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                value,
                color = valueColor ?: palette.strong,
                fontSize = 24.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            if (unit != null)
                Text(
                    unit,
                    color = palette.faint,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    modifier = Modifier.padding(bottom = 3.dp),
                )
        }
        Text(
            label,
            color = palette.faint,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            maxLines = labelMaxLines,
        )
    }
}

@Composable
fun DesktopEmpty(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier,
        color = LocalGlassPalette.current.faint,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    )
}

@Composable
fun DesktopAccentCard(
    modifier: Modifier = Modifier,
    color: Color = LocalAppColorPalette.current.light,
    radius: Dp = 22.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Box(modifier.clip(shape).background(color), propagateMinConstraints = true) {
        if (LocalAppearancePreferences.current?.backgroundGradient?.collectAsState()?.value == true) {
            Dither(Modifier.matchParentSize(), cover = color)
        }
        Column(Modifier.fillMaxWidth().padding(20.dp), content = content)
    }
}

/** Chip de día L..S usado por Cursos y Horario. */
@Composable
fun DesktopDayMarks(activeDays: Set<String>, accent: Color, modifier: Modifier = Modifier) {
    val palette = LocalGlassPalette.current
    val days = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado")
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        days.forEachIndexed { index, day ->
            val active = activeDays.contains(day)
            Box(
                Modifier.size(20.dp)
                    .clip(CircleShape)
                    .background(if (active) accent else palette.card)
                    .semantics {
                        contentDescription = "$day: ${if (active) "con clase" else "sin clase"}"
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    listOf("L", "M", "X", "J", "V", "S")[index],
                    color = if (active) palette.onAccent else palette.faint,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Cuadro de inicial/acento para cursos; sustituye iconos de asignatura del diseño. */
@Composable
fun DesktopCourseGlyph(index: Int, modifier: Modifier = Modifier, size: Dp = 34.dp) {
    val accent = desktopCourseAccent(index)
    Box(
        modifier.size(size).clip(RoundedCornerShape(11.dp)).background(accent.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(size * 0.42f).clip(RoundedCornerShape(4.dp)).background(accent))
    }
}

/** Acentos estables por posición de curso, equivalentes a los del diseño. */
fun desktopCourseAccent(index: Int): Color =
    when (index.mod(6)) {
        0 -> Color(0xFF4C86E9)
        1 -> Color(0xFFF25D7D)
        2 -> Color(0xFF29C2D6)
        3 -> Color(0xFFF2A03F)
        4 -> Color(0xFF7B6CF0)
        5 -> Color(0xFF49C79A)
        else -> Color(0xFF4C86E9)
    }

@Composable
fun DesktopSearchField(
    query: String,
    onQuery: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .height(44.dp)
            .clip(shape)
            .background(palette.card)
            .border(BorderStroke(1.dp, palette.cardBorder), shape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        leading?.invoke()
        Box(Modifier.weight(1f)) {
            if (query.isEmpty())
                Text(placeholder, color = palette.faint, fontSize = 12.sp, maxLines = 1)
            androidx.compose.foundation.text.BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle =
                    androidx.compose.ui.text.TextStyle(color = palette.strong, fontSize = 12.sp),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(palette.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
