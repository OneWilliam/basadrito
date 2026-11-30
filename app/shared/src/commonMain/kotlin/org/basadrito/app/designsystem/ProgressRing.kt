package org.basadrito.app.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Anillo de progreso con porcentaje al centro; `null` = sin datos. */
@Composable
fun ProgressRing(
    fraction: Double?,
    modifier: Modifier = Modifier,
    caption: String = "completado",
    description: String? = null,
) {
    val palette = LocalGlassPalette.current
    val percent = if (fraction != null) decimalDot(fraction * 100, 2) + "%" else "—"
    Box(
        modifier.semantics {
            if (description != null) contentDescription = description
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 9.dp.toPx()
            val radius = size.minDimension / 2 - stroke / 2
            drawCircle(palette.track.copy(alpha = 0.55f), radius, style = Stroke(stroke))
            if (fraction != null) {
                drawArc(
                    color = palette.accent,
                    startAngle = -90f,
                    sweepAngle = (fraction * 360).toFloat(),
                    useCenter = false,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                percent,
                color = palette.strong,
                fontSize = 15.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(caption, color = palette.faint, fontSize = 8.sp, lineHeight = 10.sp)
        }
    }
}

/** Fila de leyenda: punto de color + etiqueta + valor. */
@Composable
fun LegendItem(color: Color, label: String, value: String) {
    val palette = LocalGlassPalette.current
    Row(Modifier.padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, color = palette.muted, fontSize = 9.5.sp, lineHeight = 12.sp, maxLines = 1)
        Spacer(Modifier.width(4.dp))
        Text(
            value,
            color = palette.strong,
            fontSize = 9.5.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}
