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
