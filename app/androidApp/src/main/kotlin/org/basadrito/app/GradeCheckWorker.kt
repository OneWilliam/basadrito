package org.basadrito.app

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.util.Calendar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.basadrito.app.domain.calendar.institutionToday
import org.basadrito.app.domain.diagnostics.DiagnosticEvent
import org.basadrito.app.domain.diagnostics.DiagnosticOperation
import org.basadrito.app.notifications.gradeNotificationPeriod

/** The periodic request is independent of Moodle messages and does not need an Activity. */
class GradeCheckWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.Main) {
        val app = applicationContext as? BasadritoApplication ?: return@withContext Result.success()
        try {
            checkGrades(app)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            report(app, error)
        }
        // Expired access, quiet hours and transient failures must not start a tight retry loop.
        Result.success()
    }

    private suspend fun checkGrades(app: BasadritoApplication) {
        if (!canCheck(app)) return
        val period = gradeNotificationPeriod(institutionToday()) ?: return
        // A deletion interrupted by process death is finished by foreground auth, not by this worker.
        if (AndroidCourseFiles(app).pending().isNotEmpty() || !canCheck(app)) return
        app.session.readGradesForBackground(period) { accountId, grades ->
            if (canCheck(app) && gradeNotificationPeriod(institutionToday()) == period) {
                AndroidSystemNotifications(app, app.diagnostics)
                    .publishGradeSnapshot(accountId, period, grades)
            }
        }.onFailure { report(app, it) }
    }

    private fun canCheck(app: BasadritoApplication): Boolean {
        if (app.gradeScreenVisible || !NotificationManagerCompat.from(app).areNotificationsEnabled()) {
            return false
        }
        val settings = AndroidNotificationPreferences(app).settings.value
        return settings.newGrades && !AndroidNotificationPreferences.isQuiet(
            settings, Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        )
    }

    private fun report(app: BasadritoApplication, error: Throwable) {
        app.diagnostics.report(
            DiagnosticEvent(
                DiagnosticOperation.NOTIFICATION_DELIVERY,
                error::class.simpleName ?: "Exception",
                source = "INTRANET",
            )
        )
    }
}
