package org.basadrito.app.designsystem

import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.*
import kotlin.math.*

private val bayer = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
private val reds =
    listOf(
            0xFF0A070A,
            0xFF1F080F,
            0xFF3D0916,
            0xFF650D1F,
            0xFF9B1129,
            0xFFCF1D36,
            0xFFF6444A,
            0xFFFF7D6F,
            0xFFFFBEA7,
        )
        .map { Color(it) }

@Composable
fun Dither(
    modifier: Modifier,
    hero: Boolean = false,
    strength: Float = .28f,
    cover: Color? = null,
) {
    val style =
        LocalAppearancePreferences.current?.texture?.collectAsState()?.value ?: TextureStyle.WAVE
    val drift =
        if (style == TextureStyle.DRIFT && LocalDesktopAvatarVisible.current)
            rememberInfiniteTransition()
                .animateFloat(
                    -1f,
                    1f,
                    infiniteRepeatable(
                        tween(12000, easing = FastOutSlowInEasing),
                        RepeatMode.Reverse,
                    ),
                )
        else null
    val scheme = LocalAppColorPalette.current
    val dark = LocalDarkAppearance.current
    val base = if (hero && dark) Color(0xFF0A070A) else LocalGlassPalette.current.base
    val bands =
        remember(scheme, dark, base, strength, hero, cover) {
            if (cover != null) {
                val shadow = lerp(cover, Color.Black, .76f)
                return@remember List(9) { level -> lerp(shadow, cover, level / 8f) }
            }
            val accent = if (dark) scheme.dark else scheme.light
            reds.mapIndexed { i, red ->
                val tone =
                    when {
                        !dark -> lerp(base, accent, i / 8f)
                        scheme == AppColorPalette.DEFAULT -> red
                        i <= 6 -> lerp(base, accent, i / 6f)
                        else -> lerp(accent, Color.White, (i - 6) * .22f)
                    }
                when {
                    hero -> tone
                    !dark -> lerp(base, tone, (strength * 1.85f).coerceAtMost(.6f))
                    else -> lerp(base, tone, strength * i / 8f)
                }
            }
        }
    val texture =
        if (drift == null) modifier
        else
            modifier.clipToBounds().graphicsLayer {
                scaleX = 1.14f
                scaleY = 1.08f
                translationX = size.width * .065f * drift.value
                translationY = size.height * .035f * drift.value
            }
    Spacer(
        texture.drawWithCache {
            val w = (size.width / (2.dp.toPx())).roundToInt().coerceIn(1, 360)
            val h = (size.height / (2.dp.toPx())).roundToInt().coerceIn(1, 320)
            if (style == TextureStyle.MESH) {
                val glow =
                    Brush.radialGradient(
                        listOf(bands[7], bands[4], bands[0]),
                        Offset(size.width * .93f, size.height * .78f),
                        max(size.width, size.height) * .85f,
                    )
                val veil =
                    Brush.radialGradient(
                        listOf(bands[6], bands[3].copy(alpha = .55f), Color.Transparent),
                        Offset(size.width * .10f, size.height * .98f),
                        max(size.width, size.height) * .64f,
                    )
                return@drawWithCache onDrawBehind {
                    drawRect(glow)
                    drawRect(veil)
                }
            }
            if (style == TextureStyle.HALFTONE) {
                val pitch = max(6.dp.toPx(), size.width / 140f)
                val dots = Path()
                for (x in 0..(size.width / pitch).toInt()) {
                    val center =
                        size.height *
                            (.72f + .14f * sin(x * pitch * 5f / size.width.coerceAtLeast(1f)))
                    for (y in 0..(size.height / pitch).toInt()) {
                        val distance = (y * pitch - center) / size.height.coerceAtLeast(1f)
                        val radius = pitch * .56f * exp(-distance * distance * 17f)
                        if (radius > .4f)
                            dots.addOval(
                                androidx.compose.ui.geometry.Rect(
                                    Offset(x * pitch, y * pitch),
                                    radius,
                                )
                            )
                    }
                }
                val ink = Brush.horizontalGradient(listOf(bands[5], bands[8], bands[6]))
                return@drawWithCache onDrawBehind {
                    drawRect(bands.first())
                    drawPath(dots, ink)
                }
            }
            val bitmap = ribbon(w, h, bands, hero || cover != null, style)
            onDrawBehind {
                drawImage(
                    bitmap,
                    srcSize = IntSize(w, h),
                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                    filterQuality = FilterQuality.None,
                )
            }
        }
    )
}

