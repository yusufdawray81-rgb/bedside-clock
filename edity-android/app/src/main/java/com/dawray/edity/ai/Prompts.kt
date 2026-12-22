package com.dawray.edity.ai

import com.dawray.edity.look.TimedWord
import com.dawray.edity.style.StyleProfile

/**
 * What Edi's on-device model is asked, and how its answers are read. Answers
 * are checked strictly: anything that doesn't fit is thrown away and the
 * offline rules are used instead, so a confused model can't break an edit.
 */
object Prompts {
    /** Keeps prompts inside the model's 1280-token window (roughly 4 characters a token). */
    const val MAX_TRANSCRIPT_CHARS = 1600

    fun styleNotes(profile: StyleProfile?): String {
        if (profile == null || !profile.learned) return ""
        val notes = if (profile.notes.isEmpty()) "" else "\nRecently the owner ${profile.notes.takeLast(5).joinToString("; ")}."
        return "\nThe owner's style: ${profile.feel}$notes"
    }

    fun hook(transcript: String, profile: StyleProfile?): String =
        """
        You are Edi, an expert short-video editor. Write a hook title for the start of this video.
        Rules: 2 to 5 words, says what the video is about using words the speaker used, no numbers of things, no ages, no hashtags, no emojis, no quotes. Good example: the 2027 non-negotiables.${styleNotes(profile)}

        Transcript: ${transcript.take(MAX_TRANSCRIPT_CHARS)}

        Reply with the title only.
        """.trimIndent()

    fun readHook(answer: String): String? {
        val line = answer.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return null
        val clean = line.removePrefix("Title:").removePrefix("title:").replace(Regex("[#*_]"), "").trim().trim('"', '\u201C', '\u201D').trimEnd('.')
        return clean.takeIf { it.isNotEmpty() }
    }

    fun photos(words: List<TimedWord>, count: Int, kinds: List<String> = emptyList()): String {
        val transcript = words.joinToString(" ") { it.text }.take(MAX_TRANSCRIPT_CHARS)
        val usual = if (kinds.isEmpty()) "" else " The owner's videos usually show pictures of: ${kinds.joinToString(", ").lowercase()}."
        return """
            You are Edi, a short-video editor. Pick $count moments in this transcript where a stock photo would help the viewer picture what is said.$usual
            For each, give the exact word from the transcript and a simple English photo search of 1 to 3 words.

            Transcript: $transcript

            Reply with JSON only, like [{"word": "coffee", "search": "cup of coffee"}]
        """.trimIndent()
    }

    /** Pairs of (word as written in the transcript, photo search). */
    fun readPhotos(answer: String): List<Pair<String, String>> =
        Regex("\"word\"\\s*:\\s*\"([^\"]{1,40})\"\\s*,\\s*\"search\"\\s*:\\s*\"([^\"]{1,40})\"")
            .findAll(answer)
            .map { it.groupValues[1].trim() to it.groupValues[2].trim() }
            .filter { (w, s) -> w.isNotBlank() && s.split(" ").size <= 4 }
            .toList()

    fun feel(profile: StyleProfile): String =
        """
        Describe this video editing style in one short, friendly sentence of at most 18 words, for the person whose style it is. Facts: ${profile.feel}

        Reply with the sentence only.
        """.trimIndent()

    fun readFeel(answer: String): String? {
        val line = answer.lineSequence().map { it.trim().trim('"') }.firstOrNull { it.isNotEmpty() } ?: return null
        val words = line.split(Regex("\\s+")).size
        return if (words in 4..30 && line.length <= 200) line else null
    }

    fun command(request: String): String =
        """
        You are Edi, the helper inside a video editor app. Turn the user's request into one command.
        Commands: ${EdiCommands.all.joinToString(", ") { it.id }}.
        title needs "value" (the title text, 3 to 8 words). filter needs "value", one of: ${com.dawray.edity.look.ColorGrade.filters.joinToString(", ") { it.id }}.
        transitions may have "value", one of: ${com.dawray.edity.presets.PresetLibrary.transitions.joinToString(", ") { it.id }}. look needs "value", one of: ${com.dawray.edity.presets.PresetLibrary.looks.joinToString(", ") { it.id }}. caption_style needs "value", one of: ${com.dawray.edity.presets.PresetLibrary.captions.joinToString(", ") { it.id }}.
        If nothing fits, use "unknown".

        Request: ${request.take(300)}

        Reply with JSON only, like {"command": "captions_bigger"} or {"command": "title", "value": "My best tip"}
        """.trimIndent()
}
