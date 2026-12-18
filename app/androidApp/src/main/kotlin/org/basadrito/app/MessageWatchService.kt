package org.basadrito.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * "Modo instantáneo" (opt-in): servicio en primer plano con notificación permanente que consulta
 * los mensajes sin leer cada 30 s. Al cerrar sesión o pulsar Detener se apaga solo.
 */
class MessageWatchService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loop: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            AndroidNotificationPreferences(this).update { it.copy(instantMessages = false) }
            stopSelf()
            return START_NOT_STICKY
        }
        val type =
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, FOREGROUND_ID, foregroundNotification(), type)
        if (loop?.isActive != true) {
            loop = scope.launch {
                while (isActive) {
                    val app = applicationContext as? BasadritoApplication
                    val ok =
                        try {
                            app != null && runMessageWatchCheck(app)
                        } catch (_: Exception) {
                            true
                        }
                    if (!ok) {
                        AndroidNotificationPreferences(applicationContext).update { it.copy(instantMessages = false) }
                        stopSelf()
                        break
                    }
                    delay(POLL_MS)
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        loop?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL,
                        "Vigilancia de mensajes",
                        NotificationManager.IMPORTANCE_LOW,
                    )
                )
            }
        }
    }

    private fun foregroundNotification(): Notification {
        val open =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val stop =
            PendingIntent.getService(
                this,
                1,
                Intent(this, MessageWatchService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Basadrito revisa tus mensajes")
            .setContentText("Consulta cada 30 s · usa Detener para apagarlo")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(0, "Detener", stop)
            .build()
    }

    companion object {
        const val ACTION_STOP = "org.basadrito.app.action.STOP_MESSAGE_WATCH"
        private const val CHANNEL = "message-watch"
        private const val FOREGROUND_ID = 7_001
        private const val POLL_MS = 30_000L
    }
}
