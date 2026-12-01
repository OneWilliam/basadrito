package org.basadrito.app.designsystem

import androidx.compose.runtime.*

internal data class HomeNotice(
    val id: String,
    val title: String,
    val detail: String,
    val task: Boolean,
)

internal val LocalNotificationCenter = staticCompositionLocalOf<NotificationCenter?> { null }

internal class NotificationCenter {
    private val groups = mutableStateMapOf<String, List<HomeNotice>>()
    var read by mutableStateOf(emptyList<String>())
    var open by mutableStateOf(false)
    val notices: List<HomeNotice>
        get() = groups.values.flatten().distinctBy { it.id }

    val unread: Int
        get() = notices.count { it.id !in read }

    fun publish(group: String, notices: List<HomeNotice>) {
        groups[group] = notices
    }
}
