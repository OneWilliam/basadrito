package org.basadrito.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import org.basadrito.app.domain.diagnostics.Diagnostics
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidSystemNotificationsTest {
    @Test
    fun requestsPermissionOrPostsAndClearsReminder() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var requested = false
        val sink =
            AndroidSystemNotifications(
                context,
                Diagnostics { error("Unexpected diagnostic: ${it.operation}") },
            ) {
                requested = true
            }
        val id = "test:${UUID.randomUUID()}"
        val manager = context.getSystemService(android.app.NotificationManager::class.java)
        val existingReminders =
            manager.activeNotifications.any { it.tag?.startsWith("reminder:") == true }
        val missingPermission =
            Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
        try {
            val sent =
                sink.show("fixture-account", id, "Recordatorio de prueba", "Contenido de prueba")
            if (missingPermission) {
                assertFalse(sent)
                assertTrue(requested)
            } else {
                val channelEnabled =
                    Build.VERSION.SDK_INT < 26 ||
                        manager.getNotificationChannel("academic_reminders")?.importance !=
                            android.app.NotificationManager.IMPORTANCE_NONE
                val enabled =
                    NotificationManagerCompat.from(context).areNotificationsEnabled() &&
                        channelEnabled
                org.junit.Assert.assertEquals(enabled, sent)
                if (sent) {
                    assertTrue(manager.activeNotifications.any { it.tag == "reminder:$id" })
                    if (!existingReminders) sink.clear()
                    else NotificationManagerCompat.from(context).cancel("reminder:$id", 0)
                    assertFalse(manager.activeNotifications.any { it.tag == "reminder:$id" })
                }
            }
        } finally {
            NotificationManagerCompat.from(context).cancel("reminder:$id", 0)
        }
    }
}
