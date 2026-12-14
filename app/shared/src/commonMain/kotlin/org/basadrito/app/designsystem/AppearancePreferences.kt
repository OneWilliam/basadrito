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

enum class TextureStyle(val title: String) {
    WAVE("Onda"),
    HORIZON("Horizonte"),
    HALO("Halo"),
    GRAIN("Grano"),
    HALFTONE("Semitono"),
    ORB("Píxeles"),
    MESH("Malla"),
    DRIFT("Onda en movimiento");

    companion object {
        fun from(key: String?) = entries.firstOrNull { it.name == key } ?: WAVE
    }
}

interface AppearancePreferences {
    val texture: StateFlow<TextureStyle>

    fun setTexture(style: TextureStyle)

    val mode: StateFlow<ThemeMode>
    val backgroundGradient: StateFlow<Boolean>
    val colorPalette: StateFlow<AppColorPalette>
    val savedCustom: AppColorPalette?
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
    private val textureState = MutableStateFlow(TextureStyle.WAVE)
    override val texture = textureState.asStateFlow()

    override fun setTexture(style: TextureStyle) {
        textureState.value = style
    }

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

    override var savedCustom: AppColorPalette? =
        AppColorPalette.fromPreference(null).takeIf { it.custom }
        private set

    override fun setColorPalette(palette: AppColorPalette) {
        if (palette.custom) {
            savedCustom = palette
        }
        this.palette.value = palette
    }

    override fun setSidebarVisible(visible: Boolean) {
        sidebar.value = visible
    }
}
