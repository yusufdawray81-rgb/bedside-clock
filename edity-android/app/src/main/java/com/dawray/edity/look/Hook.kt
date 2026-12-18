package com.dawray.edity.look

/** Offline hook title: the opening words, trimmed to the PRD's 3 to 8 words. */
object HookText {
    fun fallback(words: List<TimedWord>): String? {
        val firstSentence = mutableListOf<String>()
        for (w in words) {
            firstSentence += w.text.trim()
            if (w.text.trimEnd().let { it.endsWith(".") || it.endsWith("?") || it.endsWith("!") }) break
            if (firstSentence.size >= 8) break
        }
        if (firstSentence.size < 3) return null
        return tidy(firstSentence.joinToString(" "))
    }

    /** Accepts a title only if it has 3 to 8 words; strips quotes and a trailing full stop. */
    fun tidy(raw: String): String? {
        val text = raw.trim().trim('"', '\u201C', '\u201D', '\'').trimEnd('.', ',').replace(Regex("\\s+"), " ")
        val count = text.split(" ").count { it.isNotBlank() }
        return if (count in 3..8) text.replaceFirstChar { it.uppercase() } else null
    }
}
