package org.basadrito.app.feature.tools

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/**
 * Render mínimo de Markdown para las respuestas del Consultor: **negritas**, \`código\`,
 * viñetas (-, *, •), listas numeradas y títulos (#). No interpreta HTML.
 */
internal fun consultantMarkdown(
    text: String,
    color: Color,
    codeBackground: Color = color.copy(alpha = 0.10f),
): AnnotatedString =
    buildAnnotatedString {
        val lines = text.replace("\r\n", "\n").split("\n")
        lines.forEachIndexed { index, raw ->
            if (index > 0) append('\n')
            var line = raw.trimEnd()
            val bullet = Regex("^\\s*[-*•]\\s+").find(line)
            val heading = Regex("^#{1,6}\\s+").find(line)
            if (heading != null) {
                line = line.substring(heading.range.last + 1)
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { appendInline(line, color, codeBackground) }
            } else {
                if (bullet != null) {
                    append("• ")
                    line = line.substring(bullet.range.last + 1)
                }
                appendInline(line, color, codeBackground)
            }
        }
    }

private fun AnnotatedString.Builder.appendInline(line: String, color: Color, codeBackground: Color) {
    var i = 0
    while (i < line.length) {
        if (line.startsWith("**", i)) {
            val end = line.indexOf("**", i + 2)
            if (end > i + 1) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = color)) {
                    append(line.substring(i + 2, end))
                }
                i = end + 2
                continue
            }
            append("**")
            i += 2
        } else if (line[i] == '\u0060') {
            val end = line.indexOf('\u0060', i + 1)
            if (end > i) {
                withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBackground)) {
                    append(line.substring(i + 1, end))
                }
                i = end + 1
                continue
            }
            append(line[i])
            i++
        } else {
            append(line[i])
            i++
        }
    }
}
