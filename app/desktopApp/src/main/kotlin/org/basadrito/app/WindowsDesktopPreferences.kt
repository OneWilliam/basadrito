package org.basadrito.app

import java.util.prefs.Preferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.basadrito.app.designsystem.DesktopPreferences

internal class WindowsDesktopPreferences : DesktopPreferences {
    private val preferences = Preferences.userRoot().node("$desktopPreferencesRoot/desktop")
    private val avatar = MutableStateFlow(preferences.getBoolean("prefer2D", false))
    private val tray = MutableStateFlow(preferences.getBoolean("stayInTray", true))
    override val prefer2D = avatar.asStateFlow()
    override val stayInTray = tray.asStateFlow()

    override fun setPrefer2D(enabled: Boolean) {
        preferences.putBoolean("prefer2D", enabled)
        avatar.value = enabled
    }

    override fun setStayInTray(enabled: Boolean) {
        preferences.putBoolean("stayInTray", enabled)
        tray.value = enabled
    }
}
