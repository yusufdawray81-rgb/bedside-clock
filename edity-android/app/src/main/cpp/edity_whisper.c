// Edity's bridge to whisper.cpp: load a model, transcribe 16 kHz mono audio,
// and return UTF-8 bytes with one line per word: "startMs<TAB>endMs<TAB>text".
#include <jni.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "whisper.h"

// How far the clip being heard is (0 to 100), and whether to give up on it. One clip is heard at a time.
static volatile int heard_so_far = 0;
static volatile int stop_now = 0;

static void on_progress(struct whisper_context *ctx, struct whisper_state *state, int progress, void *data) {
    heard_so_far = progress;
}

static bool on_abort(void *data) { return stop_now != 0; }

JNIEXPORT jint JNICALL
Java_com_dawray_edity_transcribe_WhisperLib_progress(JNIEnv *env, jobject thiz) { return heard_so_far; }

JNIEXPORT void JNICALL
Java_com_dawray_edity_transcribe_WhisperLib_stop(JNIEnv *env, jobject thiz, jboolean now) { stop_now = now ? 1 : 0; }

JNIEXPORT jstring JNICALL
Java_com_dawray_edity_transcribe_WhisperLib_language(JNIEnv *env, jobject thiz, jlong ptr) {
    const char *lang = ptr == 0 ? NULL : whisper_lang_str(whisper_full_lang_id((struct whisper_context *)(intptr_t)ptr));
    return (*env)->NewStringUTF(env, lang == NULL ? "auto" : lang);
}

JNIEXPORT jlong JNICALL
Java_com_dawray_edity_transcribe_WhisperLib_initContext(JNIEnv *env, jobject thiz, jstring modelPath) {
    const char *path = (*env)->GetStringUTFChars(env, modelPath, NULL);
    struct whisper_context_params cparams = whisper_context_default_params();
    cparams.use_gpu = false;
    struct whisper_context *ctx = whisper_init_from_file_with_params(path, cparams);
    (*env)->ReleaseStringUTFChars(env, modelPath, path);
    return (jlong)(intptr_t)ctx;
}

JNIEXPORT void JNICALL
Java_com_dawray_edity_transcribe_WhisperLib_freeContext(JNIEnv *env, jobject thiz, jlong ptr) {
    if (ptr != 0) whisper_free((struct whisper_context *)(intptr_t)ptr);
}

JNIEXPORT jbyteArray JNICALL
Java_com_dawray_edity_transcribe_WhisperLib_transcribe(
        JNIEnv *env, jobject thiz, jlong ptr, jfloatArray audio, jint threads, jint beam, jstring prompt, jstring language) {
    struct whisper_context *ctx = (struct whisper_context *)(intptr_t)ptr;
    if (ctx == NULL) return NULL;

    // Beam search tries several readings and keeps the most likely: fewer wrong words.
    struct whisper_full_params p = whisper_full_default_params(beam > 1 ? WHISPER_SAMPLING_BEAM_SEARCH : WHISPER_SAMPLING_GREEDY);
    if (beam > 1) p.beam_search.beam_size = beam;
    p.n_threads = threads;
    const char *lang = (*env)->GetStringUTFChars(env, language, NULL);
    p.language = lang;
    p.progress_callback = on_progress;
    p.abort_callback = on_abort;
    heard_so_far = 0;
    p.translate = false;
    p.print_progress = false;
    p.print_realtime = false;
    p.print_special = false;
    p.print_timestamps = false;
    p.no_context = true;
    // One segment per word, with word-level timestamps.
    p.token_timestamps = true;
    p.max_len = 1;
    p.split_on_word = true;
    // Keep "um" and "uh" so Edity can find and cut them.
    p.suppress_nst = false;
    // Whisper tends to tidy fillers away; a filler-heavy prompt makes it write them down.
    // The caller adds names and words the owner uses, so they're spelled right.
    const char *hint = (*env)->GetStringUTFChars(env, prompt, NULL);
    p.initial_prompt = hint;
    // Remind it in every 30 s window, not only the first, or later "um"s are tidied away again.
    p.carry_initial_prompt = true;

    jsize n = (*env)->GetArrayLength(env, audio);
    jfloat *samples = (*env)->GetFloatArrayElements(env, audio, NULL);
    int rc = whisper_full(ctx, p, samples, n);
    (*env)->ReleaseStringUTFChars(env, prompt, hint);
    (*env)->ReleaseStringUTFChars(env, language, lang);
    (*env)->ReleaseFloatArrayElements(env, audio, samples, JNI_ABORT);
    if (rc != 0) return NULL;

    int segments = whisper_full_n_segments(ctx);
    size_t cap = 4096, len = 0;
    char *out = malloc(cap);
    if (out == NULL) return NULL;
    out[0] = '\0';
    for (int i = 0; i < segments; i++) {
        const char *text = whisper_full_get_segment_text(ctx, i);
        // whisper times are in 10 ms units.
        long long t0 = (long long)whisper_full_get_segment_t0(ctx, i) * 10;
        long long t1 = (long long)whisper_full_get_segment_t1(ctx, i) * 10;
        size_t need = strlen(text) + 64;
        if (len + need >= cap) {
            while (len + need >= cap) cap *= 2;
            char *bigger = realloc(out, cap);
            if (bigger == NULL) { free(out); return NULL; }
            out = bigger;
        }
        // Tabs and newlines inside the text would break the format.
        char *line = out + len;
        int w = snprintf(line, cap - len, "%lld\t%lld\t", t0, t1);
        len += (size_t)w;
        for (const char *c = text; *c; c++) out[len++] = (*c == '\t' || *c == '\n') ? ' ' : *c;
        out[len++] = '\n';
        out[len] = '\0';
    }
    // Bytes, not a jstring: a word cut mid-character is not valid modified UTF-8.
    jbyteArray result = (*env)->NewByteArray(env, (jsize)len);
    if (result != NULL) (*env)->SetByteArrayRegion(env, result, 0, (jsize)len, (const jbyte *)out);
    free(out);
    return result;
}
