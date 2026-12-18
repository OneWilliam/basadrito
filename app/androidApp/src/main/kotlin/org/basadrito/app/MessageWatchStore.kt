package org.basadrito.app

import android.content.Context

internal class MessageWatchStore(context: Context) {
    private val prefs =
        context.applicationContext.getSharedPreferences("message-watch", Context.MODE_PRIVATE)

    var background: Boolean
        get() = prefs.getBoolean("background", true)
        set(value) {
            prefs.edit().putBoolean("background", value).apply()
        }

    var instant: Boolean
        get() = prefs.getBoolean("instant", false)
        set(value) {
            prefs.edit().putBoolean("instant", value).apply()
        }

    fun lastUnread(accountId: String): Int = prefs.getInt("last-$accountId", 0)

    fun setLastUnread(accountId: String, count: Int) {
        prefs.edit().putInt("last-$accountId", count).apply()
    }
}
