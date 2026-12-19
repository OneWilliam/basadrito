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
import java.security.MessageDigest
import java.util.Calendar
import org.basadrito.app.domain.academic.CourseGradeDetail
import org.basadrito.app.notifications.GradePublicationNotifications
import org.basadrito.app.notifications.publishedGradeUnits
import org.basadrito.app.domain.diagnostics.DiagnosticEvent
import org.basadrito.app.domain.diagnostics.DiagnosticOperation
import org.basadrito.app.domain.diagnostics.Diagnostics
import org.basadrito.app.notifications.SystemNotifications

internal class AndroidSystemNotifications(
    private val context: Context,
    private val diagnostics: Diagnostics,
    private val requestPermission: (() -> Unit)? = null,
) : SystemNotifications, GradePublicationNotifications {
    private val manager = NotificationManagerCompat.from(context)
    private val preferences =
        context.getSharedPreferences("academic-reminders", Context.MODE_PRIVATE)
    private var requested = false

    override fun show(accountId: String, id: String, title: String, body: String): Boolean =
        try {
            val key = if (id.startsWith("new-grades:")) {
                gradePrefix(accountId) + "delivered:" + opaqueKey(id)
            } else opaqueKey("$accountId|$id")
            if (preferences.getBoolean(key, false)) true
            else
                showReminder(id, title, body).also {
                    if (it) preferences.edit().putBoolean(key, true).apply()
                }
        } catch (error: Exception) {
            diagnostics.report(
                DiagnosticEvent(
                    DiagnosticOperation.NOTIFICATION_DELIVERY,
                    error::class.simpleName ?: "Exception",
                    source = "ANDROID",
                )
            )
            false
        }

    override fun publishGradeSnapshot(
        accountId: String,
        period: String,
        grades: List<CourseGradeDetail>,
    ) {
        val units = publishedGradeUnits(grades)
        // Empty or unrecognized responses must not become the initial baseline.
        if (units.isEmpty()) return
        val settings = AndroidNotificationPreferences(context).settings.value
        if (!settings.newGrades) return
        // WorkManager cannot prompt. Ask once from the foreground after confirming
        // that the active Intranet account actually supports grade notifications.
        if (needsNotificationPermission() && requestPermission != null &&
            !preferences.getBoolean(GRADE_PERMISSION_PROMPTED, false)
        ) {
            preferences.edit().putBoolean(GRADE_PERMISSION_PROMPTED, true).apply()
            requestNotificationPermissionOnce()
        }
        val key = gradePrefix(accountId) + "baseline:" + opaqueKey(period)
        val seen = preferences.getStringSet(key, null)?.toMutableSet()
        if (seen == null) {
            val baseline = units.flatMap { unit ->
                unit.grades.keys.map { opaqueKey(unit.slotId(it)) }
            }.toSet()
            preferences.edit().putStringSet(key, baseline).apply()
            return
        }
        if (AndroidNotificationPreferences.isQuiet(settings, Calendar.getInstance().get(Calendar.HOUR_OF_DAY))) return
        var changed = false
        for (unit in units) {
            val unseen = unit.grades.keys.associateWith { opaqueKey(unit.slotId(it)) }
                .filterValues { it !in seen }
            if (unseen.isEmpty()) continue
            val id = "new-grades:" + opaqueKey(period + unseen.values.sorted().joinToString())
            if (show(accountId, id, "Notas publicadas en Intranet", unit.message(unseen.keys))) {
                seen.addAll(unseen.values)
                changed = true
            }
        }
        if (changed) preferences.edit().putStringSet(key, seen).apply()
    }

    private fun needsNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED

    private fun requestNotificationPermissionOnce() {
        if (requested || requestPermission == null) return
        requested = true
        requestPermission.invoke()
    }

    private fun showReminder(id: String, title: String, body: String): Boolean {
        if (needsNotificationPermission()) {
            requestNotificationPermissionOnce()
            return false
        }
        if (!manager.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= 26) {
            val channel =
                NotificationChannel(
                    CHANNEL,
                    "Recordatorios académicos",
                    NotificationManager.IMPORTANCE_DEFAULT,
                )
            val service = context.getSystemService(NotificationManager::class.java)
            service.createNotificationChannel(channel)
            if (
                service.getNotificationChannel(CHANNEL)?.importance ==
                    NotificationManager.IMPORTANCE_NONE
            )
                return false
        }
        val intent =
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val open =
            PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val notification =
            AndroidNotificationAppearance(context)
                .privateCard(
                    CHANNEL,
                    academicNotificationText(id, title, body),
                    NotificationCompat.CATEGORY_REMINDER,
                )
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
        manager.notify("reminder:$id", 0, notification)
        return true
    }

    override fun clear() {
        try {
            context
                .getSystemService(NotificationManager::class.java)
                .activeNotifications
                .filter { it.tag?.startsWith("reminder:") == true }
                .forEach { manager.cancel(it.tag, it.id) }
        } catch (error: Exception) {
            diagnostics.report(
                DiagnosticEvent(
                    DiagnosticOperation.NOTIFICATION_CLEAR,
                    error::class.simpleName ?: "Exception",
                    source = "ANDROID",
                )
            )
        }
    }

    companion object {
        private const val CHANNEL = "academic_reminders"
        private const val GRADE_PERMISSION_PROMPTED = "grade-permission-prompted"

        fun clearGradeHistory(context: Context, accountId: String) {
            val prefs = context.getSharedPreferences("academic-reminders", Context.MODE_PRIVATE)
            val prefix = gradePrefix(accountId)
            val editor = prefs.edit()
            prefs.all.keys.filter { it.startsWith(prefix) }.forEach { editor.remove(it) }
            check(editor.commit()) { "No se pudo borrar el historial de avisos de notas." }
        }

        private fun gradePrefix(accountId: String) = "grades:${opaqueKey(accountId)}:"

        private fun opaqueKey(value: String): String =
            MessageDigest.getInstance("SHA-256")
                .digest(value.encodeToByteArray())
                .joinToString("") { "%02x".format(it.toInt() and 255) }
    }
}
