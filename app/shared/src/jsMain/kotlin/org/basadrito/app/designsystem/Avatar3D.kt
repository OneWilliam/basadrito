package org.basadrito.app.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/** Sin render 3D en esta plataforma: se mantiene la mascota 2D del sistema de diseño. */
@Composable
actual fun BasadritoAvatar3D(modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        BasadritoMascot(Modifier.fillMaxSize(), mood = MascotMood.Idle)
    }
}
