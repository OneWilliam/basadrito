package org.basadrito.app

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.basadrito.app.feature.settings.NotificationPreferences
import org.basadrito.app.feature.settings.NotificationSettings

/** Preferencias de avisos persistidas; al cambiar mensajes/instante sincroniza WorkManager y el servicio. */
internal class AndroidNotificationPreferences(context: Context) : NotificationPreferences {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("notification-settings", Context.MODE_PRIVATE)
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
        newGrades = prefs.getBoolean("newGrades", true),
    )

    override fun update(transform: (NotificationSettings) -> NotificationSettings) {
        val before = _settings.value
        val next = transform(before)
        _settings.value = next
        prefs.edit()
            .putBoolean("messages", next.messages)
            .putBoolean("instant", next.instantMessages)
            .putInt("interval", next.messagesIntervalMinutes)
            .putBoolean("newTasks", next.newTasks)
            .putBoolean("dueTasks", next.dueTasks)
            .putBoolean("exams", next.exams)
            .putBoolean("courseNotices", next.courseNotices)
            .putBoolean("others", next.others)
            .putInt("lead", next.dueLeadMinutes)
            .putBoolean("quiet", next.quietEnabled)
            .putInt("quietStart", next.quietStart)
            .putInt("quietEnd", next.quietEnd)
            .putBoolean("newGrades", next.newGrades)
            .apply()
        if (next.instantMessages != before.instantMessages) {
            MessageWatchStore(app).instant = next.instantMessages
            if (next.instantMessages) MessageWatchScheduler.startInstant(app)
            else MessageWatchScheduler.stopInstant(app)
        }
        MessageWatchScheduler.syncWork(app)
        if (next.newGrades != before.newGrades) GradeWatchScheduler.syncWork(app)
    }

    companion object {
        fun isQuiet(settings: NotificationSettings, hour: Int): Boolean {
            if (!settings.quietEnabled || settings.quietStart == settings.quietEnd) return false
            return if (settings.quietStart < settings.quietEnd) hour in settings.quietStart until settings.quietEnd
            else hour >= settings.quietStart || hour < settings.quietEnd
        }
    }
}
