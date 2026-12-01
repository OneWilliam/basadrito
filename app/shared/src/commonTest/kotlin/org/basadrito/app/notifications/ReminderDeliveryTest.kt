package org.basadrito.app.notifications

import kotlin.test.Test
import kotlin.test.assertEquals

class ReminderDeliveryTest {
    @Test
    fun retriesUnavailableDeliveryAndDoesNotDuplicateSuccessfulReminder() {
        var allowed = false
        val delivered = mutableListOf<String>()
        val sink =
            object : SystemNotifications {
                override fun show(
                    accountId: String,
                    id: String,
                    title: String,
                    body: String,
                ): Boolean {
                    if (!allowed) return false
                    delivered += id
                    return true
                }

                override fun clear() = Unit
            }
        val reminders = ReminderDelivery("account-a", sink)
        reminders.deliver("task:1:123", "Tarea", "Detalle")
        allowed = true
        reminders.deliver("task:1:123", "Tarea", "Detalle")
        reminders.deliver("task:1:123", "Tarea", "Detalle")
        reminders.deliver("task:1:456", "Tarea", "Detalle")
        assertEquals(listOf("task:1:123", "task:1:456"), delivered)
    }
}
