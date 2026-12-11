package org.basadrito.app.designsystem

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.StateFlow

interface DesktopPreferences {
    val prefer2D: StateFlow<Boolean>
    val stayInTray: StateFlow<Boolean>

    fun setPrefer2D(enabled: Boolean)
    fun setStayInTray(enabled: Boolean)
}

val LocalDesktopPreferences = staticCompositionLocalOf<DesktopPreferences?> { null }
val LocalDesktopAvatarVisible = staticCompositionLocalOf { true }
