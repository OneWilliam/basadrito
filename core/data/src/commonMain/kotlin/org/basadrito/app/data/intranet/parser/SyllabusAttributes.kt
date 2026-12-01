package org.basadrito.app.data.intranet.parser

/** Only accept one complete pair in the current course block. */
internal fun syllabusAttributes(section: String): Pair<String, String>? {
    fun attribute(tag: String, name: String): String? =
        Regex(
                "\\b$name\\s*=\\s*([\"'])(.*?)\\1",
                RegexOption.IGNORE_CASE,
            )
            .find(tag)
            ?.groupValues
            ?.get(2)
            ?.takeIf { it.isNotBlank() }

    return Regex("<[^>]+>")
        .findAll(section)
        .mapNotNull { match ->
            val tag = match.value
            val student = attribute(tag, "data-studentSectionId") ?: return@mapNotNull null
            val teacher = attribute(tag, "data-syllabusTeacherId") ?: return@mapNotNull null
            student to teacher
        }
        .toList()
        .singleOrNull()
}
