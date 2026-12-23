package com.dawray.edity.extras

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Free stock photos with no account and no key: Openverse (WordPress's open
 * library of Creative Commons pictures) first, and Wikimedia Commons when
 * Openverse has nothing or has had enough of us for the day. Only pictures
 * that are free to use in your own videos are kept: public domain / CC0 and
 * CC BY (credit the author). Share-alike and non-commercial licences are skipped.
 * Only the search words are sent; nothing about you or your video.
 */
class StockPhotos(
    /** Where search answers are kept for a month, so the same topic doesn't use up the day's searches. */
    private val cache: File? = null,
) {
    data class Photo(
        val id: String,
        /** The full picture. */
        val url: String,
        /** A small preview for the search grid. */
        val thumbUrl: String,
        val author: String,
        /** "Public domain", "CC0" or "CC BY 4.0". */
        val license: String,
        /** Where the picture lives online (its page, with the licence). */
        val pageUrl: String,
        /** Width / height. */
        val aspect: Double,
        /** "Openverse" or "Wikimedia Commons". */
        val source: String,
        /** What its author calls it, and the words it's filed under. */
        val title: String = "",
        val tags: String = "",
        val width: Int = 0,
    ) {
        val needsCredit: Boolean get() = license.startsWith("CC BY")

        /** What goes on the layer, and what to paste in your caption for CC BY pictures. */
        val credit: String
            get() = if (needsCredit) "Photo by ${author.ifBlank { "unknown" }}, $license, via $source"
            else "Photo by ${tidy(author).ifBlank { source }}, $license"

        /** "Photo by Jo Bell jobell_22 on Unsplash" is Jo Bell. Only for photos that ask for no credit: the rest keep the name as given. */
        private fun tidy(name: String): String {
            val words = name.removePrefix("Photo by ").removeSuffix(" on Unsplash").trim().split(Regex("\\s+")).filterNot { it.startsWith("(@") }
            val handle = words.last()
            return (if (words.size >= 3 && (handle.first().isLowerCase() || handle.any { it.isDigit() || it == '_' })) words.dropLast(1) else words).joinToString(" ")
        }
    }

    /**
     * Photos an edit may use without anyone looking first: only from collections
     * put together by photographers (StockSnap, and Unsplash's gift to Wikimedia).
     * Anyone can upload to the rest, and what comes back for a plain word can be shocking.
     */
    fun trusted(query: String, count: Int, orientation: String? = null): List<Photo> {
        if (PhotoTopics.isFaith(query)) return emptyList()
        val first = runCatching { openverse(query, orientation, "&source=stocksnap") }
        val second = runCatching { commons("$query hastemplate:Unsplash", 30) }
        if (first.isFailure && second.isFailure) throw IOException("Couldn't reach the photo libraries.", second.exceptionOrNull())
        val found = (first.getOrDefault(emptyList()) + sortByShape(second.getOrDefault(emptyList()), orientation)).filter { suits(it, query) > 0 }
        return rank(found, query).distinctBy { it.url }.take(count)
    }

    /** Up to [count] free photos for [query]; [orientation] is "landscape", "portrait", "squarish" or null. */
    fun searchMany(query: String, count: Int, orientation: String? = null): List<Photo> {
        // Faith: Wikimedia only. Openverse's answers for these words include hateful ones.
        if (PhotoTopics.isFaith(query)) return sortByShape(rank(commons(query, 30).filter { suits(it, query) > 0 }, query), orientation).take(count)
        val first = runCatching { openverse(query, orientation) }
        val fromOpenverse = first.getOrDefault(emptyList()).filter { suits(it, query) > 0 }
        if (fromOpenverse.size >= count) return rank(fromOpenverse, query).take(count)
        val second = runCatching { commons(query, count * 3) }
        // Neither library could be reached: that's a different story from "nothing found".
        if (first.isFailure && second.isFailure) throw IOException("Couldn't reach the photo libraries.", second.exceptionOrNull())
        val more = sortByShape(rank(second.getOrDefault(emptyList()), query), orientation)
        return (rank(fromOpenverse, query) + more).distinctBy { it.url }.take(count)
    }

    private fun openverse(query: String, orientation: String?, only: String = ""): List<Photo> {
        val q = URLEncoder.encode(query, "UTF-8")
        val shape = when (orientation) {
            "landscape" -> "&aspect_ratio=wide"
            "portrait" -> "&aspect_ratio=tall"
            "squarish" -> "&aspect_ratio=square"
            else -> ""
        }
        val body = get("https://api.openverse.org/v1/images/?q=$q&license=cc0,pdm,by&category=photograph&mature=false&page_size=20$shape$only")
        return parseOpenverse(body)
    }

    private fun commons(query: String, limit: Int): List<Photo> {
        val q = URLEncoder.encode("$query filetype:bitmap", "UTF-8")
        val body = get(
            "https://commons.wikimedia.org/w/api.php?action=query&format=json&formatversion=2" +
                "&generator=search&gsrnamespace=6&gsrsearch=$q&gsrlimit=${limit.coerceIn(5, 30)}" +
                "&prop=imageinfo&iiprop=url%7Csize%7Cextmetadata&iiurlwidth=1280" +
                "&iiextmetadatafilter=Artist%7CLicenseShortName",
        )
        return parseCommons(body)
    }

    /** Saves a small preview of [photo] for the search grid. */
    fun thumb(photo: Photo, to: File) {
        if (to.isFile) return
        val tmp = File(to.path + ".part")
        fetch(photo.thumbUrl, tmp, 5L * 1024 * 1024)
        tmp.renameTo(to)
    }

    /**
     * Downloads the photo and crops it to exactly [w] x [h] pixels (centre crop),
     * saved as a JPEG. Returns the picture's page, kept with the credit.
     */
    fun download(photo: Photo, w: Int, h: Int, to: File): String {
        val raw = File(to.path + ".download")
        try {
            fetch(photo.url, raw, 40L * 1024 * 1024)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(raw.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("That picture couldn't be opened.")
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= w && bounds.outHeight / (sample * 2) >= h) sample *= 2
            val src = BitmapFactory.decodeFile(raw.path, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: throw IOException("That picture couldn't be opened.")
            val scale = maxOf(w.toFloat() / src.width, h.toFloat() / src.height)
            val cw = (w / scale).toInt().coerceIn(1, src.width)
            val ch = (h / scale).toInt().coerceIn(1, src.height)
            val crop = Bitmap.createBitmap(src, (src.width - cw) / 2, (src.height - ch) / 2, cw, ch)
            val out = Bitmap.createScaledBitmap(crop, w.coerceAtLeast(1), h.coerceAtLeast(1), true)
            to.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        } finally {
            raw.delete()
        }
        return photo.pageUrl
    }

    private fun fetch(url: String, to: File, maxBytes: Long) {
        val conn = open(url)
        try {
            if (conn.responseCode !in 200..299) throw IOException("Photo download failed (${conn.responseCode}).")
            conn.inputStream.use { input ->
                to.outputStream().use { output ->
                    val buf = ByteArray(1 shl 16)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > maxBytes) throw IOException("That picture is too big.")
                        output.write(buf, 0, n)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun get(url: String): String {
        val kept = cache?.let { File(it, "search-${Integer.toHexString(url.hashCode())}.json") }
        if (kept != null && kept.isFile && System.currentTimeMillis() - kept.lastModified() < 30L * 24 * 3600 * 1000) return kept.readText()
        // Wikimedia says "too busy" inside an ordinary answer. That isn't "nothing found", so ask again and never keep it.
        var body = online(url)
        for (wait in listOf(1500L, 4000L)) {
            if (!busy(body)) break
            Thread.sleep(wait)
            body = online(url)
        }
        if (busy(body)) throw IOException("The photo library is busy.")
        return body.also { runCatching { cache?.mkdirs(); kept?.writeText(body) } }
    }

    private fun online(url: String): String {
        val conn = open(url)
        try {
            if (conn.responseCode !in 200..299) throw IOException("Photo search error ${conn.responseCode}")
            return conn.inputStream.bufferedReader().readText()
        } finally {
            conn.disconnect()
        }
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            // Both libraries ask apps to say who they are. No personal details.
            setRequestProperty("User-Agent", USER_AGENT)
        }

    companion object {
        fun busy(body: String): Boolean = body.trimStart().startsWith("{\"error\"") || Regex("^\\{[^\\[]{0,200}\"error\":\\{\"code\"").containsMatchIn(body)

        const val USER_AGENT = "EdityVideoEditor/1.0 (Android)"

        /** Words in a title that mean it isn't a photo you'd want in a video. */
        private val notPhotos = Regex("\\b(logo|map|diagram|chart|graph|drawing|illustration|poster|engraving|stamp|scan|screenshot|icon|clipart|vector|painting|museum|book cover|advert|advertisement|postcard|plate|fig|figure)\\b")

        /**
         * How well a photo fits what was searched: the words in its title count most,
         * then its tags; sharp pictures from photographers' libraries get a little extra.
         * 0 or less means nothing about it says it shows [query].
         */
        fun suits(p: Photo, query: String): Double {
            val words = query.lowercase().split(" ").filter { it.length > 2 }.map { it.removeSuffix("s") }
            if (words.isEmpty()) return 1.0
            val title = p.title.lowercase()
            val tags = p.tags.lowercase()
            var score = words.sumOf { w -> (if (w in title) 2.0 else 0.0) + (if (w in tags) 1.5 else 0.0) } / words.size
            if (p.title.isBlank() && p.tags.isBlank()) score = 0.5
            if (score <= 0) return 0.0
            if (notPhotos.containsMatchIn(title) && !notPhotos.containsMatchIn(query.lowercase())) score -= 2.5
            if (p.width in 1..700) score -= 0.7 else if (p.width >= 1000) score += 0.2
            if ("stocksnap" in p.pageUrl || "rawpixel" in p.pageUrl) score += 0.8
            return score
        }

        /** Best fit first; equally good ones keep the library's order. */
        fun rank(list: List<Photo>, query: String): List<Photo> = list.sortedByDescending { Math.round(suits(it, query) * 2) }

        /** Pictures shaped like the box first. */
        fun sortByShape(list: List<Photo>, orientation: String?): List<Photo> = when (orientation) {
            "landscape" -> list.sortedByDescending { it.aspect >= 1.2 }
            "portrait" -> list.sortedByDescending { it.aspect <= 0.83 }
            "squarish" -> list.sortedByDescending { it.aspect in 0.75..1.33 }
            else -> list
        }

        /** "cc0" / "pdm" / "by" + version into a readable licence; null for anything not free to reuse. */
        fun openverseLicense(code: String, version: String?): String? = when (code.lowercase()) {
            "cc0" -> "CC0"
            "pdm" -> "Public domain"
            "by" -> "CC BY" + (version?.takeIf { it.isNotBlank() }?.let { " $it" } ?: "")
            else -> null
        }

        /**
         * Commons licence names that are free to reuse in a video: public domain,
         * CC0 and CC BY. Share-alike (CC BY-SA), non-commercial and anything
         * unclear are skipped. Returns the tidy name or null.
         */
        fun commonsLicense(name: String): String? {
            val n = name.trim()
            val lower = n.lowercase()
            return when {
                lower.startsWith("cc0") -> "CC0"
                lower.startsWith("public domain") || lower == "pd" || lower.startsWith("pd-") -> "Public domain"
                Regex("^cc[ -]by[ -]?(\\d(\\.\\d)?)?$").matches(lower) ->
                    "CC BY" + (Regex("\\d(\\.\\d)?").find(lower)?.value?.let { " $it" } ?: "")
                else -> null
            }
        }

        fun parseOpenverse(body: String): List<Photo> {
            val results = Json.parseToJsonElement(body).jsonObject["results"]?.jsonArray ?: return emptyList()
            return results.mapNotNull { el ->
                runCatching {
                    val p = el.jsonObject
                    val license = openverseLicense(p.str("license") ?: return@runCatching null, p.str("license_version"))
                        ?: return@runCatching null
                    val url = p.str("url")?.takeIf { it.startsWith("https://") } ?: return@runCatching null
                    val w = p.str("width")?.toDoubleOrNull()
                    val h = p.str("height")?.toDoubleOrNull()
                    Photo(
                        id = p.str("id").orEmpty().ifBlank { url.hashCode().toString() },
                        url = url,
                        thumbUrl = p.str("thumbnail")?.takeIf { it.startsWith("https://") } ?: url,
                        author = p.str("creator").orEmpty().trim(),
                        license = license,
                        pageUrl = p.str("foreign_landing_url") ?: url,
                        aspect = if (w != null && h != null && h > 0) w / h else 1.0,
                        source = "Openverse",
                        title = p.str("title").orEmpty(),
                        tags = runCatching { p["tags"]!!.jsonArray.joinToString(" ") { it.jsonObject.str("name").orEmpty() } }.getOrDefault(""),
                        width = w?.toInt() ?: 0,
                    )
                }.getOrNull()
            }
        }

        fun parseCommons(body: String): List<Photo> {
            val pages = Json.parseToJsonElement(body).jsonObject["query"]?.jsonObject?.get("pages")?.jsonArray ?: return emptyList()
            return pages.map { it.jsonObject }
                .sortedBy { it.str("index")?.toIntOrNull() ?: Int.MAX_VALUE }
                .mapNotNull { p ->
                    runCatching {
                        val info = p["imageinfo"]?.jsonArray?.firstOrNull()?.jsonObject ?: return@runCatching null
                        val meta = info["extmetadata"]?.jsonObject
                        fun metaValue(key: String) = meta?.get(key)?.jsonObject?.str("value")
                        val license = commonsLicense(metaValue("LicenseShortName") ?: return@runCatching null) ?: return@runCatching null
                        val full = info.str("thumburl") ?: info.str("url") ?: return@runCatching null
                        val w = info.str("thumbwidth")?.toDoubleOrNull() ?: info.str("width")?.toDoubleOrNull()
                        val h = info.str("thumbheight")?.toDoubleOrNull() ?: info.str("height")?.toDoubleOrNull()
                        Photo(
                            id = "wm" + (p.str("pageid") ?: full.hashCode().toString()),
                            url = full,
                            thumbUrl = full.replace(Regex("/\\d+px-"), "/330px-"),
                            author = stripHtml(metaValue("Artist").orEmpty()),
                            license = license,
                            pageUrl = info.str("descriptionurl") ?: full,
                            aspect = if (w != null && h != null && h > 0) w / h else 1.0,
                            source = "Wikimedia Commons",
                            title = p.str("title").orEmpty().removePrefix("File:").substringBeforeLast('.').replace('_', ' '),
                            width = info.str("width")?.toIntOrNull() ?: w?.toInt() ?: 0,
                        )
                    }.getOrNull()
                }
        }

        /** Commons gives the author as HTML ("<a href=...>Name</a>"). */
        fun stripHtml(s: String): String =
            s.replace(Regex("<[^>]*>"), "").replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
                .replace(Regex("\\s+"), " ").trim().take(80)

        private fun JsonObject.str(key: String): String? =
            (this[key] as? JsonElement)?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }?.takeIf { it != "null" }
    }
}
