package org.basadrito.app.data.moodle

import org.basadrito.app.data.intranet.parser.decodeHtmlEntities

/**
 * El enunciado de Moodle llega como HTML. Se conserva el texto y los saltos de párrafo, pero no se
 * interpretan etiquetas: la app nunca renderiza HTML del proveedor.
 */
internal fun moodleIntroText(html: String): String {
    if (html.isBlank()) return ""
    val withBreaks =
        html
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(p|div|li|h[1-6]|tr|blockquote)\\s*>"), "\n")
            .replace(Regex("(?i)<li[^>]*>"), "• ")
    return decodeHtmlEntities(withBreaks.replace(Regex("<[^>]+>"), ""))
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .lines()
        .map { line -> line.replace(Regex("[ \t\u00A0]+"), " ").trim() }
        .filter { it.isNotEmpty() }
        .joinToString("\n")
}
