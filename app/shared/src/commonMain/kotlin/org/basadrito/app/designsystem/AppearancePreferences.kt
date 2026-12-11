package org.basadrito.app.designsystem

import androidx.compose.runtime.compositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) {
    SYSTEM("Usar el sistema"),
    LIGHT("Claro"),
    DARK("Oscuro"),
}

interface AppearancePreferences {
    val mode: StateFlow<ThemeMode>
    val backgroundGradient: StateFlow<Boolean>
    val colorPalette: StateFlow<AppColorPalette>
    val sidebarVisible: StateFlow<Boolean>

    fun setMode(mode: ThemeMode)

    fun setBackgroundGradient(enabled: Boolean)

    fun setColorPalette(palette: AppColorPalette)

    fun setSidebarVisible(visible: Boolean)
}

internal val LocalAppearancePreferences = compositionLocalOf<AppearancePreferences?> { null }

class MemoryAppearancePreferences(
    initial: ThemeMode = ThemeMode.SYSTEM,
    initialBackgroundGradient: Boolean = false,
) : AppearancePreferences {
    private val value = MutableStateFlow(initial)
    private val gradient = MutableStateFlow(initialBackgroundGradient)
    private val palette = MutableStateFlow(AppColorPalette.DEFAULT)
    private val sidebar = MutableStateFlow(true)
    override val mode = value.asStateFlow()
    override val backgroundGradient = gradient.asStateFlow()
    override val colorPalette = palette.asStateFlow()
    override val sidebarVisible = sidebar.asStateFlow()

    override fun setMode(mode: ThemeMode) {
        value.value = mode
    }

    override fun setBackgroundGradient(enabled: Boolean) {
        gradient.value = enabled
    }

    override fun setColorPalette(palette: AppColorPalette) {
        this.palette.value = palette
    }

    override fun setSidebarVisible(visible: Boolean) {
        sidebar.value = visible
    }
}