private fun ribbon(
    w: Int,
    h: Int,
    colors: List<Color>,
    ordered: Boolean,
    style: TextureStyle,
): ImageBitmap {
    val image = ImageBitmap(w, h)
    val grid = ByteArray(w * h)
    for (x in 0 until w) {
        val u = x.toDouble() / max(1, w - 1)
        val wave = .79 + .18 * sin(u * 5.3 + .35) + .058 * sin(u * 13 + 1.8)
        val halo = .61 + .22 * sin(u * 4.9 + 1.23 - .23 * sin(.8))
        val width = .073 + .027 * cos(u * 5.4 + .5)
        val spill = .58 + .62 * (2 * u - 1).pow(2)
        val beam = .20 * exp(-(u - .76).pow(2) * 63)
        for (y in 0 until h) {
            val v = y.toDouble() / max(1, h - 1)
            val tone =
                8 *
                    when (style) {
                        TextureStyle.ORB -> {
                            val r = hypot((u - .69) * w, (v - .74) * h) / max(1, min(w, h))
                            1.28 * exp(-r * r * 18) + .24 * exp(-r * r * 3)
                        }
                        TextureStyle.GRAIN -> {
                            val grain = ((x * 73856093) xor (y * 19349663)) * 83492791
                            val fade = .5 + .5 * cos(5 * (v - .81 + .16 * u))
                            fade * (.68 + .18 * grain / Int.MAX_VALUE)
                        }
                        TextureStyle.HORIZON -> {
                            val edge = .83 - .48 * (u - .52).pow(2)
                            .82 / (1 + exp(-(v - edge) * 16)) +
                                .18 * exp(-((v - edge) / .055).pow(2))
                        }
                        TextureStyle.HALO -> {
                            val radius = sqrt((u - .77).pow(2) + ((v - .68) * .78).pow(2))
                            .75 * exp(-((radius - .31) / .10).pow(2)) +
                                .16 * exp(-(radius / .55).pow(2))
                        }
                        else ->
                            (.88 * exp(-((v - wave) / width).pow(2)) +
                                .27 * exp(-((v - halo) / .16).pow(2))) * spill +
                                beam * exp(-((v - .21) / .47).pow(2))
                    }
            // En áreas de lectura el grano intercalado evita el patrón de rejilla repetitivo.
            val threshold =
                if (ordered || style == TextureStyle.ORB) (bayer[(y % 4) * 4 + x % 4] + .5) / 16
                else (52.9829189 * ((x * .06711056 + y * .00583715) % 1.0)) % 1.0
            grid[y * w + x] = (tone + 1 - threshold).toInt().coerceIn(0, 8).toByte()
        }
    }
    CanvasDrawScope().draw(
        Density(1f),
        LayoutDirection.Ltr,
        Canvas(image),
        Size(w.toFloat(), h.toFloat()),
    ) {
        drawRect(colors.first())
        for (y in 0 until h) {
            var x = 0
            while (x < w) {
                val start = x
                val band = grid[y * w + x++]
                while (x < w && grid[y * w + x] == band) x++
                if (band.toInt() != 0)
                    drawRect(
                        colors[band.toInt()],
                        Offset(start.toFloat(), y.toFloat()),
                        Size((x - start).toFloat(), 1f),
                    )
            }
        }
    }
    return image
}
