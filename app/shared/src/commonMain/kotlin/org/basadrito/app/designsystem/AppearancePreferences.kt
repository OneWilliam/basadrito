package org.basadrito.app.designsystem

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

    fun setMode(mode: ThemeMode)

    fun setBackgroundGradient(enabled: Boolean)
}

class MemoryAppearancePreferences(
    initial: ThemeMode = ThemeMode.SYSTEM,
    initialBackgroundGradient: Boolean = false,
) : AppearancePreferences {
    private val value = MutableStateFlow(initial)
    private val gradient = MutableStateFlow(initialBackgroundGradient)
    override val mode = value.asStateFlow()
    override val backgroundGradient = gradient.asStateFlow()

    override fun setMode(mode: ThemeMode) {
        value.value = mode
    }

    override fun setBackgroundGradient(enabled: Boolean) {
        gradient.value = enabled
    }
}
