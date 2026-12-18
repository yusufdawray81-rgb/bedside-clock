package com.dawray.edity.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Gemini API, free tier, JSON output mode. Only text goes up (the transcript),
 * never video. Retries with backoff when rate-limited.
 */
class Gemini(private val apiKey: String) {
    class RateLimited : IOException("Gemini's free tier is busy right now.")

    /** Asks for a short hook title. Returns the raw title text. */
    fun hookTitle(transcript: String): String {
        val prompt = """
            You write hook titles for short talking-to-camera videos (TikTok, Instagram Reels).
            Write ONE punchy title of 3 to 8 words that makes people stop scrolling.
            It must be true to what is said. Same language as the transcript. No hashtags, no emojis, no quotes.

            Transcript:
            ${transcript.take(6000)}
        """.trimIndent()
        val schema = buildJsonObject {
            put("type", "OBJECT")
            putJsonObject("properties") { putJsonObject("hook") { put("type", "STRING") } }
            putJsonArray("required") { add(kotlinx.serialization.json.JsonPrimitive("hook")) }
        }
        val json = generate(prompt, schema)
        return json["hook"]?.jsonPrimitive?.content ?: throw IOException("Gemini returned no hook.")
    }

    /**
     * Picks words that would look good with a stock photo. [words] are the kept
     * words in order; returns (word index, short Unsplash search) pairs.
     */
    fun photoKeywords(words: List<String>, count: Int): List<Pair<Int, String>> {
        val numbered = words.withIndex().joinToString(" ") { (i, w) -> "[$i]$w" }.take(12000)
        val prompt = """
            A short talking-to-camera video will show stock photos that pop in exactly on certain words.
            Pick up to $count words, spread across the video, that are concrete things a photo can show
            (objects, places, food, animals, activities). Skip the first few seconds. For each, give the
            word's [index] and a 1 to 3 word English search for Unsplash.

            Words (each prefixed with its [index]):
            $numbered
        """.trimIndent()
        val schema = buildJsonObject {
            put("type", "OBJECT")
            putJsonObject("properties") {
                putJsonObject("photos") {
                    put("type", "ARRAY")
                    putJsonObject("items") {
                        put("type", "OBJECT")
                        putJsonObject("properties") {
                            putJsonObject("index") { put("type", "INTEGER") }
                            putJsonObject("query") { put("type", "STRING") }
                        }
                        putJsonArray("required") { add(kotlinx.serialization.json.JsonPrimitive("index")); add(kotlinx.serialization.json.JsonPrimitive("query")) }
                    }
                }
            }
            putJsonArray("required") { add(kotlinx.serialization.json.JsonPrimitive("photos")) }
        }
        val json = generate(prompt, schema)
        return json["photos"]?.jsonArray.orEmpty().mapNotNull { e ->
            val o = e.jsonObject
            val i = o["index"]?.jsonPrimitive?.content?.toIntOrNull() ?: return@mapNotNull null
            val q = o["query"]?.jsonPrimitive?.content?.trim().orEmpty()
            if (i in words.indices && q.isNotEmpty()) i to q.take(40) else null
        }
    }

    private fun generate(prompt: String, schema: JsonObject): JsonObject {
        val body = buildJsonObject {
            put("contents", buildJsonArray {
                add(buildJsonObject { put("parts", buildJsonArray { add(buildJsonObject { put("text", prompt) }) }) })
            })
            putJsonObject("generationConfig") {
                put("responseMimeType", "application/json")
                put("responseSchema", schema)
                put("temperature", 0.8)
            }
        }.toString()

        var delayMs = 2_000L
        repeat(4) { attempt ->
            val conn = (URL("$BASE/$MODEL:generateContent").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 60_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("x-goog-api-key", apiKey)
            }
            try {
                conn.outputStream.use { it.write(body.toByteArray()) }
                val code = conn.responseCode
                if (code == 429 || code == 503) {
                    if (attempt == 3) throw RateLimited()
                    Thread.sleep(delayMs)
                    delayMs *= 2
                    return@repeat
                }
                if (code !in 200..299) {
                    val err = conn.errorStream?.bufferedReader()?.readText().orEmpty()
                    throw IOException("Gemini error $code ${err.take(200)}")
                }
                val text = conn.inputStream.bufferedReader().readText()
                val root = Json.parseToJsonElement(text).jsonObject
                val answer = root["candidates"]!!.jsonArray[0].jsonObject["content"]!!.jsonObject["parts"]!!
                    .jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
                return Json.parseToJsonElement(answer).jsonObject
            } finally {
                conn.disconnect()
            }
        }
        throw RateLimited()
    }

    private companion object {
        const val BASE = "https://generativelanguage.googleapis.com/v1beta/models"
        /** Google's alias for the current Flash model (PRD: "current Flash model"). */
        const val MODEL = "gemini-flash-latest"
    }
}
