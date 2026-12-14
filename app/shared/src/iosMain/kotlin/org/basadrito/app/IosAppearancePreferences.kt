package org.basadrito.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.basadrito.app.designsystem.*
import platform.Foundation.NSUserDefaults

internal class IosAppearancePreferences : AppearancePreferences {
    private val preferences = NSUserDefaults.standardUserDefaults
    private val value =
        MutableStateFlow(
            ThemeMode.entries.firstOrNull {
                it.name == preferences.stringForKey("appearance.theme")
            } ?: ThemeMode.SYSTEM
        )
    private val gradient =
        MutableStateFlow(
            preferences.objectForKey("appearance.backgroundGradient") == null ||
                preferences.boolForKey("appearance.backgroundGradient")
        )
    private val palette =
        MutableStateFlow(
            AppColorPalette.fromPreference(preferences.stringForKey("appearance.palette"))
        )
    private val sidebar =
        MutableStateFlow(
            preferences.objectForKey("appearance.sidebarVisible") == null ||
                preferences.boolForKey("appearance.sidebarVisible")
        )
    private val textureState =
        MutableStateFlow(TextureStyle.from(preferences.stringForKey("appearance.texture")))
    override val texture = textureState.asStateFlow()

    override fun setTexture(style: TextureStyle) {
        preferences.setObject(style.name, "appearance.texture")
        textureState.value = style
    }

    override val mode = value.asStateFlow()
    override val backgroundGradient = gradient.asStateFlow()
    override val colorPalette = palette.asStateFlow()
    override val sidebarVisible = sidebar.asStateFlow()

    override fun setMode(mode: ThemeMode) {
        preferences.setObject(mode.name, "appearance.theme")
        value.value = mode
    }

    override fun setBackgroundGradient(enabled: Boolean) {
        preferences.setBool(enabled, "appearance.backgroundGradient")
        gradient.value = enabled
    }

    override var savedCustom: AppColorPalette? =
        AppColorPalette.fromPreference(preferences.stringForKey("appearance.customPalette"))
            .takeIf { it.custom }
        private set

    override fun setColorPalette(palette: AppColorPalette) {
        if (palette.custom) {
            savedCustom = palette
            preferences.setObject(palette.name, "appearance.customPalette")
        }
        preferences.setObject(palette.name, "appearance.palette")
        this.palette.value = palette
    }

    override fun setSidebarVisible(visible: Boolean) {
        preferences.setBool(visible, "appearance.sidebarVisible")
        sidebar.value = visible
    }
}
