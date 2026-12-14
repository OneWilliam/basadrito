package org.basadrito.app

import io.github.smyrgeorge.log4k.Level
import io.github.smyrgeorge.log4k.Logger
import java.awt.Color
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.image.BufferedImage
import java.security.MessageDigest
import java.util.prefs.Preferences
import org.basadrito.app.notifications.SystemNotifications

/** Desktop tray notifications require the application process to be running. */
internal class DesktopSystemNotifications(
    private val preferences: Preferences = Preferences.userRoot().node("org/basadrito/reminders")
) : SystemNotifications {
    override val refreshWhileRunning = true
    private val logger = Logger.of("BasadritoNotifications")
    private var icon: TrayIcon? = null
    private var red = false
    val menu = TrayMenu()

    fun updateIcon(useRed: Boolean) {
        red = useRed
        AppIcon.image(32, red)?.let { icon?.image = it }
    }

    private var onOpen: (() -> Unit)? = null
    private var onExit: (() -> Unit)? = null

    fun start(open: () -> Unit, exit: () -> Unit): Boolean {
        onOpen = open
        onExit = exit
        return ensureIcon() != null
    }

    private fun ensureIcon(): TrayIcon? =
        try {
            if (!SystemTray.isSupported()) null
            else
                icon
                    ?: createIcon().also {
                        SystemTray.getSystemTray().add(it)
                        icon = it
                    }
        } catch (error: Exception) {
            logger.log(
                Level.WARN,
                null,
                emptyMap(),
                "operation=NOTIFICATION_DELIVERY type=${error::class.simpleName ?: "Exception"} source=DESKTOP",
                emptyArray(),
                null,
            )
            null
        }

    override fun show(accountId: String, id: String, title: String, body: String): Boolean {
        return try {
            val key =
                MessageDigest.getInstance("SHA-256")
                    .digest("$accountId|$id".encodeToByteArray())
                    .joinToString("") { "%02x".format(it.toInt() and 255) }
            if (preferences.getBoolean(key, false)) return true
            val trayIcon = ensureIcon() ?: return false
            trayIcon.displayMessage(title, body, TrayIcon.MessageType.INFO)
            preferences.putBoolean(key, true)
            true
        } catch (error: Exception) {
            logger.log(
                Level.WARN,
                null,
                emptyMap(),
                "operation=NOTIFICATION_DELIVERY type=${error::class.simpleName ?: "Exception"} source=DESKTOP",
                emptyArray(),
                null,
            )
            false
        }
    }

    override fun clear() {
        removeIcon()
        if (onOpen != null && onExit != null) ensureIcon()
    }

    fun close() {
        onOpen = null
        onExit = null
        removeIcon()
    }

    private fun removeIcon() {
        menu.close()
        try {
            icon?.let { if (SystemTray.isSupported()) SystemTray.getSystemTray().remove(it) }
        } catch (error: Exception) {
            logger.log(
                Level.WARN,
                null,
                emptyMap(),
                "operation=NOTIFICATION_CLEAR type=${error::class.simpleName ?: "Exception"} source=DESKTOP",
                emptyArray(),
                null,
            )
        }
        icon = null
    }

    private fun createIcon(): TrayIcon {
        val image =
            AppIcon.image(32, red)
                ?: run {
                    // Respaldo dibujado si el recurso no estuviera presente.
                    BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB).also { fallback ->
                        val graphics = fallback.createGraphics()
                        try {
                            graphics.color = Color(0xF4, 0x66, 0x7D)
                            graphics.fillOval(1, 1, 30, 30)
                            graphics.color = Color.WHITE
                            graphics.font = graphics.font.deriveFont(java.awt.Font.BOLD, 20f)
                            graphics.drawString("B", 9, 23)
                        } finally {
                            graphics.dispose()
                        }
                    }
                }
        return TrayIcon(image, if (desktopBeta) "Basadrito Beta" else "Basadrito").apply {
            addMouseListener(
                object : MouseAdapter() {
                    override fun mouseReleased(event: MouseEvent) {
                        if (event.isPopupTrigger || event.button == MouseEvent.BUTTON3)
                            menu.show(red, { onOpen?.invoke() }, { onExit?.invoke() })
                    }
                }
            )
            isImageAutoSize = true
            addActionListener { onOpen?.invoke() }
        }
    }
}
