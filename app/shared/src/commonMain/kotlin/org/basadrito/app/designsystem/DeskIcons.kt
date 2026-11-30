package org.basadrito.app.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Iconografía de escritorio dibujada con primitivas nativas, sin assets remotos. Los nombres siguen
 * el vocabulario de los diseños (arrow, sparkles, target…).
 */
enum class DeskIconKind {
    ARROW_LEFT,
    ARROW_RIGHT,
    ARROW_UP_RIGHT,
    CHEVRON_RIGHT,
    PLUS,
    CLOSE,
    SEARCH,
    BELL,
    HOME,
    BOOK,
    GRID,
    CALENDAR,
    SETTINGS,
    HELP,
    LOGOUT,
    CLOCK,
    PIN,
    USER,
    USERS,
    CHAT,
    MAP_PIN,
    CALCULATOR,
    TARGET,
    SPARKLES,
    LOCK,
    CHECK_CIRCLE,
    CHART,
    VIDEO,
    FILE_TEXT,
    LAYERS,
    ALERT,
    TREND,
    SEND,
    SAVE,
    MIC,
    VOICE,
    /** Tipos del aula virtual: archivos por formato y actividades de Moodle. */
    FILE_PDF,
    FILE_SHEET,
    FILE_SLIDES,
    IMAGE,
    LINK,
    ASSIGNMENT,
    QUIZ,
    FORUM,
    FOLDER,
    TAG,
    DOWNLOAD,
}

@Composable
fun DeskIcon(
    kind: DeskIconKind,
    modifier: Modifier = Modifier,
    color: Color = LocalGlassPalette.current.strong,
    description: String? = null,
) {
    Canvas(
        if (description != null) modifier.semantics { contentDescription = description }
        else modifier
    ) {
        drawDeskIcon(kind, color)
    }
}

