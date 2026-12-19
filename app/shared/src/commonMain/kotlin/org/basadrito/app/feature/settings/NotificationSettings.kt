package org.basadrito.app.feature.settings

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Preferencias de avisos: qué eventos avisar, con cuánta antelación y en qué horario callar. */
data class NotificationSettings(
    val messages: Boolean = true,
    val instantMessages: Boolean = false,
    val messagesIntervalMinutes: Int = 15,
    val newTasks: Boolean = true,
    val dueTasks: Boolean = true,
    val exams: Boolean = true,
    val courseNotices: Boolean = true,
    val others: Boolean = true,
    val dueLeadMinutes: Int = 60,
    val quietEnabled: Boolean = false,
    val quietStart: Int = 22,
    val quietEnd: Int = 7,
    val newGrades: Boolean = true,
)

interface NotificationPreferences {
    val settings: StateFlow<NotificationSettings>
    fun update(transform: (NotificationSettings) -> NotificationSettings)
}

class MemoryNotificationPreferences : NotificationPreferences {
    private val _settings = MutableStateFlow(NotificationSettings())
    override val settings: StateFlow<NotificationSettings> = _settings
    override fun update(transform: (NotificationSettings) -> NotificationSettings) {
        _settings.value = transform(_settings.value)
    }
}

val LocalNotificationPreferences = staticCompositionLocalOf<NotificationPreferences> {
    MemoryNotificationPreferences()
}

val dueLeadChoices = listOf(15, 30, 60, 180, 1440)
val messageIntervalChoices = listOf(15, 30, 60)

fun dueLeadLabel(minutes: Int): String =
    when (minutes) {
        15 -> "15 min"
        30 -> "30 min"
        60 -> "1 h"
        180 -> "3 h"
        1440 -> "1 día"
        else -> "$minutes min"
    }
