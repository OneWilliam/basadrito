package org.basadrito.app.designsystem

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.StateFlow

enum class DesktopIcon(val label: String) {
    AUTO("Según el tema"),
    BLACK("Negro"),
    RED("Rojo");

    fun red(dark: Boolean) = this == RED || (this == AUTO && dark)
}

interface DesktopPreferences {
    val icon: StateFlow<DesktopIcon>

    fun setIcon(icon: DesktopIcon)

    val prefer2D: StateFlow<Boolean>
    val stayInTray: StateFlow<Boolean>

    fun setPrefer2D(enabled: Boolean)

    fun setStayInTray(enabled: Boolean)
}

val LocalDesktopPreferences = staticCompositionLocalOf<DesktopPreferences?> { null }
val LocalDesktopAvatarVisible = staticCompositionLocalOf { true }
