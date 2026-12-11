package org.basadrito.app.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier

@Composable
internal fun ConsultantAvatar(modifier: Modifier = Modifier) {
    if (!LocalDesktopAvatarVisible.current) return
    val prefer2D = LocalDesktopPreferences.current?.prefer2D?.collectAsState()?.value ?: false
    if (prefer2D) {
        BasadritoMascot(modifier, mood = MascotMood.Idle)
    } else {
        BasadritoAvatar3D(modifier)
    }
}
