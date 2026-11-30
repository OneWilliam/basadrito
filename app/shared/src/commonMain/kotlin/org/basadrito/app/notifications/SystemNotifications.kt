package org.basadrito.app.notifications

/** Platform delivery for academic reminders while an account is active. */
interface SystemNotifications {
    val refreshWhileRunning: Boolean
        get() = false

    /** Returns false when the platform cannot currently deliver the notification. */
    fun show(accountId: String, id: String, title: String, body: String): Boolean

    fun clear()
}

internal class ReminderDelivery(
    private val accountId: String,
    private val notifications: SystemNotifications,
) {
    private val delivered = mutableSetOf<String>()

    fun deliver(id: String, title: String, body: String) {
        if (id !in delivered && notifications.show(accountId, id, title, body)) delivered.add(id)
    }
}
