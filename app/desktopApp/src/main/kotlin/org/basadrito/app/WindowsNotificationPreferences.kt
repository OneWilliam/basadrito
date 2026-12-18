package org.basadrito.app

import java.util.prefs.Preferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.basadrito.app.feature.settings.NotificationPreferences
import org.basadrito.app.feature.settings.NotificationSettings

internal class WindowsNotificationPreferences : NotificationPreferences {
    private val prefs = Preferences.userRoot().node("$desktopPreferencesRoot/notifications")
    private val _settings = MutableStateFlow(load())
    override val settings: StateFlow<NotificationSettings> = _settings

    private fun load() = NotificationSettings(
        messages = prefs.getBoolean("messages", true),
        instantMessages = prefs.getBoolean("instant", false),
        messagesIntervalMinutes = prefs.getInt("interval", 15),
        newTasks = prefs.getBoolean("newTasks", true),
        dueTasks = prefs.getBoolean("dueTasks", true),
        exams = prefs.getBoolean("exams", true),
        courseNotices = prefs.getBoolean("courseNotices", true),
        others = prefs.getBoolean("others", true),
        dueLeadMinutes = prefs.getInt("lead", 60),
        quietEnabled = prefs.getBoolean("quiet", false),
        quietStart = prefs.getInt("quietStart", 22),
        quietEnd = prefs.getInt("quietEnd", 7),
    )

    override fun update(transform: (NotificationSettings) -> NotificationSettings) {
        val next = transform(settings.value)
        _settings.value = next
        prefs.putBoolean("messages", next.messages)
        prefs.putBoolean("instant", next.instantMessages)
        prefs.putInt("interval", next.messagesIntervalMinutes)
        prefs.putBoolean("newTasks", next.newTasks)
        prefs.putBoolean("dueTasks", next.dueTasks)
        prefs.putBoolean("exams", next.exams)
        prefs.putBoolean("courseNotices", next.courseNotices)
        prefs.putBoolean("others", next.others)
        prefs.putInt("lead", next.dueLeadMinutes)
        prefs.putBoolean("quiet", next.quietEnabled)
        prefs.putInt("quietStart", next.quietStart)
        prefs.putInt("quietEnd", next.quietEnd)
        prefs.flush()
    }
}
