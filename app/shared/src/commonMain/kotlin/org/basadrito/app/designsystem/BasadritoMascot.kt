package org.basadrito.app.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.sin
import kotlinx.coroutines.delay

/** Estados de ánimo de la mascota; cada pantalla elige según lo que esté haciendo el consultor. */
enum class MascotMood {
    Idle,
    Thinking,
    Listening,
    Happy,
}

/**
 * Mascota de Basadrito: bolita clara con ojos y birrete rojo, dibujada con primitivas nativas como
 * DarkBrandMark. Los colores son parámetros con el default de marca; las pantallas no fijan hex,
 * pero un tema puede variarlos. La caja de dibujo es 100 × 100 y todo se expresa en esas unidades.
 */
@Composable
fun BasadritoMascot(
    modifier: Modifier = Modifier,
    mood: MascotMood = MascotMood.Idle,
    body: Color = Color(0xFFE6E6EA),
    eye: Color = Color(0xFF141417),
    tassel: Color = Color(0xFFF4F4F6),
    highlight: Color = Color.White,
) {
    // Flotación continua: la amplitud y la velocidad cambian con el estado.
    val floatSpec =
        when (mood) {
            MascotMood.Idle -> 1.6f to 3200
            MascotMood.Thinking -> 1.0f to 4200
            MascotMood.Listening -> 2.2f to 2200
            MascotMood.Happy -> 2.8f to 1500
        }
    val transition = rememberInfiniteTransition(label = "mascota-flotar")
    val wave by
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * kotlin.math.PI).toFloat(),
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = floatSpec.second, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
            label = "mascota-onda",
        )
    // Latido para escuchar y salto para contento; en reposo queda en 1.
    val beat by
        transition.animateFloat(
            initialValue = 1f,
            targetValue =
                if (mood == MascotMood.Listening) 1.025f
                else if (mood == MascotMood.Happy) 1.04f else 1f,
            animationSpec =
                infiniteRepeatable(
                    tween(if (mood == MascotMood.Happy) 700 else 1200),
                    RepeatMode.Reverse,
                ),
            label = "mascota-latido",
        )
    // Parpadeo: ciclo disparado por tiempo, no por estado.
    val blink = remember { Animatable(1f) }
    var blinkTarget by remember { mutableStateOf(1f) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2800L + (0L..2200L).random())
            blinkTarget = 0.08f
            delay(130)
            blinkTarget = 1f
            delay(120)
        }
    }
    LaunchedEffect(blinkTarget) { blink.animateTo(blinkTarget, tween(90)) }

    Canvas(modifier) {
        scale(size.width / 100f, size.height / 100f, pivot = Offset.Zero) {
            translate(0f, sin(wave) * floatSpec.first) {
                scale(beat, pivot = Offset(44f, 60f)) {
                    drawMascotBody(mood, body, eye, tassel, highlight, blink.value, wave)
                }
            }
        }
    }
}

private fun DrawScope.drawMascotBody(
    mood: MascotMood,
    body: Color,
    eye: Color,
    tassel: Color,
    highlight: Color,
    blinkScale: Float,
    wave: Float,
) {
    // Cuerpo: círculo grande descentrado hacia abajo a la izquierda.
    drawCircle(body, 38f, Offset(44f, 60f))

    // Ojos: elipses verticales; en pensamiento suben la mirada y en contento son arcos.
    val gazeUp = if (mood == MascotMood.Thinking) 2.4f else 0f
    val eyeY = 42f - gazeUp
    when (mood) {
        MascotMood.Happy -> {
            val arc = Size(9f, 7f)
            drawArc(
                eye,
                180f,
                180f,
                useCenter = false,
                topLeft = Offset(26f, eyeY),
                size = arc,
                style = androidx.compose.ui.graphics.drawscope.Stroke(2.6f, cap = StrokeCap.Round),
            )
            drawArc(
                eye,
                180f,
                180f,
                useCenter = false,
                topLeft = Offset(43f, eyeY),
                size = arc,
                style = androidx.compose.ui.graphics.drawscope.Stroke(2.6f, cap = StrokeCap.Round),
            )
        }
        else -> {
            val ry = 7.5f * blinkScale
            drawOval(eye, Offset(26.5f, eyeY - ry), Size(7f, ry * 2f))
            drawOval(eye, Offset(43.5f, eyeY - ry), Size(7f, ry * 2f))
        }
    }

    // Birrete: placa romboidal con el degradado angular de la marca, más borla.
    rotate(
        degrees = 42f + (if (mood == MascotMood.Thinking) sin(wave) * 2.5f else 0f),
        pivot = Offset(63f, 22f),
    ) {
        drawRoundRect(
            Brush.sweepGradient(
                0f to Color(0xFF0A0A0B),
                0.47f to Color(0xFFE72932),
                1f to Color(0xFF0A0A0B),
                center = Offset(63f, 22f),
            ),
            topLeft = Offset(63f - 19f, 22f - 19f),
            size = Size(38f, 38f),
            cornerRadius = CornerRadius(7f),
        )
        drawOval(highlight.copy(alpha = 0.85f), Offset(72f, 26f), Size(4.2f, 3.4f))
    }
    // Borla: cuelga desde la esquina derecha de la placa y se mece con la onda.
    val swing = sin(wave * 1.4f) * (if (mood == MascotMood.Happy) 3.2f else 1.2f)
    val top = Offset(80f, 34f)
    val bulb = Offset(82f + swing, 56f)
    androidx.compose.ui.graphics.drawscope.Stroke(2.2f, cap = StrokeCap.Round).let { stroke ->
        drawLine(tassel, top, bulb, 2.2f, cap = StrokeCap.Round)
        drawCircle(tassel, 3.4f, bulb, style = stroke)
    }
}
