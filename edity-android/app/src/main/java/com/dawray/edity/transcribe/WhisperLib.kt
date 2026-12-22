package com.dawray.edity.transcribe

/** Thin wrapper over the native whisper.cpp bridge (src/main/cpp/edity_whisper.c). */
object WhisperLib {
    init {
        System.loadLibrary("edity_whisper")
    }

    /** Returns a native pointer, or 0 if the model could not be loaded. */
    external fun initContext(modelPath: String): Long
    external fun freeContext(ptr: Long)

    /** 16 kHz mono samples in, UTF-8 "startMs\tendMs\ttext" lines out (null on failure). */
    external fun transcribe(ptr: Long, audio: FloatArray, threads: Int, beam: Int, prompt: String): ByteArray?
}

/** Loads the model once and transcribes clips with it. Call [close] when done. */
class Transcriber(
    modelPath: String,
    private val beam: Int = 1,
    /** Names and words the owner uses, so the model expects them. */
    names: List<String> = emptyList(),
) : AutoCloseable {
    private val prompt = "Um, so, uh, I mean, like, you know, um, okay." +
        names.map { it.substringAfter('=').trim() }.filter { it.isNotEmpty() }.take(30).let { if (it.isEmpty()) "" else " " + it.joinToString(", ") + "." }
    private val ctx = WhisperLib.initContext(modelPath)

    init {
        check(ctx != 0L) { "My speech model file was broken, so I deleted it. Tap Edit again to download a fresh copy." }
    }

    fun words(src: String, audio: FloatArray): List<com.dawray.edity.plan.Word> {
        // Under a second and the model makes things up.
        if (audio.size < 16_000 / 2) return emptyList()
        // The phone's big cores; more threads than that usually makes whisper slower.
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        val raw = WhisperLib.transcribe(ctx, audio, threads, beam, prompt) ?: error("Speech-to-text failed on this clip.")
        return WordParser.parse(src, raw.toString(Charsets.UTF_8))
    }

    /**
     * Listens again to the parts where there's far more voice than words: a
     * fumbled take the model quietly left out because the line is said again.
     * Without this it stays in the edit with no captions and nobody knows why.
     */
    fun fillGaps(src: String, audio: FloatArray, heard: List<com.dawray.edity.plan.Word>, onPiece: () -> Unit = {}): List<com.dawray.edity.plan.Word> {
        val levels = com.dawray.edity.plan.Speech.levels(audio, 16_000)
        val spans = com.dawray.edity.plan.Speech.spans(levels)
        var words = com.dawray.edity.plan.Speech.align(heard, spans)
        for (region in com.dawray.edity.plan.Relisten.regions(words, spans)) {
            for (piece in com.dawray.edity.plan.Relisten.pieces(region, spans)) {
                onPiece()
                // A little room each side, and a second of quiet at the end so the last word isn't dropped.
                val from = ((piece.start - 0.15).coerceAtLeast(0.0) * 16_000).toInt()
                val to = ((piece.end + 0.15) * 16_000).toInt().coerceAtMost(audio.size)
                val again = runCatching { words(src, audio.copyOfRange(from, to) + FloatArray(16_000)) }.getOrDefault(emptyList())
                    .map { it.copy(t = it.t + from / 16_000.0) }.filter { it.t < piece.end + 0.1 }
                words = com.dawray.edity.plan.Relisten.merge(words, piece, again)
            }
        }
        return words
    }

    override fun close() = WhisperLib.freeContext(ctx)
}
