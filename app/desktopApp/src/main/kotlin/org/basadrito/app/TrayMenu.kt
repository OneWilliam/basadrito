package org.basadrito.app

import java.awt.*
import java.awt.event.*
import java.awt.geom.RoundRectangle2D
import javax.swing.*
import javax.swing.border.EmptyBorder

/** Se crea solo al abrirlo. Las coordenadas de AWT ya incluyen la escala del monitor. */
internal class TrayMenu {
    var dark = false
    var accent = Color(0x895AFF)
    private var current: JDialog? = null

    fun close() {
        current?.dispose()
        current = null
    }

    fun show(red: Boolean, open: () -> Unit, exit: () -> Unit) {
        close()
        val mouse = MouseInfo.getPointerInfo() ?: return
        val config = mouse.device.defaultConfiguration
        val area = config.bounds
        val inset = Toolkit.getDefaultToolkit().getScreenInsets(config)
        val base = if (dark) Color(0x202024) else Color(0xFAFAFC)
        val ink = if (dark) Color(0xF6F5FB) else Color(0x212128)
        val dialog = JDialog(null as Frame?, "Basadrito", false, config)
        current = dialog
        dialog.isUndecorated = true
        dialog.type = Window.Type.POPUP
        dialog.isAlwaysOnTop = true
        val panel =
            JPanel(GridLayout(3, 1, 0, 3)).apply {
                background = base
                border = EmptyBorder(7, 7, 7, 7)
            }
        val face = Font("Segoe UI", Font.PLAIN, 14)
        panel.add(
            JLabel(
                    if (desktopBeta) "Basadrito Beta" else "Basadrito",
                    ImageIcon(AppIcon.image(24, red)),
                    SwingConstants.LEFT,
                )
                .apply {
                    border = EmptyBorder(0, 10, 0, 10)
                    font = face.deriveFont(Font.BOLD)
                    foreground = ink
                    iconTextGap = 10
                }
        )
        fun action(label: String, quit: Boolean, run: () -> Unit) {
            val button =
                object : JButton(label) {
                    override fun paintComponent(g: Graphics) {
                        val canvas = g.create() as Graphics2D
                        canvas.setRenderingHint(
                            RenderingHints.KEY_ANTIALIASING,
                            RenderingHints.VALUE_ANTIALIAS_ON,
                        )
                        if (model.isRollover || isFocusOwner) {
                            canvas.color =
                                Color(
                                    accent.red,
                                    accent.green,
                                    accent.blue,
                                    if (model.isPressed) 64 else 34,
                                )
                            canvas.fillRoundRect(0, 0, width, height, 14, 14)
                        }
                        canvas.color = foreground
                        canvas.stroke =
                            BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                        canvas.translate(14, height / 2 - 8)
                        if (quit) {
                            canvas.drawArc(1, 1, 14, 14, 125, 290)
                            canvas.drawLine(8, 0, 8, 7)
                        } else {
                            canvas.drawRoundRect(0, 1, 16, 14, 4, 4)
                            canvas.drawLine(0, 5, 16, 5)
                        }
                        canvas.dispose()
                        super.paintComponent(g)
                    }
                }
            button.apply {
                isOpaque = false
                isContentAreaFilled = false
                isFocusPainted = false
                isRolloverEnabled = true
                horizontalAlignment = SwingConstants.LEFT
                foreground = if (quit) Color(if (dark) 0xFF999C else 0xAD2034) else ink
                font = face
                border = EmptyBorder(8, 44, 8, 14)
                preferredSize = Dimension(214, 39)
                addActionListener {
                    close()
                    run()
                }
                getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "pressed")
                getInputMap().put(KeyStroke.getKeyStroke("released ENTER"), "released")
            }
            panel.add(button)
        }
        action("Abrir Basadrito", false, open)
        action("Salir", true, exit)
        dialog.contentPane = panel
        dialog.rootPane.registerKeyboardAction(
            { close() },
            KeyStroke.getKeyStroke("ESCAPE"),
            JComponent.WHEN_IN_FOCUSED_WINDOW,
        )
        dialog.addWindowFocusListener(
            object : WindowAdapter() {
                override fun windowLostFocus(e: WindowEvent) {
                    if (current === dialog) close()
                }
            }
        )
        dialog.pack()
        if (
            mouse.device.isWindowTranslucencySupported(
                GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSPARENT
            )
        )
            dialog.shape =
                RoundRectangle2D.Double(
                    0.0,
                    0.0,
                    dialog.width.toDouble(),
                    dialog.height.toDouble(),
                    22.0,
                    22.0,
                )
        dialog.setLocation(
            (mouse.location.x - dialog.width / 2)
                .coerceAtMost(area.x + area.width - inset.right - dialog.width - 6)
                .coerceAtLeast(area.x + inset.left + 6),
            (mouse.location.y - dialog.height - 8)
                .coerceAtMost(area.y + area.height - inset.bottom - dialog.height - 6)
                .coerceAtLeast(area.y + inset.top + 6),
        )
        dialog.isVisible = true
        dialog.toFront()
        dialog.requestFocus()
    }
}
