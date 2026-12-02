package org.basadrito.app.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as GraphicsCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.roundToInt

/**
 * Roles de la home de escritorio. Las pantallas consumen roles, nunca los hex directos del archivo.
 */
data class GlassPalette(
    val base: Color,
    val panel: Color,
    val panelBorder: Color,
    val pill: Color,
    val card: Color,
    val cardBorder: Color,
    val strong: Color,
    val muted: Color,
    val faint: Color,
    val accent: Color,
    val accentSoft: Color,
    val info: Color,
    val indigo: Color,
    val track: Color,
    val warning: Color,
    val warningSoft: Color,
    val meshWarm: Color,
    val meshRed: Color,
    val meshDeep: Color,
    val onAccent: Color,
    val glow: Color,
    /** Gradiente vertical de tarjetas y píldoras (Figma: card-top → card-bottom). */
    val cardTop: Color = card,
    val cardBottom: Color = card,
    val cardBorderTop: Color = cardBorder,
    val cardBorderBottom: Color = cardBorder,
    val pillTop: Color = pill,
    val pillBottom: Color = pill,
)

/**
 * Tokens de Figma «Basadrito — Diseño del producto» (nodo 1064:2420, tema oscuro). fondo #060b14 ·
 * tarjeta #10111a→#090a13 · borde #28364a · acento #6d4aff.
 */
val DarkGlass =
    GlassPalette(
        base = Color(0xFF05060F),
        panel = Color(0xFF10111A),
        panelBorder = Color(0xFF28364A),
        pill = Color(0xFF10111A),
        card = Color(0xFF10111A),
        cardBorder = Color(0xFF2B2D3A),
        strong = Color(0xFFF7F9FC),
        muted = Color(0xFF9AA9BF),
        faint = Color(0xFF7A879E),
        accent = Color(0xFF6D4AFF),
        accentSoft = Color(0xFF201B38),
        info = Color(0xFFB8A5FF),
        indigo = Color(0xFF5537D9),
        track = Color(0xFF28364A),
        warning = Color(0xFFFF6B5E),
        warningSoft = Color(0xFFFF6B5E).copy(alpha = 0.18f),
        meshWarm = Color(0xFF2A1B4D),
        meshRed = Color(0xFF1B2340),
        meshDeep = Color(0xFF05060F),
        onAccent = Color.White,
        glow = Color(0xFF7254B7).copy(alpha = 0.25f),
        cardTop = Color(0xFF10111A),
        cardBottom = Color(0xFF090A13),
        cardBorderTop = Color(0xFF2B2D3A),
        cardBorderBottom = Color(0xFF171923),
        pillTop = Color(0xFF10111A),
        pillBottom = Color(0xFF090A13),
    )

/** Mismos tokens en claro (nodo 932:2453): fondo #f7f9fc · tarjeta #ffffff · acento #6d4aff. */
val LightGlass =
    GlassPalette(
        base = Color(0xFFF7F9FC),
        panel = Color(0xFFFFFFFF),
        panelBorder = Color(0xFFE0E0E4),
        pill = Color(0xFFFFFFFF),
        card = Color(0xFFFFFFFF),
        cardBorder = Color(0xFFE8ECF2),
        strong = Color(0xFF111827),
        muted = Color(0xFF667085),
        faint = Color(0xFF646D7A),
        accent = Color(0xFF6D4AFF),
        accentSoft = Color(0xFFE9E5FF),
        info = Color(0xFF5537D9),
        indigo = Color(0xFF5537D9),
        track = Color(0xFFE3E3E0),
        warning = Color(0xFFFF6B5E),
        warningSoft = Color(0xFFFF6B5E).copy(alpha = 0.12f),
        meshWarm = Color(0xFFE9E5FF),
        meshRed = Color(0xFFF2ECFF),
        meshDeep = Color(0xFFEAF0FA),
        onAccent = Color.White,
        glow = Color(0xFF6D4AFF).copy(alpha = 0.10f),
        cardTop = Color(0xFFFFFFFF),
        cardBottom = Color(0xFFF7F9FC),
        cardBorderTop = Color(0xFFE0E0E4),
        cardBorderBottom = Color(0xFFE8ECF2),
        pillTop = Color(0xFFFFFFFF),
        pillBottom = Color(0xFFF7F9FC),
    )

val LocalGlassPalette = staticCompositionLocalOf { DarkGlass }

/** Alto de la franja de botones nativos. La UI entera nace debajo de ella. */
val LocalWindowCaptionHeight = staticCompositionLocalOf { 0.dp }

/**
 * Malla de cuatro auras; se cachea a baja resolución para que el resize no la rasterice a tamaño
 * completo.
 */
