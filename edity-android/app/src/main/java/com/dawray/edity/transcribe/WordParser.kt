package com.dawray.edity.transcribe

import com.dawray.edity.plan.Word

/**
 * Reads the bridge's output, one word per line: "startMs<TAB>endMs<TAB>text".
 * whisper.cpp sometimes splits a word into pieces with no leading space
 * ("don" + "'t"); those are glued back onto the previous word.
 */
object WordParser {
    fun parse(src: String, raw: String): List<Word> {
        val words = mutableListOf<Word>()
        for (line in raw.lineSequence()) {
            val parts = line.split('\t', limit = 3)
            if (parts.size < 3) continue
            val t0 = parts[0].toLongOrNull() ?: continue
            val t1 = parts[1].toLongOrNull() ?: continue
            val piece = parts[2]
            val text = piece.trim()
            // Skip empty pieces and bracketed tags like "[BLANK_AUDIO]" or "(music)".
            if (text.isEmpty() || (text.startsWith("[") && text.endsWith("]")) || (text.startsWith("(") && text.endsWith(")"))) continue
            val start = t0 / 1000.0
            val end = maxOf(t1, t0) / 1000.0
            val prev = words.lastOrNull()
            if (prev != null && !piece.startsWith(" ") && !piece.first().isWhitespace()) {
                words[words.size - 1] = prev.copy(text = prev.text + text, d = maxOf(prev.d, end - prev.t))
            } else {
                words += Word(src = src, t = start, d = end - start, text = text)
            }
        }
        return words
    }
}
