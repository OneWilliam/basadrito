package org.basadrito.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent

/** Abre la autorización en Chrome Custom Tabs (con respaldo en el navegador del sistema). */
internal fun openAuthTab(context: Context, url: String) {
    val uri = Uri.parse(url)
    try {
        val intent = CustomTabsIntent.Builder().setShowTitle(true).setUrlBarHidingEnabled(true).build().intent
        intent.data = uri
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (_: Exception) {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, uri)
                .addCategory(Intent.CATEGORY_BROWSABLE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
