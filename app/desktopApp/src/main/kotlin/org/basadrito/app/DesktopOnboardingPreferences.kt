package org.basadrito.app

import java.util.prefs.Preferences
import org.basadrito.app.feature.onboarding.OnboardingPreferences

internal class DesktopOnboardingPreferences : OnboardingPreferences {
    private val preferences = Preferences.userRoot().node("$desktopPreferencesRoot/onboarding")

    override fun isCompleted(): Boolean = preferences.getBoolean("completed", false)

    override fun markCompleted() {
        preferences.putBoolean("completed", true)
    }
}
