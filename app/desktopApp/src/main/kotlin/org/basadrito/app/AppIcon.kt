package org.basadrito.app

import java.awt.Image
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import javax.imageio.ImageIO

/** Icono de la aplicación: el mismo arte de la cabecera, listo para ventana, taskbar y bandeja. */
internal object AppIcon {
    private val source: BufferedImage? by lazy {
        AppIcon::class.java.getResourceAsStream("/basadrito.png")?.use { ImageIO.read(it) }
    }

    private val redSource by lazy {
        AppIcon::class.java.getResourceAsStream("/basadrito-red.png")?.use { ImageIO.read(it) }
    }

    fun image(size: Int, red: Boolean = false): BufferedImage? {
        val src = (if (red) redSource ?: source else source) ?: return null
        val out = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        val graphics = out.createGraphics()
        try {
            graphics.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR,
            )
            graphics.setRenderingHint(
                RenderingHints.KEY_RENDERING,
                RenderingHints.VALUE_RENDER_QUALITY,
            )
            graphics.setRenderingHint(
                RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON,
            )
            graphics.drawImage(src, 0, 0, size, size, null)
        } finally {
            graphics.dispose()
        }
        return out
    }

    /** Varias resoluciones para que Windows elija la nítida en taskbar y alt-tab. */
    fun windowImages(red: Boolean = false): List<Image> =
        listOf(16, 24, 32, 48, 64, 128, 256).mapNotNull { image(it, red) }
}
