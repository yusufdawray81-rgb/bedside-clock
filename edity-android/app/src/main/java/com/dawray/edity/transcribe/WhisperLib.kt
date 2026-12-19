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
    external fun transcribe(ptr: Long, audio: FloatArray, threads: Int, beam: Int): ByteArray?
}

/** Loads the model once and transcribes clips with it. Call [close] when done. */
class Transcriber(modelPath: String, private val beam: Int = 1) : AutoCloseable {
    private val ctx = WhisperLib.initContext(modelPath)

    init {
        check(ctx != 0L) { "My speech model file was broken, so I deleted it. Tap Edit again to download a fresh copy." }
    }

    fun words(src: String, audio: FloatArray): List<com.dawray.edity.plan.Word> {
        if (audio.isEmpty()) return emptyList()
        // The phone's big cores; more threads than that usually makes whisper slower.
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        val raw = WhisperLib.transcribe(ctx, audio, threads, beam) ?: error("Speech-to-text failed on this clip.")
        return WordParser.parse(src, raw.toString(Charsets.UTF_8))
    }

    override fun close() = WhisperLib.freeContext(ctx)
}
