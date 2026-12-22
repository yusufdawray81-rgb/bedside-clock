package com.dawray.edity.extras

import android.content.Context
import android.net.Uri
import com.dawray.edity.audio.Bed
import com.dawray.edity.data.SettingsStore
import com.dawray.edity.data.StylePreset
import com.dawray.edity.look.FaceInfo
import com.dawray.edity.look.Layout
import com.dawray.edity.look.Timeline
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.transcribe.AudioDecoder
import java.io.File

/**
 * Phase 4 on the phone: picks and analyses music, finds free stock photos (no key), then
 * mixes music and sound effects into the project's bed.wav. Each part is
 * optional: no music folder means no music, no internet means no photos.
 */
class Extras(
    private val context: Context,
    private val settings: SettingsStore,
    private val report: (Float, String) -> Unit,
) {
    fun add(
        plan: EditPlan,
        style: StylePreset,
        faces: Map<String, FaceInfo?>,
        dir: File,
        seed: Long,
        music: Boolean = true,
        /** Edi's brain picking photo moments; null (or a null answer) uses the offline guess. */
        picker: ((List<com.dawray.edity.look.TimedWord>, Int) -> List<PhotoPick>?)? = null,
        /** How the owner's videos use pictures; null uses the defaults. */
        pictureStyle: com.dawray.edity.style.PictureStyle? = null,
        /** Voiceover edits: full-screen pictures over the voice, half as many again as usual. */
        cutaways: Boolean = false,
        /** A song already picked (a montage is cut to its beat first); null picks one here. */
        picked: TrackInfo? = null,
        /** Sound effects as the owner's references use them; null uses Edity's own habits. */
        sfxStyle: com.dawray.edity.style.SfxStyle? = null,
    ): EditPlan {
        val (outW, outH) = if (plan.aspect == "16:9") 1920 to 1080 else 1080 to 1920
        val outFaces = faces.values.filterNotNull().map { Layout.toOutput(it.box, it.frameW, it.frameH, outW, outH, plan.reframe?.cx ?: 0.5) }

        // Music.
        val track = picked ?: if (music) pickTrack(style, seed) else null

        // Photos.
        val fullFrame = com.dawray.edity.look.Box(0.0, 0.0, 1.0, 1.0) to (plan.captions?.y ?: 0.66)
        val spot = if (cutaways) fullFrame else pictureStyle?.let { spotFor(it, plan) }
        val photos = if (!cutaways && (pictureStyle?.cluster ?: 1) > 1) emptyList() else runCatching { photos(plan, style, outFaces, dir, outW, outH, picker, pictureStyle, spot, if (cutaways) 1.5 else 1.0) }.getOrDefault(emptyList())

        // Groups of photos, a sentence at a time, when that's the style.
        val grouped = !cutaways && pictureStyle != null && pictureStyle.cluster > 1 && pictureStyle.perMinute >= 0.5
        val clusters = if (!grouped) emptyList() else runCatching { clusters(plan, outFaces, dir, outW, outH, picker, pictureStyle!!, seed) }.getOrDefault(emptyList())

        var result = ExtrasBuilder.apply(
            plan, style, track, photos, outFaces,
            spot = spot,
            showFor = pictureStyle?.seconds ?: Photos.SHOW_FOR,
            full = cutaways || (pictureStyle?.full ?: false),
            sfxStyle = sfxStyle,
            clusters = clusters,
        )

        // Mix music and sound effects into one bed track.
        report(0.95f, "Mixing the beat and the whooshes…")
        val music = result.music?.let { m ->
            runCatching { AudioDecoder.decode(context, Uri.parse(m.uri), Bed.RATE) }.getOrNull()
        }
        if (music == null && result.music != null) result = result.copy(music = null)
        if (result.music != null || result.sfx.isNotEmpty()) {
            val bed = Bed.mix(
                duration = Timeline(result).duration,
                music = music,
                musicOffset = result.music?.offset ?: 0.0,
                musicGainDb = result.music?.gainDb ?: 0.0,
                duckDb = result.music?.duckDb ?: 0.0,
                speech = Bed.speechSpans(ExtrasBuilder.speech(result)),
                sfx = result.sfx,
                sfxGainDb = style.sfxDb,
            )
            Bed.writeWav(File(dir, BED_FILE), bed)
            result = result.copy(bed = BED_FILE)
        }
        return result
    }

    /** Finds the photos for each sentence's group. Sentences without good photos simply go without. */
    private fun clusters(
        plan: EditPlan,
        faces: List<com.dawray.edity.look.Box>,
        dir: File,
        outW: Int,
        outH: Int,
        picker: ((List<com.dawray.edity.look.TimedWord>, Int) -> List<PhotoPick>?)?,
        pictureStyle: com.dawray.edity.style.PictureStyle,
        seed: Long,
    ): List<FetchedCluster> {
        val timeline = Timeline(plan)
        val words = timeline.words()
        val box = Clusters.boxes(pictureStyle.cluster, plan.captions?.y ?: 0.745, ExtrasBuilder.biggestFace(plan, faces))?.first() ?: return emptyList()
        report(0.88f, "Picking photos to match what you said…")
        val most = Math.ceil(timeline.duration / 60.0 * pictureStyle.perMinute).toInt().coerceIn(1, 14)
        val smart = picker?.let { runCatching { it(words, most) }.getOrNull() }.orEmpty()
        val wanted = Clusters.plan(words, timeline.duration, plan.hook?.end ?: 0.0, pictureStyle.cluster, smart, most, timeline.segmentStarts)
        // Sharper than they're shown, so a full-size export stays crisp.
        val w = (box.width * outW * 1.5).toInt()
        val h = (box.height * outH * 1.5).toInt()
        val api = StockPhotos(File(context.cacheDir, "photo-search"))
        val used = mutableSetOf<String>()
        var n = 0
        return wanted.mapIndexedNotNull { i, c ->
            report(0.88f + 0.06f * i / wanted.size, "Finding photos of \u201C${c.queries.first()}\u201D…")
            val got = mutableListOf<FetchedPhoto>()
            for (query in c.queries) {
                if (got.size >= c.at.size) break
                val found = runCatching { api.searchMany(query, 10, "portrait") }.getOrDefault(emptyList())
                // The best few, in a different order each edit, so every video doesn't get the same three.
                val order = found.take(6).shuffled(kotlin.random.Random(seed + i)) + found.drop(6)
                for (photo in order) {
                    if (got.size >= c.at.size) break
                    if (!used.add(photo.url)) continue
                    val file = "photo${++n}.jpg"
                    val url = runCatching { api.download(photo, w, h, File(dir, file)) }.getOrNull() ?: continue
                    // Prayer and faith: rooms, rugs and books, never people's faces.
                    if (c.sacred && com.dawray.edity.render.FaceFinder.hasFace(File(dir, file))) {
                        File(dir, file).delete()
                        continue
                    }
                    got += FetchedPhoto(PhotoPick(c.word, query), url, file, photo.credit, photo.pageUrl)
                }
            }
            if (got.isEmpty()) null else FetchedCluster(c, got)
        }
    }

    private fun photos(
        plan: EditPlan,
        style: StylePreset,
        faces: List<com.dawray.edity.look.Box>,
        dir: File,
        outW: Int,
        outH: Int,
        picker: ((List<com.dawray.edity.look.TimedWord>, Int) -> List<PhotoPick>?)?,
        pictureStyle: com.dawray.edity.style.PictureStyle?,
        learnedSpot: Pair<com.dawray.edity.look.Box, Double>?,
        boost: Double = 1.0,
    ): List<FetchedPhoto> {
        val words = Timeline(plan).words()
        val duration = Timeline(plan).duration
        val baseCount = if (pictureStyle != null) {
            if (duration < 4) 0 else Math.round(duration / 60.0 * pictureStyle.perMinute).toInt()
        } else {
            Photos.target(duration, style.photosPerMinute)
        }
        val count = Math.round(baseCount * boost).toInt()
        if (count == 0) return emptyList()
        val spot = learnedSpot ?: Photos.place(faces, plan.hook?.let { Layout.hookBox(it.top) }) ?: return emptyList()
        report(0.88f, "Picking photos to match what you said…")

        // Edi's brain picks the moments when it's downloaded; otherwise the transcript's longer nouns.
        val smart = picker?.let { runCatching { it(words, count) }.getOrNull() }
        val hookEnd = plan.hook?.end ?: 0.0
        val skip = if (pictureStyle == null || pictureStyle.inIntro) hookEnd else maxOf(hookEnd, com.dawray.edity.style.Structure.introLength(duration))
        val gap = if (pictureStyle == null) 4.0 else (60.0 / pictureStyle.perMinute.coerceAtLeast(0.1) * 0.6).coerceIn(1.5, 4.0)
        val picks = Photos.spread(smart.orEmpty() + Photos.candidates(words), count, duration, skipBefore = skip, minGap = gap)

        val box = spot.first
        val w = (box.width * outW).toInt()
        val h = (box.height * outH).toInt()
        val orientation = when {
            w > h * 1.2 -> "landscape"
            h > w * 1.2 -> "portrait"
            else -> "squarish"
        }
        val api = StockPhotos()
        return picks.mapIndexedNotNull { i, pick ->
            report(0.88f + 0.06f * i / picks.size, "Finding a photo of \u201C${pick.query}\u201D…")
            runCatching {
                val photo = api.search(pick.query, orientation) ?: return@runCatching null
                val file = "photo${i + 1}.jpg"
                val url = api.download(photo, w, h, File(dir, file))
                FetchedPhoto(pick, url, file, photo.credit, photo.pageUrl)
            }.getOrNull()
        }
    }

    /** A song from the owner's music folder that fits the style, or null when there's no folder. */
    fun pickTrack(style: StylePreset, seed: Long): TrackInfo? = settings.prefs.musicFolderUri?.let { folder ->
        report(0.86f, "Flicking through your music…")
        val tracks = MusicLibrary(context).tracks(folder) { name -> report(0.87f, "Learning the beat of $name…") }
        MusicPick.choose(tracks, style.musicMood, seed)
    }

    /** The learned picture spot: the whole frame for cut-aways, or the box the owner's videos use. */
    private fun spotFor(p: com.dawray.edity.style.PictureStyle, plan: EditPlan): Pair<com.dawray.edity.look.Box, Double>? {
        val captionY = plan.captions?.y ?: 0.66
        if (p.full) return com.dawray.edity.look.Box(0.0, 0.0, 1.0, 1.0) to captionY
        val b = p.box ?: return null
        return com.dawray.edity.look.Box(b[0], b[1], (b[0] + b[2]).coerceAtMost(1.0), (b[1] + b[3]).coerceAtMost(1.0)) to captionY
    }

    companion object {
        const val BED_FILE = "bed.wav"
    }
}
