package org.basadrito.app

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import kotlin.math.roundToInt
import org.basadrito.app.designsystem.AppIconVariant

/** The launcher choice affects notification art, but Android's status icon always stays monochrome. */
internal class AndroidNotificationAppearance(private val context: Context) {
    private val variant = runCatching { AndroidAppIconPreferences.currentVariant(context) }
        .getOrDefault(AppIconVariant.RED)
    private val accent = when (variant) {
        AppIconVariant.ORIGINAL -> 0xFFE44756.toInt()
        AppIconVariant.BLACK -> 0xFF646878.toInt()
        AppIconVariant.RED -> 0xFFCE384B.toInt()
        AppIconVariant.BLUE -> 0xFF356FDB.toInt()
        AppIconVariant.PURPLE -> 0xFF8852BD.toInt()
    }
    private val artwork by lazy {
        runCatching {
            val size = (64 * context.resources.displayMetrics.density).roundToInt().coerceIn(64, 256)
            ContextCompat.getDrawable(context, AndroidAppIconPreferences.artwork(variant))
                ?.toBitmap(width = size, height = size)
        }.getOrNull()
    }

    fun builder(channel: String, largeIcon: Boolean = false): NotificationCompat.Builder =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(accent)
            .apply { if (largeIcon) artwork?.let { setLargeIcon(it) } }

    fun privateCard(
        channel: String,
        copy: AndroidNotificationText,
        category: String,
    ): NotificationCompat.Builder =
        builder(channel, largeIcon = true)
            .setCategory(category)
            .setContentTitle(copy.title)
            .setContentText(copy.body)
            .setSubText(copy.source)
            .setStyle(NotificationCompat.BigTextStyle().bigText(copy.body))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                builder(channel)
                    .setContentTitle("Notificación de Basadrito")
                    .setContentText("Desbloquea para ver los detalles.")
                    .build()
            )
}