@Composable
fun MeshBackdrop(modifier: Modifier = Modifier, enabled: Boolean = true) {
    val palette = LocalGlassPalette.current
    val dark = LocalDarkAppearance.current
    Spacer(
        modifier.drawWithCache {
            if (!enabled || size.width < 1f || size.height < 1f) {
                onDrawBehind { drawRect(palette.base) }
            } else {
                val mesh = renderMesh(palette, dark, size)
                onDrawBehind {
                    drawRect(palette.base)
                    drawImage(
                        image = mesh,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(mesh.width, mesh.height),
                        dstOffset = IntOffset.Zero,
                        dstSize =
                            IntSize(
                                size.width.roundToInt().coerceAtLeast(1),
                                size.height.roundToInt().coerceAtLeast(1),
                            ),
                        filterQuality = FilterQuality.Low,
                    )
                }
            }
        }
    )
}

private const val MeshResolutionScale = 0.28f

private fun renderMesh(palette: GlassPalette, dark: Boolean, source: Size): ImageBitmap {
    val width = (source.width * MeshResolutionScale).roundToInt().coerceAtLeast(1)
    val height = (source.height * MeshResolutionScale).roundToInt().coerceAtLeast(1)
    val bitmap = ImageBitmap(width, height)
    CanvasDrawScope().draw(
        Density(1f),
        LayoutDirection.Ltr,
        GraphicsCanvas(bitmap),
        Size(width.toFloat(), height.toFloat()),
    ) {
        drawRect(palette.base)
        val strength = if (dark) 1f else 0.72f
        val span = size.maxDimension
        // Cálido arriba a la izquierda, rosa arriba a la derecha y azul abajo: el diseño light.
        aura(
            Offset(size.width * 0.30f, size.height * 0.22f),
            span * 0.58f,
            palette.meshWarm,
            0.46f * strength,
        )
        aura(
            Offset(size.width * 0.86f, size.height * 0.26f),
            span * 0.50f,
            palette.meshRed,
            0.38f * strength,
        )
        aura(
            Offset(size.width * 0.18f, size.height * 0.64f),
            span * 0.55f,
            palette.meshDeep,
            0.52f * strength,
        )
        aura(
            Offset(size.width * 0.78f, size.height * 0.78f),
            span * 0.48f,
            palette.meshRed,
            0.30f * strength,
        )
    }
    return bitmap
}

/** Solo se pinta dentro del círculo: así ninguna aura deja un borde rectangular. */
private fun DrawScope.aura(center: Offset, radius: Float, color: Color, alpha: Float) {
    drawCircle(
        brush =
            Brush.radialGradient(
                0f to color.copy(alpha = alpha),
                0.40f to color.copy(alpha = alpha * 0.52f),
                0.72f to color.copy(alpha = alpha * 0.14f),
                1f to color.copy(alpha = 0f),
                center = center,
                radius = radius,
            ),
        radius = radius,
        center = center,
    )
}

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    radius: Dp = 60.dp,
    color: Color = LocalGlassPalette.current.panel,
    borderColor: Color = LocalGlassPalette.current.panelBorder,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Box(
        modifier.clip(shape).background(color).border(BorderStroke(1.dp, borderColor), shape),
        content = content,
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    radius: Dp = 20.dp,
    color: Color = LocalGlassPalette.current.card,
    borderColor: Color = LocalGlassPalette.current.cardBorder,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Column(
        modifier.clip(shape).background(color).border(BorderStroke(1.dp, borderColor), shape),
        content = content,
    )
}

