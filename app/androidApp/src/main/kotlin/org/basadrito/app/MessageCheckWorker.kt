package org.basadrito.app

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/** Comprobación periódica (15 min): la primera consulta de Moodle mide ~44 bytes. */
class MessageCheckWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? BasadritoApplication ?: return Result.success()
        return try {
            runMessageWatchCheck(app)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
