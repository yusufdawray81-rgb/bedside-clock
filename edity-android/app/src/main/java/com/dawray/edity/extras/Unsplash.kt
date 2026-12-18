package com.dawray.edity.extras

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Unsplash API (free access key). Follows Unsplash's rules: hotlinked sizes, download tracking, credit. */
class Unsplash(private val accessKey: String) {
    data class Photo(val rawUrl: String, val downloadLocation: String, val author: String, val authorUrl: String)

    fun search(query: String, orientation: String): Photo? {
        val q = URLEncoder.encode(query, "UTF-8")
        val body = get("https://api.unsplash.com/search/photos?query=$q&per_page=1&orientation=$orientation&content_filter=high")
        val first = Json.parseToJsonElement(body).jsonObject["results"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
        val user = first["user"]!!.jsonObject
        return Photo(
            rawUrl = first["urls"]!!.jsonObject["raw"]!!.jsonPrimitive.content,
            downloadLocation = first["links"]!!.jsonObject["download_location"]!!.jsonPrimitive.content,
            author = user["name"]?.jsonPrimitive?.content.orEmpty(),
            authorUrl = user["links"]?.jsonObject?.get("html")?.jsonPrimitive?.content.orEmpty() + "?utm_source=edity&utm_medium=referral",
        )
    }

    /** Downloads the photo cropped to exactly [w] x [h] pixels (Unsplash's image service does the crop). */
    fun download(photo: Photo, w: Int, h: Int, to: File): String {
        val sep = if ('?' in photo.rawUrl) "&" else "?"
        val url = "${photo.rawUrl}${sep}w=$w&h=$h&fit=crop&crop=entropy&fm=jpg&q=82"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 15_000; readTimeout = 30_000 }
        try {
            if (conn.responseCode !in 200..299) throw IOException("Photo download failed (${conn.responseCode}).")
            conn.inputStream.use { input -> to.outputStream().use { input.copyTo(it) } }
        } finally {
            conn.disconnect()
        }
        // Unsplash asks apps to report each download.
        runCatching { get(photo.downloadLocation) }
        return url
    }

    private fun get(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Authorization", "Client-ID $accessKey")
            setRequestProperty("Accept-Version", "v1")
        }
        try {
            if (conn.responseCode !in 200..299) throw IOException("Unsplash error ${conn.responseCode}")
            return conn.inputStream.bufferedReader().readText()
        } finally {
            conn.disconnect()
        }
    }
}
