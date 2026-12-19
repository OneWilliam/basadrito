package org.basadrito.app

internal data class AndroidNotificationText(
    val title: String,
    val body: String,
    val source: String,
)

internal fun messageNotificationText(
    peerName: String,
    unread: Int,
    preview: String,
): AndroidNotificationText {
    val peer = peerName.trim()
    val multiple = unread > 1
    val title = when {
        peer.isEmpty() && multiple -> "Mensajes nuevos"
        peer.isEmpty() -> "Mensaje nuevo"
        multiple -> "Mensajes de $peer"
        else -> "Mensaje de $peer"
    }
    val body = preview.trim().ifEmpty {
        if (multiple) "$unread mensajes sin leer." else "Tienes un mensaje sin leer."
    }
    return AndroidNotificationText(title, body, "Aula virtual")
}

internal fun academicNotificationText(id: String, title: String, body: String): AndroidNotificationText =
    AndroidNotificationText(
        title = title.ifBlank { "Aviso académico" },
        body = body,
        source = when (id.substringBefore(':')) {
            "new-task", "task" -> "Tareas"
            "class" -> "Horario"
            "exam" -> "Calendario académico"
            "new-grades" -> "Intranet"
            else -> "Avisos académicos"
        },
    )
