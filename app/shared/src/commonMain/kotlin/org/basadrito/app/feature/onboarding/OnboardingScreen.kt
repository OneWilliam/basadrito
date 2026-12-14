package org.basadrito.app.feature.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import basadrito.app.shared.generated.resources.*
import org.basadrito.app.designsystem.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

private data class TourPage(
    val title: String,
    val description: String,
    val compact: DrawableResource,
    val wide: DrawableResource,
)

private val tourPages =
    listOf(
        TourPage(
            "Tu vida universitaria en Basadrito",
            "Consulta Moodle e Intranet UNJBG desde un solo lugar.",
            Res.drawable.basadrito_red,
            Res.drawable.basadrito_red,
        ),
        TourPage(
            "Todo el curso a mano",
            "Entra al aula, abre los materiales de cada unidad y revisa tus notas y asistencia desde la misma pantalla.",
            Res.drawable.tour_course_mobile,
            Res.drawable.tour_course_desktop,
        ),
        TourPage(
            "De la consigna a la entrega",
            "Lee el enunciado y descarga los adjuntos. Revisa tu borrador antes de confirmar el envío.",
            Res.drawable.tour_task_mobile,
            Res.drawable.tour_task_desktop,
        ),
        TourPage(
            "Hazlo tuyo",
            "Elige el tema y los colores en Ajustes. También puedes volver a ver este recorrido cuando quieras.",
            Res.drawable.tour_settings_mobile,
            Res.drawable.tour_settings_desktop,
        ),
    )

@Composable
fun OnboardingScreen(
    step: Int,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onClose: (() -> Unit)? = null,
) {
    val dark = LocalDarkAppearance.current
    val ink = LocalGlassPalette.current.strong
    val veil = if (dark) Color.Black else Color.White
    val active = step.coerceIn(tourPages.indices)
    val accent =
        LocalAppColorPalette.current.let {
            if (!dark) it.light
            else if (it == AppColorPalette.DEFAULT) Color(0xFFFFA59B) else it.dark
        }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 760.dp
        val artGap = if (maxWidth >= 1080.dp) 56.dp else 36.dp
        val horizontal = if (wide) 40.dp else 20.dp
        Dither(Modifier.matchParentSize(), hero = true)
        Spacer(
            Modifier.matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to veil.copy(alpha = .12f),
                        .50f to Color.Transparent,
                        .78f to veil.copy(alpha = if (wide) .24f else .54f),
                        1f to veil.copy(alpha = .65f),
                    )
                )
        )
        Column(
            Modifier.align(Alignment.Center)
                .safeDrawingPadding()
                .widthIn(max = 1320.dp)
                .fillMaxSize()
                .padding(horizontal = horizontal, vertical = 12.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painterResource(if (dark) Res.drawable.basadrito_red else Res.drawable.logo),
                    null,
                    Modifier.size(32.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "Basadrito",
                    fontSize = 18.sp,
                    color = ink,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                if (onClose != null) TextButton(onClose) { Text("Cerrar", color = ink) }
            }
            AnimatedContent(
                active,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    (fadeIn(tween(260)) + slideInVertically(tween(300)) { it / 18 }) togetherWith
                        fadeOut(tween(120))
                },
            ) { index ->
                val page = tourPages[index]
                key(index) {
                    if (wide) {
                        Row(
                            Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(artGap),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                Modifier.weight(.84f)
                                    .verticalScroll(rememberScrollState())
                                    .padding(vertical = 16.dp)
                            ) {
                                TourCopy(page, index, true, accent)
                            }
                            Box(
                                Modifier.weight(1.16f).fillMaxHeight(.87f),
                                contentAlignment = Alignment.Center,
                            ) {
                                TourArt(page.wide, index, true)
                            }
                        }
                    } else {
                        BoxWithConstraints(Modifier.fillMaxSize()) {
                            val h = maxHeight
                            Column(
                                Modifier.fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .heightIn(min = h),
                                verticalArrangement =
                                    Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    Modifier.fillMaxWidth()
                                        .height((h * .56f).coerceIn(160.dp, 440.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    TourArt(page.compact, index, false)
                                }
                                TourCopy(page, index, false, accent)
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (active > 0)
                    TextButton(
                        onBack,
                        colors =
                            ButtonDefaults.textButtonColors(
                                containerColor = veil.copy(alpha = .46f)
                            ),
                    ) {
                        Text("Atrás", color = ink)
                    }
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier.semantics { contentDescription = "Paso " + (active + 1) + " de 4" },
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    repeat(tourPages.size) { i ->
                        val width by animateDpAsState(if (i == active) 20.dp else 6.dp)
                        Spacer(
                            Modifier.size(width, 6.dp)
                                .background(
                                    if (i == active) accent else ink.copy(alpha = .42f),
                                    RoundedCornerShape(6.dp),
                                )
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onNext,
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = ink,
                            contentColor = veil,
                        ),
                ) {
                    Text(
                        when (active) {
                            0 -> "Comenzar"
                            3 -> if (onClose != null) "Terminar" else "Continuar"
                            else -> "Siguiente"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun TourCopy(page: TourPage, index: Int, wide: Boolean, accent: Color) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            listOf("UNJBG", "AULA VIRTUAL", "TAREAS", "PERSONALIZACIÓN")[index],
            color = accent,
            fontSize = 12.sp,
            letterSpacing = 1.5.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            page.title,
            color = LocalGlassPalette.current.strong,
            fontSize = if (wide) 38.sp else 27.sp,
            lineHeight = if (wide) 44.sp else 32.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            page.description,
            color = LocalGlassPalette.current.strong.copy(alpha = .88f),
            fontSize = if (wide) 18.sp else 15.sp,
            lineHeight = if (wide) 26.sp else 21.sp,
        )
    }
}

@Composable
private fun TourArt(asset: DrawableResource, index: Int, wide: Boolean) {
    if (index == 0) {
        Image(
            painterResource(if (LocalDarkAppearance.current) asset else Res.drawable.logo),
            null,
            Modifier.fillMaxSize(if (wide) .68f else .72f),
            contentScale = ContentScale.Fit,
        )
    } else {
        val shape = RoundedCornerShape(18.dp)
        Image(
            painterResource(asset),
            null,
            Modifier.clip(shape)
                .background(if (wide) DarkGlass.base else LightGlass.base)
                .border(1.dp, Color.White.copy(alpha = .22f), shape)
                .padding(if (wide) 20.dp else 10.dp)
                .aspectRatio(if (wide) 1024f / 800 else 360f / 800)
                .clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Fit,
        )
    }
}