@Composable
fun GlassPill(
    modifier: Modifier = Modifier,
    height: Dp = 62.dp,
    radius: Dp? = null,
    color: Color? = null,
    borderColor: Color? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(radius ?: (height / 2))
    // Sin color explícito la píldora usa el gradiente del diseño (riel y cabecera);
    // los usos que pasan un color propio (acento, tinte…) siguen planos.
    val fill =
        if (color == null) {
            Brush.verticalGradient(listOf(palette.pillTop, palette.pillBottom))
        } else {
            Brush.verticalGradient(listOf(color, color))
        }
    // En Figma las píldoras de la cabecera y del riel no llevan contorno: solo el
    // degradado. El borde se dibuja únicamente si el llamador lo pide.
    val base = modifier.height(height).clip(shape).background(fill)
    val shaped =
        if (borderColor != null) base.border(BorderStroke(1.dp, borderColor), shape) else base
    Row(
        shaped.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Etiqueta pequeña usada por encabezados y leyendas. */
@Composable
fun GlassLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalGlassPalette.current.muted,
) {
    Text(
        text,
        modifier,
        color = color,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
fun GlassSectionTitle(text: String, modifier: Modifier = Modifier) {
    val palette = LocalGlassPalette.current
    Text(
        text,
        modifier,
        color = palette.strong,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
    )
}

/* Iconos dibujados: mismos trazos que el diseño, sin depender de assets remotos. */

@Composable
fun SunIcon(modifier: Modifier = Modifier, color: Color = LocalGlassPalette.current.strong) {
    Canvas(modifier.semantics { contentDescription = "Tema claro" }) {
        val stroke = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round)
        val r = size.minDimension * 0.22f
        drawCircle(color, r, center, style = stroke)
        repeat(8) { index ->
            val angle = PI / 4 * index
            val from =
                Offset(
                    center.x + (r * 1.55f) * kotlin.math.cos(angle).toFloat(),
                    center.y + (r * 1.55f) * kotlin.math.sin(angle).toFloat(),
                )
            val to =
                Offset(
                    center.x + (r * 2.15f) * kotlin.math.cos(angle).toFloat(),
                    center.y + (r * 2.15f) * kotlin.math.sin(angle).toFloat(),
                )
            drawLine(color, from, to, 1.6.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

@Composable
fun MoonIcon(modifier: Modifier = Modifier, color: Color = LocalGlassPalette.current.strong) {
    Canvas(modifier.semantics { contentDescription = "Tema oscuro" }) {
        val w = size.width
        val h = size.height
        val path =
            Path().apply {
                moveTo(w * 0.66f, h * 0.08f)
                cubicTo(w * 0.20f, h * 0.16f, w * 0.20f, h * 0.84f, w * 0.66f, h * 0.92f)
                cubicTo(w * 0.36f, h * 0.76f, w * 0.36f, h * 0.24f, w * 0.66f, h * 0.08f)
                close()
            }
        drawPath(path, color)
    }
}

@Composable
fun SearchIcon(modifier: Modifier = Modifier, color: Color = LocalGlassPalette.current.muted) {
    Canvas(modifier.semantics { contentDescription = "Buscar" }) {
        val stroke = 1.7.dp.toPx()
        val r = size.minDimension * 0.32f
        val c = Offset(size.width * 0.44f, size.height * 0.44f)
        drawCircle(color, r, c, style = Stroke(stroke))
        drawLine(
            color,
            Offset(c.x + r * 0.75f, c.y + r * 0.75f),
            Offset(size.width * 0.92f, size.height * 0.92f),
            stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun BellIcon(modifier: Modifier = Modifier, color: Color = LocalGlassPalette.current.strong) {
    Canvas(modifier.semantics { contentDescription = "Notificaciones" }) {
        val w = size.width
        val h = size.height
        val stroke = 1.7.dp.toPx()
        val bell =
            Path().apply {
                moveTo(w * 0.20f, h * 0.74f)
                lineTo(w * 0.28f, h * 0.58f)
                lineTo(w * 0.28f, h * 0.40f)
                cubicTo(w * 0.28f, h * 0.08f, w * 0.72f, h * 0.08f, w * 0.72f, h * 0.40f)
                lineTo(w * 0.72f, h * 0.58f)
                lineTo(w * 0.80f, h * 0.74f)
                close()
            }
        drawPath(bell, color, style = Stroke(stroke))
        drawLine(
            color,
            Offset(w * 0.43f, h * 0.88f),
            Offset(w * 0.57f, h * 0.88f),
            stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun ChevronDownIcon(modifier: Modifier = Modifier, color: Color = LocalGlassPalette.current.muted) {
    Canvas(modifier.semantics { contentDescription = "Más opciones" }) {
        drawPath(
            Path().apply {
                moveTo(size.width * 0.24f, size.height * 0.38f)
                lineTo(size.width * 0.50f, size.height * 0.64f)
                lineTo(size.width * 0.76f, size.height * 0.38f)
            },
            color,
            style = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

@Composable
fun ClockIcon(modifier: Modifier = Modifier, color: Color = LocalGlassPalette.current.muted) {
    Canvas(modifier) {
        drawCircle(color, size.minDimension * 0.40f, style = Stroke(1.5.dp.toPx()))
        drawLine(
            color,
            center,
            Offset(center.x, size.height * 0.26f),
            1.5.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color,
            center,
            Offset(size.width * 0.70f, size.height * 0.60f),
            1.5.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun PinIcon(modifier: Modifier = Modifier, color: Color = LocalGlassPalette.current.muted) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.5.dp.toPx()
        val drop =
            Path().apply {
                moveTo(w * 0.50f, h * 0.92f)
                cubicTo(w * 0.18f, h * 0.58f, w * 0.20f, h * 0.10f, w * 0.50f, h * 0.10f)
                cubicTo(w * 0.80f, h * 0.10f, w * 0.82f, h * 0.58f, w * 0.50f, h * 0.92f)
                close()
            }
        drawPath(drop, color, style = Stroke(stroke))
        drawCircle(color, w * 0.11f, Offset(w * 0.50f, h * 0.38f), style = Stroke(stroke))
    }
}

@Composable
fun HelpIcon(modifier: Modifier = Modifier, color: Color = LocalGlassPalette.current.strong) {
    Canvas(modifier.semantics { contentDescription = "Ayuda" }) {
        val stroke = 1.6.dp.toPx()
        drawCircle(color, size.minDimension * 0.40f, style = Stroke(stroke))
        val w = size.width
        val h = size.height
        val hook =
            Path().apply {
                moveTo(w * 0.38f, h * 0.38f)
                cubicTo(w * 0.38f, h * 0.20f, w * 0.66f, h * 0.20f, w * 0.62f, h * 0.44f)
                cubicTo(w * 0.60f, h * 0.56f, w * 0.50f, h * 0.56f, w * 0.50f, h * 0.66f)
            }
        drawPath(hook, color, style = Stroke(stroke, cap = StrokeCap.Round))
        drawCircle(color, stroke * 0.6f, Offset(w * 0.50f, h * 0.78f))
    }
}

@Composable
fun LogoutIcon(modifier: Modifier = Modifier, color: Color = LocalGlassPalette.current.strong) {
    Canvas(modifier.semantics { contentDescription = "Cerrar sesión" }) {
        val w = size.width
        val h = size.height
        val stroke = 1.6.dp.toPx()
        val body =
            Path().apply {
                moveTo(w * 0.56f, h * 0.18f)
                lineTo(w * 0.26f, h * 0.18f)
                lineTo(w * 0.26f, h * 0.82f)
                lineTo(w * 0.56f, h * 0.82f)
            }
        drawPath(body, color, style = Stroke(stroke, cap = StrokeCap.Round))
        drawLine(
            color,
            Offset(w * 0.46f, h * 0.50f),
            Offset(w * 0.80f, h * 0.50f),
            stroke,
            cap = StrokeCap.Round,
        )
        drawPath(
            Path().apply {
                moveTo(w * 0.68f, h * 0.36f)
                lineTo(w * 0.82f, h * 0.50f)
                lineTo(w * 0.68f, h * 0.64f)
            },
            color,
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
    }
}

@Composable
fun BookIcon(modifier: Modifier = Modifier, color: Color = LocalGlassPalette.current.strong) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.6.dp.toPx()
        drawRoundRect(
            color,
            topLeft = Offset(w * 0.20f, h * 0.16f),
            size = androidx.compose.ui.geometry.Size(w * 0.60f, h * 0.68f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.08f),
            style = Stroke(stroke),
        )
        drawLine(
            color,
            Offset(w * 0.34f, h * 0.30f),
            Offset(w * 0.34f, h * 0.70f),
            stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun TrendIcon(modifier: Modifier = Modifier, color: Color = LocalGlassPalette.current.info) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawPath(
            Path().apply {
                moveTo(w * 0.12f, h * 0.70f)
                lineTo(w * 0.40f, h * 0.42f)
                lineTo(w * 0.58f, h * 0.58f)
                lineTo(w * 0.88f, h * 0.24f)
            },
            color,
            style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round),
        )
        drawPath(
            Path().apply {
                moveTo(w * 0.70f, h * 0.24f)
                lineTo(w * 0.88f, h * 0.24f)
                lineTo(w * 0.88f, h * 0.42f)
            },
            color,
            style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

/** Rejilla de cuatro cuadros usada por la sección Herramientas del riel. */
@Composable
fun GridIcon(modifier: Modifier = Modifier, color: Color = LocalGlassPalette.current.strong) {
    Canvas(modifier) {
        val stroke = 1.6.dp.toPx()
        val cell = size.minDimension * 0.30f
        listOf(0.10f to 0.10f, 0.58f to 0.10f, 0.10f to 0.58f, 0.58f to 0.58f).forEach { (x, y) ->
            drawRoundRect(
                color,
                topLeft = Offset(size.width * x, size.height * y),
                size = androidx.compose.ui.geometry.Size(cell, cell),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(cell * 0.18f),
                style = Stroke(stroke),
            )
        }
    }
}

/** Cuadro redondeado para el avatar generado por iniciales. */
@Composable
fun InitialsAvatar(
    initials: String,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    fontSize: TextUnit = 15.sp,
) {
    val palette = LocalGlassPalette.current
    Box(
        modifier.size(size).clip(CircleShape).background(palette.indigo),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials, color = Color.White, fontSize = fontSize, fontWeight = FontWeight.Bold)
    }
}
