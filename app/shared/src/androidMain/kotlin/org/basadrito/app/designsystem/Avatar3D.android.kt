package org.basadrito.app.designsystem

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.romainguy.kotlin.math.Float3
import io.github.sceneview.compose.EnvironmentSource
import io.github.sceneview.compose.Lighting
import io.github.sceneview.compose.ModelSource
import io.github.sceneview.compose.SceneViewer
import io.github.sceneview.compose.rememberCameraState

/**
 * Avatar 3D con cámara isométrica 3/4 (azimut -30°, elevación 18°), luz de estudio por defecto y
 * una flotación suave. El GLB ya trae los materiales PBR por nodo.
 */
@Composable
actual fun BasadritoAvatar3D(modifier: Modifier) {
    val float = rememberInfiniteTransition(label = "avatar-float")
    val bob by
        float.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(2400, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "avatar-bob",
        )
    val camera =
        rememberCameraState(
            target = Float3(0f, -0.05f, 0f),
            distance = 3.5f,
            azimuth = -30f,
            elevation = 18f,
        )
    var loadFailed by remember { mutableStateOf(false) }
    Box(modifier, contentAlignment = Alignment.Center) {
        SceneViewer(
            model = ModelSource.Asset("basadrito_avatar.glb"),
            modifier = Modifier.fillMaxSize().offset(y = (bob * 6f).dp),
            camera = camera,
            lighting =
                Lighting(
                    direction = Float3(0.4f, -0.8f, 0.5f),
                    intensity = 6_000f,
                    ambientIntensity = 0.5f,
                    castShadows = true,
                ),
            // HDRI de estudio azul, equivalente al «blue photo studio» que usa la
            // escena original en Spline. Con showSkybox = false ilumina y da reflejos
            // (sin IBL los materiales metálicos, casi negros, se ven planos) pero no
            // pinta fondo, así que el avatar queda sobre el tema de la app.
            environment = EnvironmentSource.Hdr("basadrito_studio.hdr", showSkybox = false),
            onError = { error ->
                println("BasadritoAvatar3D: no se pudo cargar basadrito_avatar.glb -> $error")
                loadFailed = true
            },
        )
        if (loadFailed) {
            BasadritoMascot(Modifier.fillMaxSize(), mood = MascotMood.Idle)
        }
    }
}
