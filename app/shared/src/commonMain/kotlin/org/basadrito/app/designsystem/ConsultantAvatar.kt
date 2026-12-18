package org.basadrito.app.designsystem

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun ConsultantAvatar(modifier: Modifier = Modifier) {
    if (!LocalDesktopAvatarVisible.current) return
    val prefer2D = LocalDesktopPreferences.current?.prefer2D?.collectAsState()?.value ?: false
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // A tamaños pequeños (p. ej. la cabecera del chat) el render 3D no se aprecia y
        // mantener Filament + texturas cuesta mucha memoria; se usa la mascota vectorial.
        if (prefer2D || maxWidth < 96.dp || maxHeight < 96.dp) {
            BasadritoMascot(Modifier.fillMaxSize(), mood = MascotMood.Idle)
        } else {
            BasadritoAvatar3D(Modifier.fillMaxSize())
        }
    }
}
