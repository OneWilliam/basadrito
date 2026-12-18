package org.basadrito.app

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

internal object MessageWatchScheduler {
    private const val WORK = "message-watch"

    /** Encola o cancela la comprobación periódica según la preferencia guardada. */
    fun syncWork(context: Context) {
        val settings = AndroidNotificationPreferences(context).settings.value
        val work = WorkManager.getInstance(context)
        if (settings.messages) {
            val minutes = settings.messagesIntervalMinutes.coerceAtLeast(15).toLong()
            val request =
                PeriodicWorkRequestBuilder<MessageCheckWorker>(minutes, TimeUnit.MINUTES)
                    .setConstraints(
                        Constraints.Builder()
                            .setRequiredNetworkType(NetworkType.CONNECTED)
                            .setRequiresBatteryNotLow(true)
                            .build()
                    )
                    .build()
            work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
        } else {
            work.cancelUniqueWork(WORK)
        }
    }

    fun startInstant(context: Context) {
        ContextCompat.startForegroundService(context, Intent(context, MessageWatchService::class.java))
    }

    fun stopInstant(context: Context) {
        context.stopService(Intent(context, MessageWatchService::class.java))
    }
}
