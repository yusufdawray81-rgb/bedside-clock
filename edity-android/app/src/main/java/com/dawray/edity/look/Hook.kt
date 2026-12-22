package com.dawray.edity.look

/** Tidies a title the owner asked Edi for. Titles for AI edits come from [TitleWriter]. */
object HookText {
    /** Accepts a title only if it has 3 to 8 words; strips quotes and a trailing full stop. */
    fun tidy(raw: String): String? {
        val text = raw.trim().trim('"', '\u201C', '\u201D', '\'').trimEnd('.', ',').replace(Regex("\\s+"), " ")
        val count = text.split(" ").count { it.isNotBlank() }
        return if (count in 3..8) text.replaceFirstChar { it.uppercase() } else null
    }
}
