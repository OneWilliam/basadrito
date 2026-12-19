package org.basadrito.app.designsystem

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.StateFlow

enum class AppIconVariant(val label: String) {
    ORIGINAL("Original"),
    BLACK("Negro"),
    RED("Rojo"),
    BLUE("Azul"),
    PURPLE("Violeta"),
}

/** The home-screen icon is device-wide, independent of the active academic account or theme. */
interface AppIconPreferences {
    val icon: StateFlow<AppIconVariant>
    val options: List<AppIconVariant>
    val description: String

    /** Returns true only after the platform accepts the selected icon. */
    suspend fun setIcon(icon: AppIconVariant): Boolean
}

val LocalAppIconPreferences = staticCompositionLocalOf<AppIconPreferences?> { null }
