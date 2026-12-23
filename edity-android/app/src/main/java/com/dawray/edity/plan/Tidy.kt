package com.dawray.edity.plan

/**
 * Small fixes to what speech-to-text wrote, before it becomes captions:
 * years and big numbers as digits ("twenty twenty-seven" becomes "2027"), and
 * words it often spells wrong. The sound is untouched.
 */
object Tidy {
    private val units = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen",
        "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen").withIndex().associate { it.value to it.index }
    private val tens = mapOf("twenty" to 20, "thirty" to 30, "forty" to 40, "fourty" to 40, "fifty" to 50, "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90)

    private val spellings = mapOf(
        "zikr" to "dhikr", "zikir" to "dhikr", "dikr" to "dhikr", "thikr" to "dhikr", "koran" to "Quran", "quran" to "Quran", "qur'an" to "Quran",
        "salaah" to "salah", "salat" to "salah", "inshallah" to "inshallah", "tiktok" to "TikTok", "youtube" to "YouTube", "instagram" to "Instagram",
        "chatgpt" to "ChatGPT", "iphone" to "iPhone", "ai" to "AI", "i" to "I",
    )

    /** [names] are extra words the owner wants spelled their way (from Settings). */
    fun words(words: List<Word>, names: List<String> = emptyList()): List<Word> {
        // "Dawud" fixes capitals; "dawood=Dawud" swaps what it hears for what you mean.
        val own = names.filter { it.isNotBlank() }.associate { n -> CleanCut.normalize(n.substringBefore('=')) to n.substringAfter('=').trim() }
        return numbers(stops(unquote(words))).map { w ->
            val key = CleanCut.normalize(w.text)
            val right = own[key] ?: spellings[key] ?: return@map w
            w.copy(text = swap(w.text, right))
        }
    }

    /**
     * The big speech model sometimes writes everything as "quoted speech". Quote marks
     * look wrong in captions and hide where sentences end, so they go.
     */
    private fun unquote(words: List<Word>): List<Word> = words.mapNotNull { w ->
        val text = w.text.filterNot { it in "\"\u201C\u201D\u201E\u00AB\u00BB\u266A" }.trim()
        if (text.isEmpty()) null else if (text == w.text) w else w.copy(text = text)
    }

    /**
     * Sometimes the model writes no full stops at all. Titles, takes and photos all go
     * by sentence, so a long breath becomes the end of one. Normal punctuation is left alone.
     */
    private fun stops(words: List<Word>): List<Word> {
        if (words.size < 8 || words.count { it.text.last() in ".?!" } * 14 >= words.size) return words
        return words.mapIndexed { i, w ->
            val next = words.getOrNull(i + 1)
            val ends = next == null || next.src != w.src || next.t - w.end >= 0.8
            if (ends && w.text.last().isLetterOrDigit()) w.copy(text = w.text + ".") else w
        }
    }

    /** Puts [word] in place of the letters of [text], keeping its punctuation. */
    private fun swap(text: String, word: String): String {
        val a = text.indexOfFirst { it.isLetterOrDigit() }
        val b = text.indexOfLast { it.isLetterOrDigit() }
        return if (a < 0) text else text.substring(0, a) + word + text.substring(b + 1)
    }

    /** One spoken number under a hundred: "twenty", "twenty-seven", "seven". Null if [token] isn't one. */
    private fun small(token: String): Int? {
        units[token]?.let { return it }
        tens[token]?.let { return it }
        val parts = token.split('-')
        if (parts.size == 2) {
            val a = tens[parts[0]] ?: return null
            val b = units[parts[1]]?.takeIf { it in 1..9 } ?: return null
            return a + b
        }
        return null
    }

    private fun token(w: Word) = w.text.lowercase().trim { !it.isLetterOrDigit() }

    /**
     * Joins runs of number words into digits when the number is 20 or more, or
     * a year. "three", "five times" and "one" stay as words.
     */
    fun numbers(words: List<Word>): List<Word> {
        val out = mutableListOf<Word>()
        var i = 0
        while (i < words.size) {
            // Collect numbers said right after each other, stopping at punctuation or a cut.
            val run = mutableListOf<Int>()
            var j = i
            while (j < words.size && run.size < 4 && words[j].src == words[i].src && words[j].cut == words[i].cut) {
                val n = small(token(words[j])) ?: break
                run += n
                j++
                if (words[j - 1].text.last() in ".,?!") break
            }
            // "twenty seven" is one number in two words.
            val parts = mutableListOf<Int>()
            var k = 0
            while (k < run.size) {
                if (run[k] in 20..90 && run[k] % 10 == 0 && k + 1 < run.size && run[k + 1] in 1..9) { parts += run[k] + run[k + 1]; k += 2 } else { parts += run[k]; k++ }
            }
            val value: Int? = when {
                parts.size == 2 && parts[0] in 18..20 && parts[1] in 10..99 -> parts[0] * 100 + parts[1]
                parts.size == 1 && parts[0] >= 20 -> parts[0]
                else -> null
            }
            if (value == null) { out += words[i]; i++; continue }
            val first = words[i]
            val last = words[j - 1]
            val head = first.text.takeWhile { !it.isLetterOrDigit() }
            val tail = last.text.takeLastWhile { !it.isLetterOrDigit() }
            out += first.copy(text = "$head$value$tail", d = Math.round((last.end - first.t) * 1000) / 1000.0, emphasis = words.subList(i, j).any { it.emphasis })
            i = j
        }
        return out
    }
}
