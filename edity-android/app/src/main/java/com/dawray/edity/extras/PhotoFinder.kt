package com.dawray.edity.extras

import android.content.Context
import com.dawray.edity.edit.NewPhoto
import com.dawray.edity.render.FaceFinder
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Web photos picked by hand for the things people talk about most, so an edit
 * starts from good ones. Only their addresses, authors and licences are in the
 * app (assets/photos.json); the pictures come from the web when they're used.
 */
class PhotoIndex(json: String) {
    @Serializable
    private data class Entry(val u: String, val p: String, val a: String = "", val l: String, val t: String = "", val r: Double = 1.0, val s: String? = null)

    private val topics: Map<String, List<StockPhotos.Photo>> =
        Json { ignoreUnknownKeys = true }.decodeFromString<Map<String, List<Entry>>>(json).mapValues { (_, list) ->
            list.map { e ->
                StockPhotos.Photo(id = "pick" + Integer.toHexString(e.u.hashCode()), url = e.u, thumbUrl = e.s ?: e.u, author = e.a, license = e.l, pageUrl = e.p, aspect = e.r, source = if ("wikimedia" in e.p) "Wikimedia Commons" else "Openverse", title = e.t)
            }
        }

    val ids: Set<String> get() = topics.keys

    fun of(topic: String): List<StockPhotos.Photo> = topics[topic].orEmpty()

    /** Picked photos for something typed in a search, best match first. */
    fun search(query: String): List<StockPhotos.Photo> {
        val words = query.lowercase().split(" ").filter { it.isNotBlank() }
        val matching = PhotoTopics.all.filter { t -> words.any { it in t.words || it.removeSuffix("s") in t.words } || query.lowercase() in t.queries }
        return matching.sortedByDescending { it.rank }.flatMap { of(it.id) }.distinctBy { it.url }
    }

    companion object {
        @Volatile private var loaded: PhotoIndex? = null

        fun get(context: Context): PhotoIndex = loaded ?: PhotoIndex(
            runCatching { context.assets.open("photos.json").bufferedReader().use { it.readText() } }.getOrDefault("{}"),
        ).also { loaded = it }
    }
}

/** Finds and downloads the web photos for an edit: hand-picked ones first, then a live search. */
class PhotoFinder(private val context: Context) {
    private val api = StockPhotos(File(context.cacheDir, "photo-search"))
    private val index = PhotoIndex.get(context)
    private val seen = context.getSharedPreferences("photos", Context.MODE_PRIVATE)

    /**
     * Photos for each group in [wanted], cropped to [w] x [h] and saved in [dir].
     * Groups are fetched side by side. One without good photos is left out;
     * if nothing could be reached at all, this throws.
     */
    fun fetch(wanted: List<ClusterPlan>, dir: File, w: Int, h: Int, seed: Long, avoid: Set<String> = emptySet(), report: (Float, String) -> Unit): List<FetchedCluster> {
        if (wanted.isEmpty()) return emptyList()
        // Photos from your last few videos wait their turn, so videos don't all look alike.
        val recent = seen.getString("recent", "").orEmpty().split("\n").filter { it.isNotBlank() }
        val used = avoid.toMutableSet()
        val done = AtomicInteger()
        val number = AtomicInteger()
        val offline = AtomicInteger()
        val pool = Executors.newFixedThreadPool(5)
        try {
            val jobs = wanted.mapIndexed { i, c ->
                pool.submit(Callable {
                    val rnd = kotlin.random.Random(seed + i)
                    val picked = index.of(c.topic).shuffled(rnd).sortedBy { it.pageUrl in recent }
                    var searched = false
                    val queue = ArrayDeque(picked.map { it to c.queries.first() })
                    val got = mutableListOf<FetchedPhoto>()
                    while (got.size < c.at.size) {
                        val next = synchronized(used) {
                            generateSequence { queue.removeFirstOrNull() }.firstOrNull { used.add(it.first.pageUrl) }
                        }
                        if (next == null) {
                            if (searched) break
                            searched = true
                            if (c.sacred) break
                            for (q in c.queries) {
                                runCatching { api.trusted(q, 12, "portrait") }
                                    .onSuccess { found -> (found.take(8).shuffled(rnd) + found.drop(8)).forEach { queue += it to q } }
                                    .onFailure { offline.incrementAndGet() }
                            }
                            continue
                        }
                        val (photo, query) = next
                        val file = "web-$seed-${number.incrementAndGet()}.jpg"
                        val url = runCatching { api.download(photo, w, h, File(dir, file)) }.getOrNull() ?: continue
                        // Prayer and faith: rooms, rugs and books, never people's faces.
                        if (c.sacred && FaceFinder.hasFace(File(dir, file))) {
                            File(dir, file).delete()
                            continue
                        }
                        got += FetchedPhoto(PhotoPick(c.word, query), url, file, photo.credit, photo.pageUrl)
                    }
                    report(done.incrementAndGet().toFloat() / wanted.size, "Finding photos of \u201C${c.queries.first()}\u201D…")
                    if (got.isEmpty()) null else FetchedCluster(c, got)
                })
            }
            val out = jobs.mapNotNull { it.get() }
            if (out.isEmpty() && offline.get() > 0) throw java.io.IOException(OFFLINE)
            remember(out.flatMap { g -> g.photos.map { it.creditUrl } })
            return out
        } finally {
            pool.shutdownNow()
        }
    }

    /** One photo for a moment in an edit: a hand-picked one, or one from the collections that are safe to use unseen. */
    fun one(query: String, orientation: String?, avoid: Set<String>): StockPhotos.Photo? {
        val recent = seen.getString("recent", "").orEmpty().split("\n")
        val picked = index.search(query).filter { it.pageUrl !in avoid }.sortedBy { it.pageUrl in recent }
        return picked.firstOrNull() ?: api.trusted(query, 6, orientation).firstOrNull { it.pageUrl !in avoid }
    }

    /** Photos for something typed in, hand-picked ones first. Throws when the internet can't be reached. */
    fun search(query: String, count: Int = 24): List<StockPhotos.Photo> {
        val picked = index.search(query)
        val live = runCatching { api.searchMany(query, count) }
        if (picked.isEmpty()) live.getOrThrow()
        return (picked + live.getOrDefault(emptyList())).distinctBy { it.url }.take(count)
    }

    fun thumb(photo: StockPhotos.Photo): File {
        val dir = File(context.cacheDir, "stock").apply { mkdirs() }
        return File(dir, "${photo.id}.jpg").also { api.thumb(photo, it) }
    }

    /** Saves [photo] in the project, cropped to fit the shape it'll be shown in. */
    fun save(photo: StockPhotos.Photo, query: String, dir: File, w: Int, h: Int, file: String = "web-${System.nanoTime()}.jpg"): NewPhoto {
        val url = api.download(photo, w, h, File(dir, file))
        remember(listOf(photo.pageUrl))
        return NewPhoto(file, url, photo.credit, photo.pageUrl, query)
    }

    private fun remember(pages: List<String>) {
        val before = seen.getString("recent", "").orEmpty().split("\n").filter { it.isNotBlank() }
        seen.edit().putString("recent", (pages + before).distinct().take(90).joinToString("\n")).apply()
    }

    companion object {
        const val OFFLINE = "I couldn't reach the photo libraries. Check your internet and try again."
    }
}