private fun DrawScope.drawDeskIcon(kind: DeskIconKind, color: Color) {
    val w = size.width
    val h = size.height
    val stroke = 1.6.dp.toPx()
    val round = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun p(vararg points: Pair<Float, Float>) =
        Path().apply {
            points.forEachIndexed { index, (x, y) ->
                if (index == 0) moveTo(w * x, h * y) else lineTo(w * x, h * y)
            }
        }
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float = stroke) =
        drawLine(
            color,
            Offset(w * x1, h * y1),
            Offset(w * x2, h * y2),
            width,
            cap = StrokeCap.Round,
        )

    when (kind) {
        DeskIconKind.ARROW_LEFT -> {
            line(.78f, .5f, .24f, .5f)
            drawPath(p(.42f to .32f, .24f to .5f, .42f to .68f), color, style = round)
        }
        DeskIconKind.ARROW_RIGHT -> {
            line(.22f, .5f, .76f, .5f)
            drawPath(p(.58f to .32f, .76f to .5f, .58f to .68f), color, style = round)
        }
        DeskIconKind.ARROW_UP_RIGHT -> {
            line(.30f, .70f, .70f, .30f)
            drawPath(p(.42f to .30f, .70f to .30f, .70f to .58f), color, style = round)
        }
        DeskIconKind.CHEVRON_RIGHT ->
            drawPath(p(.38f to .24f, .62f to .5f, .38f to .76f), color, style = round)
        DeskIconKind.PLUS -> {
            line(.5f, .22f, .5f, .78f)
            line(.22f, .5f, .78f, .5f)
        }
        DeskIconKind.CLOSE -> {
            line(.26f, .26f, .74f, .74f)
            line(.74f, .26f, .26f, .74f)
        }
        DeskIconKind.SEARCH -> {
            drawCircle(color, w * .26f, Offset(w * .43f, h * .43f), style = Stroke(stroke))
            line(.62f, .62f, .82f, .82f)
        }
        DeskIconKind.BELL -> {
            val bell =
                Path().apply {
                    moveTo(w * .20f, h * .72f)
                    lineTo(w * .28f, h * .56f)
                    lineTo(w * .28f, h * .40f)
                    cubicTo(w * .28f, h * .10f, w * .72f, h * .10f, w * .72f, h * .40f)
                    lineTo(w * .72f, h * .56f)
                    lineTo(w * .80f, h * .72f)
                    close()
                }
            drawPath(bell, color, style = round)
            line(.43f, .86f, .57f, .86f)
        }
        DeskIconKind.HOME -> {
            drawPath(p(.16f to .48f, .50f to .16f, .84f to .48f), color, style = round)
            drawPath(
                p(.26f to .44f, .26f to .84f, .74f to .84f, .74f to .44f),
                color,
                style = round,
            )
        }
        DeskIconKind.BOOK -> {
            drawRoundRect(
                color,
                Offset(w * .22f, h * .14f),
                Size(w * .56f, h * .72f),
                CornerRadius(w * .08f),
                style = Stroke(stroke),
            )
            line(.38f, .30f, .38f, .70f)
        }
        DeskIconKind.GRID -> {
            val cell = w * .28f
            listOf(.12f to .12f, .60f to .12f, .12f to .60f, .60f to .60f).forEach { (x, y) ->
                drawRoundRect(
                    color,
                    Offset(w * x, h * y),
                    Size(cell, cell),
                    CornerRadius(cell * .22f),
                    style = Stroke(stroke),
                )
            }
        }
        DeskIconKind.CALENDAR -> {
            drawRoundRect(
                color,
                Offset(w * .16f, h * .22f),
                Size(w * .68f, h * .62f),
                CornerRadius(w * .10f),
                style = Stroke(stroke),
            )
            line(.16f, .40f, .84f, .40f)
            line(.34f, .12f, .34f, .28f)
            line(.66f, .12f, .66f, .28f)
        }
        DeskIconKind.SETTINGS -> {
            drawCircle(color, w * .16f, center, style = Stroke(stroke))
            repeat(6) { index ->
                val angle = kotlin.math.PI / 3 * index
                val cx = center.x + kotlin.math.cos(angle).toFloat() * w * .32f
                val cy = center.y + kotlin.math.sin(angle).toFloat() * h * .32f
                drawCircle(color, w * .055f, Offset(cx, cy))
            }
        }
        DeskIconKind.HELP -> {
            drawCircle(color, w * .38f, style = Stroke(stroke))
            val hook =
                Path().apply {
                    moveTo(w * .38f, h * .38f)
                    cubicTo(w * .38f, h * .18f, w * .66f, h * .20f, w * .60f, h * .44f)
                    cubicTo(w * .58f, h * .56f, w * .50f, h * .55f, w * .50f, h * .66f)
                }
            drawPath(hook, color, style = round)
            drawCircle(color, stroke * .65f, Offset(w * .50f, h * .79f))
        }
        DeskIconKind.LOGOUT -> {
            drawPath(
                p(.54f to .18f, .24f to .18f, .24f to .82f, .54f to .82f),
                color,
                style = round,
            )
            line(.44f, .5f, .80f, .5f)
            drawPath(p(.66f to .36f, .80f to .50f, .66f to .64f), color, style = round)
        }
        DeskIconKind.CLOCK -> {
            drawCircle(color, w * .36f, style = Stroke(stroke))
            line(.5f, .5f, .5f, .28f)
            line(.5f, .5f, .68f, .58f)
        }
        DeskIconKind.PIN -> {
            val drop =
                Path().apply {
                    moveTo(w * .5f, h * .92f)
                    cubicTo(w * .18f, h * .58f, w * .20f, h * .10f, w * .5f, h * .10f)
                    cubicTo(w * .80f, h * .10f, w * .82f, h * .58f, w * .5f, h * .92f)
                    close()
                }
            drawPath(drop, color, style = round)
            drawCircle(color, w * .10f, Offset(w * .5f, h * .38f), style = Stroke(stroke))
        }
        DeskIconKind.USER -> {
            drawCircle(color, w * .16f, Offset(w * .5f, h * .34f), style = Stroke(stroke))
            drawPath(
                p(.20f to .84f, .24f to .62f, .76f to .62f, .80f to .84f),
                color,
                style = round,
            )
        }
        DeskIconKind.USERS -> {
            drawCircle(color, w * .13f, Offset(w * .36f, h * .34f), style = Stroke(stroke))
            drawPath(
                p(.12f to .80f, .16f to .60f, .56f to .60f, .60f to .80f),
                color,
                style = round,
            )
            drawCircle(color, w * .11f, Offset(w * .70f, h * .38f), style = Stroke(stroke))
        }
        DeskIconKind.CHAT -> {
            drawRoundRect(
                color,
                Offset(w * .14f, h * .18f),
                Size(w * .72f, h * .56f),
                CornerRadius(w * .14f),
                style = Stroke(stroke),
            )
            drawPath(
                p(.32f to .74f, .32f to .90f, .50f to .74f),
                color,
                style = Stroke(stroke, join = StrokeJoin.Round),
            )
        }
        DeskIconKind.MAP_PIN -> {
            drawRoundRect(
                color,
                Offset(w * .14f, h * .16f),
                Size(w * .72f, h * .68f),
                CornerRadius(w * .12f),
                style = Stroke(stroke),
            )
            drawCircle(color, w * .12f, Offset(w * .5f, h * .44f), style = Stroke(stroke))
            line(.5f, .56f, .5f, .72f)
        }
        DeskIconKind.CALCULATOR -> {
            drawRoundRect(
                color,
                Offset(w * .22f, h * .12f),
                Size(w * .56f, h * .76f),
                CornerRadius(w * .08f),
                style = Stroke(stroke),
            )
            line(.34f, .30f, .66f, .30f)
            listOf(
                    .34f to .48f,
                    .52f to .48f,
                    .70f to .48f,
                    .34f to .66f,
                    .52f to .66f,
                    .70f to .66f,
                )
                .forEach { (x, y) ->
                    drawCircle(color, w * .035f, Offset(w * x, h * y))
                }
        }
        DeskIconKind.TARGET -> {
            drawCircle(color, w * .36f, style = Stroke(stroke))
            drawCircle(color, w * .20f, style = Stroke(stroke))
            drawCircle(color, w * .05f, center)
        }
        DeskIconKind.SPARKLES -> {
            drawPath(
                p(
                    .46f to .16f,
                    .54f to .42f,
                    .80f to .50f,
                    .54f to .58f,
                    .46f to .84f,
                    .38f to .58f,
                    .12f to .50f,
                    .38f to .42f,
                ),
                color,
                style = Stroke(stroke, join = StrokeJoin.Round),
            )
            drawCircle(color, w * .04f, Offset(w * .78f, h * .22f))
        }
        DeskIconKind.LOCK -> {
            drawRoundRect(
                color,
                Offset(w * .24f, h * .44f),
                Size(w * .52f, h * .42f),
                CornerRadius(w * .08f),
                style = Stroke(stroke),
            )
            drawPath(
                p(.34f to .44f, .34f to .32f, .66f to .32f, .66f to .44f),
                color,
                style = round,
            )
        }
        DeskIconKind.CHECK_CIRCLE -> {
            drawCircle(color, w * .38f, style = Stroke(stroke))
            drawPath(p(.32f to .5f, .46f to .64f, .70f to .36f), color, style = round)
        }
        DeskIconKind.CHART -> {
            line(.16f, .84f, .84f, .84f)
            line(.30f, .76f, .30f, .48f, stroke * 1.6f)
            line(.50f, .76f, .50f, .28f, stroke * 1.6f)
            line(.70f, .76f, .70f, .58f, stroke * 1.6f)
        }
        DeskIconKind.VIDEO -> {
            drawRoundRect(
                color,
                Offset(w * .12f, h * .28f),
                Size(w * .52f, h * .44f),
                CornerRadius(w * .08f),
                style = Stroke(stroke),
            )
            drawPath(
                p(.66f to .44f, .88f to .30f, .88f to .70f, .66f to .56f),
                color,
                style = round,
            )
        }
        DeskIconKind.FILE_TEXT -> {
            drawPath(
                p(
                    .28f to .12f,
                    .60f to .12f,
                    .76f to .30f,
                    .76f to .88f,
                    .28f to .88f,
                    .28f to .12f,
                ),
                color,
                style = round,
            )
            line(.40f, .46f, .64f, .46f)
            line(.40f, .60f, .64f, .60f)
            line(.40f, .74f, .56f, .74f)
        }
        DeskIconKind.LAYERS -> {
            drawPath(
                p(.50f to .14f, .82f to .32f, .50f to .50f, .18f to .32f),
                color,
                style = Stroke(stroke, join = StrokeJoin.Round),
            )
            drawPath(p(.18f to .48f, .50f to .66f, .82f to .48f), color, style = round)
            drawPath(p(.18f to .64f, .50f to .82f, .82f to .64f), color, style = round)
        }
        DeskIconKind.ALERT -> {
            drawPath(p(.50f to .14f, .88f to .82f, .12f to .82f), color, style = round)
            line(.50f, .38f, .50f, .60f)
            drawCircle(color, stroke * .62f, Offset(w * .5f, h * .71f))
        }
        DeskIconKind.TREND -> {
            drawPath(
                p(.12f to .70f, .40f to .42f, .58f to .58f, .88f to .24f),
                color,
                style = Stroke(stroke * 1.1f, cap = StrokeCap.Round),
            )
            drawPath(
                p(.70f to .24f, .88f to .24f, .88f to .42f),
                color,
                style = Stroke(stroke * 1.1f, cap = StrokeCap.Round),
            )
        }
        DeskIconKind.SEND -> {
            drawPath(
                p(.14f to .50f, .86f to .16f, .60f to .86f, .48f to .56f),
                color,
                style = Stroke(stroke, join = StrokeJoin.Round),
            )
        }
        DeskIconKind.SAVE -> {
            drawRoundRect(
                color,
                Offset(w * .18f, h * .18f),
                Size(w * .64f, h * .64f),
                CornerRadius(w * .08f),
                style = Stroke(stroke),
            )
            drawRoundRect(
                color,
                Offset(w * .34f, h * .18f),
                Size(w * .32f, h * .24f),
                CornerRadius(w * .04f),
                style = Stroke(stroke),
            )
            drawRoundRect(
                color,
                Offset(w * .32f, h * .54f),
                Size(w * .36f, h * .28f),
                CornerRadius(w * .04f),
                style = Stroke(stroke),
            )
        }
        DeskIconKind.MIC -> {
            drawRoundRect(
                color,
                Offset(w * .38f, h * .14f),
                Size(w * .24f, h * .40f),
                CornerRadius(w * .12f),
                style = Stroke(stroke),
            )
            drawPath(
                p(.26f to .44f, .26f to .70f, .74f to .70f, .74f to .44f),
                color,
                style = Stroke(stroke, join = StrokeJoin.Round),
            )
            line(.5f, .72f, .5f, .84f)
        }
        DeskIconKind.VOICE -> {
            drawPath(
                Path().apply {
                    moveTo(w * .16f, h * .40f)
                    lineTo(w * .32f, h * .40f)
                    lineTo(w * .48f, h * .22f)
                    lineTo(w * .48f, h * .78f)
                    lineTo(w * .32f, h * .60f)
                    lineTo(w * .16f, h * .60f)
                    close()
                },
                color,
            )
            drawArc(
                color,
                -46f,
                92f,
                useCenter = false,
                topLeft = Offset(w * .42f, h * .28f),
                size = Size(w * .26f, h * .44f),
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color,
                -46f,
                92f,
                useCenter = false,
                topLeft = Offset(w * .58f, h * .18f),
                size = Size(w * .30f, h * .64f),
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        DeskIconKind.FILE_PDF -> {
            drawPath(
                p(
                    .28f to .12f,
                    .60f to .12f,
                    .76f to .30f,
                    .76f to .88f,
                    .28f to .88f,
                    .28f to .12f,
                ),
                color,
                style = round,
            )
            line(.40f, .44f, .64f, .44f)
            drawRoundRect(
                color,
                Offset(w * .38f, h * .56f),
                Size(w * .24f, h * .18f),
                CornerRadius(w * .05f),
                style = Stroke(stroke),
            )
        }
        DeskIconKind.FILE_SHEET -> {
            drawPath(
                p(
                    .28f to .12f,
                    .60f to .12f,
                    .76f to .30f,
                    .76f to .88f,
                    .28f to .88f,
                    .28f to .12f,
                ),
                color,
                style = round,
            )
            line(.38f, .46f, .66f, .46f)
            line(.38f, .62f, .66f, .62f)
            line(.38f, .76f, .66f, .76f)
            line(.52f, .46f, .52f, .76f)
        }
        DeskIconKind.FILE_SLIDES -> {
            drawRoundRect(
                color,
                Offset(w * .14f, h * .18f),
                Size(w * .72f, h * .50f),
                CornerRadius(w * .08f),
                style = Stroke(stroke),
            )
            line(.30f, .36f, .62f, .36f)
            line(.30f, .48f, .52f, .48f)
            line(.50f, .68f, .50f, .82f)
            line(.34f, .84f, .66f, .84f)
        }
        DeskIconKind.IMAGE -> {
            drawRoundRect(
                color,
                Offset(w * .12f, h * .20f),
                Size(w * .76f, h * .60f),
                CornerRadius(w * .10f),
                style = Stroke(stroke),
            )
            drawCircle(color, w * .055f, Offset(w * .34f, h * .38f))
            drawPath(
                p(.18f to .72f, .40f to .50f, .56f to .64f, .68f to .52f, .84f to .70f),
                color,
                style = round,
            )
        }
        DeskIconKind.LINK -> {
            drawRoundRect(
                color,
                Offset(w * .08f, h * .38f),
                Size(w * .42f, h * .24f),
                CornerRadius(h * .12f),
                style = Stroke(stroke),
            )
            drawRoundRect(
                color,
                Offset(w * .50f, h * .38f),
                Size(w * .42f, h * .24f),
                CornerRadius(h * .12f),
                style = Stroke(stroke),
            )
            line(.40f, .50f, .60f, .50f)
        }
        DeskIconKind.ASSIGNMENT -> {
            drawRoundRect(
                color,
                Offset(w * .24f, h * .20f),
                Size(w * .52f, h * .66f),
                CornerRadius(w * .09f),
                style = Stroke(stroke),
            )
            drawRoundRect(
                color,
                Offset(w * .38f, h * .12f),
                Size(w * .24f, h * .14f),
                CornerRadius(w * .04f),
                style = Stroke(stroke),
            )
            drawPath(p(.38f to .54f, .46f to .62f, .62f to .44f), color, style = round)
        }
        DeskIconKind.QUIZ -> {
            listOf(.28f to true, .50f to false, .72f to false).forEach { (y, chosen) ->
                drawCircle(color, w * .075f, Offset(w * .28f, h * y), style = Stroke(stroke))
                if (chosen) drawCircle(color, w * .032f, Offset(w * .28f, h * y))
                line(.46f, y, .84f, y)
            }
        }
        DeskIconKind.FORUM -> {
            drawRoundRect(
                color,
                Offset(w * .12f, h * .18f),
                Size(w * .76f, h * .54f),
                CornerRadius(w * .14f),
                style = Stroke(stroke),
            )
            drawPath(
                p(.30f to .72f, .30f to .88f, .48f to .72f),
                color,
                style = Stroke(stroke, join = StrokeJoin.Round),
            )
            line(.30f, .34f, .70f, .34f)
            line(.30f, .48f, .56f, .48f)
        }
        DeskIconKind.FOLDER -> {
            drawRoundRect(
                color,
                Offset(w * .12f, h * .30f),
                Size(w * .76f, h * .50f),
                CornerRadius(w * .08f),
                style = Stroke(stroke),
            )
            drawPath(
                p(.14f to .30f, .40f to .30f, .46f to .18f, .70f to .18f),
                color,
                style = round,
            )
        }
        DeskIconKind.TAG -> {
            drawPath(
                p(
                    .16f to .22f,
                    .60f to .22f,
                    .86f to .50f,
                    .60f to .78f,
                    .16f to .78f,
                    .16f to .22f,
                ),
                color,
                style = round,
            )
            drawCircle(color, w * .045f, Offset(w * .34f, h * .50f))
        }
        DeskIconKind.DOWNLOAD -> {
            line(.50f, .16f, .50f, .60f)
            drawPath(p(.34f to .46f, .50f to .62f, .66f to .46f), color, style = round)
            drawPath(
                p(.20f to .62f, .20f to .84f, .80f to .84f, .80f to .62f),
                color,
                style = Stroke(stroke, join = StrokeJoin.Round),
            )
        }
    }
}
