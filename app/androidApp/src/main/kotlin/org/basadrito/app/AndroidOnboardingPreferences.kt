package org.basadrito.app

import android.content.Context
import org.basadrito.app.feature.onboarding.OnboardingPreferences

class AndroidOnboardingPreferences(context: Context) : OnboardingPreferences {
    private val preferences =
        context.applicationContext.getSharedPreferences("onboarding", Context.MODE_PRIVATE)

    override fun isCompleted() = preferences.getBoolean("completed", false)

    override fun lastRelease(): String? = preferences.getString("release", null)
    override fun markRelease(version: String) { preferences.edit().putString("release", version).apply() }

    override fun markCompleted() {
        preferences.edit().putBoolean("completed", true).apply()
    }
}
