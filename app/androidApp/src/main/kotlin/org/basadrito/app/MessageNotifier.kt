package org.basadrito.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import org.basadrito.app.data.repository.WatchedMessages

/** Avisos locales de mensajes sin leer; no usa push (la UNJBG no tiene AirNotifier). */
internal class MessageNotifier(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    fun notifyThreads(messages: WatchedMessages) {
        if (
            Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
        )
            return
        if (!manager.areNotificationsEnabled()) return
        ensureChannel()
        val open =
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        messages.threads.forEach { thread ->
            val body =
                thread.preview.ifBlank { "Tienes ${thread.unread} mensajes sin leer en el aula." }
            val notification =
                NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle("Nuevo mensaje de ${thread.peerName}")
                    .setContentText(body)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build()
            try {
                manager.notify(NOTIFY_BASE + thread.peerId, notification)
            } catch (_: SecurityException) {}
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val service = context.getSystemService(NotificationManager::class.java)
            if (service.getNotificationChannel(CHANNEL) == null) {
                service.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL,
                        "Mensajes nuevos",
                        NotificationManager.IMPORTANCE_HIGH,
                    )
                )
            }
        }
    }

    private companion object {
        const val CHANNEL = "messages"
        const val NOTIFY_BASE = 10_000
    }
}
