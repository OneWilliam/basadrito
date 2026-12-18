package org.basadrito.app

import org.basadrito.app.data.repository.MessageWatcher

/**
 * Una comprobación de mensajes sin leer: avisa si el contador subió y recuerda el nuevo valor para
 * no repetir el aviso. Devuelve false si no hay sesión de Moodle (el llamador decide qué hacer).
 */
internal suspend fun runMessageWatchCheck(app: BasadritoApplication): Boolean {
    val settings = AndroidNotificationPreferences(app).settings.value
    val watcher = MessageWatcher(app.session)
    if (!watcher.hasSession()) return false
    val watched = watcher.check().getOrNull() ?: return true
    val store = MessageWatchStore(app)
    val previous = store.lastUnread(watched.accountId)
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    val quiet = AndroidNotificationPreferences.isQuiet(settings, hour)
    if (settings.messages && !quiet && watched.totalUnread > previous) MessageNotifier(app).notifyThreads(watched)
    if (watched.totalUnread != previous) store.setLastUnread(watched.accountId, watched.totalUnread)
    return true
}
