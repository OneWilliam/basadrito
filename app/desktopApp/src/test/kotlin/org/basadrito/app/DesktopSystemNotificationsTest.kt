package org.basadrito.app

import java.awt.SystemTray
import java.util.UUID
import java.util.prefs.Preferences
import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopSystemNotificationsTest {
    @Test
    fun requestsDesktopDeliveryWhenTrayIsAvailable() {
        val preferences = Preferences.userRoot().node("org/basadrito/test/${UUID.randomUUID()}")
        val notifications = DesktopSystemNotifications(preferences)
        try {
            val delivered =
                notifications.show(
                    "fixture-account",
                    "fixture-reminder",
                    "Basadrito",
                    "Recordatorio de prueba",
                )
            assertEquals(SystemTray.isSupported(), delivered)
        } finally {
            notifications.close()
            preferences.removeNode()
        }
    }
}
