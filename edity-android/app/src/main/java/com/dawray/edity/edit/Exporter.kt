package com.dawray.edity.edit

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.exoplayer.source.ClippingMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.FilteringMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.dawray.edity.data.ExportFps
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.audio.VoiceCleaner
import com.dawray.edity.render.CleanVoiceProcessor
import com.dawray.edity.render.CleanupAudioProcessor
import com.dawray.edity.render.GradeEffect
import com.dawray.edity.render.JoinFade
import com.dawray.edity.render.LooksPainter
import com.dawray.edity.render.TransitionEffect
import com.dawray.edity.render.looksEffect
import com.dawray.edity.render.ReframeEffect
import com.dawray.edity.render.VolumeAudioProcessor
import com.dawray.edity.render.ZoomEffect
import com.dawray.edity.render.captionEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Builds a playable media item for one kept part of a source. */
fun segmentItem(plan: EditPlan, index: Int): MediaItem {
    val seg = plan.segments[index]
    val uri = plan.sources.first { it.id == seg.src }.uri
    return MediaItem.Builder()
        .setUri(uri)
        .setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs((seg.`in` * 1000).toLong())
                .setEndPositionMs((seg.out * 1000).toLong())
                .build(),
        )
        .build()
}

/** The noise-free recording of a kept part, if its clip has one. */
fun cleanVoice(plan: EditPlan, index: Int, dir: File?): File? {
    val seg = plan.segments[index]
    val name = plan.sources.first { it.id == seg.src }.voice ?: return null
    return dir?.let { File(it, name) }?.takeIf { it.isFile }
}

/** The same part for the preview player, with its cleaned voice in place of the clip's own sound. */
@OptIn(UnstableApi::class)
fun previewSource(context: Context, plan: EditPlan, index: Int, dir: File?): MediaSource {
    val factory = DefaultMediaSourceFactory(context)
    val voice = cleanVoice(plan, index, dir) ?: return factory.createMediaSource(segmentItem(plan, index))
    val seg = plan.segments[index]
    val picture = FilteringMediaSource(factory.createMediaSource(MediaItem.fromUri(plan.sources.first { it.id == seg.src }.uri)), C.TRACK_TYPE_VIDEO)
    val sound = factory.createMediaSource(MediaItem.fromUri(Uri.fromFile(voice)))
    // clipDurations: the picture and the cleaned sound can differ by a few milliseconds at the very end.
    val both = MergingMediaSource(true, true, picture, sound)
    return ClippingMediaSource(both, (seg.`in` * 1000).toLong() * 1000, (seg.out * 1000).toLong() * 1000)
}

/** The clip's own sound at its speed, with the voice kept at its normal pitch. First, so everything after it works in finished-video time. */
@OptIn(UnstableApi::class)
private fun speedSound(speed: Double): List<AudioProcessor> =
    if (speed == 1.0) emptyList() else listOf(SonicAudioProcessor().apply { setSpeed(speed.toFloat()) })

@OptIn(UnstableApi::class)
private fun speedPicture(speed: Double): List<Effect> =
    when {
        speed == 1.0 -> emptyList()
        // Sped-up 60 fps footage would come out at 120: drop the frames nobody can see.
        speed > 1.0 -> listOf(SpeedChangeEffect(speed.toFloat()), FrameDropEffect.createDefaultFrameDropEffect(60f))
        else -> listOf(SpeedChangeEffect(speed.toFloat()))
    }

/**
 * Renders the plan with Media3 Transformer: 1080p H.264 + AAC MP4, saved to
 * the gallery in Movies/Edity. Deterministic: it only reads the edit plan.
 */
@OptIn(UnstableApi::class)
class Exporter(private val context: Context) {

    suspend fun export(plan: EditPlan, dir: File?, fps: ExportFps = ExportFps.Fps60, onProgress: (Float) -> Unit): Uri {
        val out = File(context.cacheDir, "export-${System.currentTimeMillis()}.mp4")
        try {
            try {
                render(plan, dir, fps, out, onProgress)
            } catch (e: ExportException) {
                // Android can take the video decoder away mid-export (another app, or low memory).
                // One fresh start gets past that; a real problem fails again and is shown.
                Log.w("Exporter", "Export stopped (${e.errorCodeName}), trying once more", e)
                out.delete()
                onProgress(0f)
                delay(1000)
                render(plan, dir, fps, out, onProgress)
            }
            return withContext(Dispatchers.IO) { saveToGallery(out) }
        } finally {
            out.delete()
        }
    }

    private suspend fun render(plan: EditPlan, dir: File?, fps: ExportFps, out: File, onProgress: (Float) -> Unit) =
        withContext(Dispatchers.Main) {
            val (w, h) = if (plan.aspect == "16:9") 1920 to 1080 else 1080 to 1920
            // One shared set of effects for every kept part: they read the output timeline,
            // and reusing the same instances lets Media3 keep one GPU pipeline (and one overlay bitmap).
            val videoEffects = buildList<Effect> {
                // Never invents frames: 60 fps sources stay 60, and the 30 fps option drops to 30.
                if (fps == ExportFps.Fps30) add(FrameDropEffect.createDefaultFrameDropEffect(30f))
                plan.reframe?.takeIf { plan.aspect != "16:9" }?.let { add(ReframeEffect(it.cx, w.toDouble() / h)) }
                add(Presentation.createForWidthAndHeight(w, h, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP))
                if (!plan.grade.isNeutral) add(GradeEffect(plan.grade))
                if (plan.zooms.isNotEmpty()) add(ZoomEffect(plan))
                if (plan.transitions.isNotEmpty()) add(TransitionEffect(plan))
                if (plan.captions != null || plan.hook != null || plan.overlays.isNotEmpty() || plan.layers.isNotEmpty()) add(captionEffect(context, plan, dir, w, h))
                // Film looks and transition flashes go on top of everything, captions included.
                if (!LooksPainter(plan).isEmpty) add(looksEffect(plan, w, h))
            }
            val audioEffects = listOfNotNull(
                plan.audio?.let { CleanupAudioProcessor(it) },
                plan.videoVolume.takeIf { it != 1.0 }?.let { VolumeAudioProcessor(it) },
            )
            val items = plan.segments.indices.map { i ->
                // Goes before the speed change: it is read at the clip's own pace.
                val voice = cleanVoice(plan, i, dir)?.let { listOf(CleanVoiceProcessor(it, VoiceCleaner.RATE, plan.segments[i].`in`)) }.orEmpty()
                EditedMediaItem.Builder(segmentItem(plan, i))
                    .setEffects(Effects(voice + speedSound(plan.segments[i].speed) + JoinFade(plan.segments[i].length) + audioEffects, speedPicture(plan.segments[i].speed) + videoEffects))
                    .build()
            }
            val speech = EditedMediaItemSequence(items)
            // Music and sound effects, pre-mixed into one track the length of the video.
            val bedFile = plan.bed?.let { name -> dir?.let { File(it, name) } }?.takeIf { it.isFile }
            val composition = if (bedFile == null) {
                Composition.Builder(speech).build()
            } else {
                val bed = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(bedFile))).build()
                Composition.Builder(speech, EditedMediaItemSequence(listOf(bed))).build()
            }

            suspendCancellableCoroutine { cont ->
                val handler = Handler(Looper.getMainLooper())
                val holder = ProgressHolder()
                lateinit var transformer: Transformer
                val poll = object : Runnable {
                    override fun run() {
                        if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onProgress(holder.progress / 100f)
                        }
                        handler.postDelayed(this, 300)
                    }
                }
                transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            handler.removeCallbacks(poll)
                            onProgress(1f)
                            cont.resume(Unit)
                        }

                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            handler.removeCallbacks(poll)
                            cont.resumeWithException(exportException)
                        }
                    })
                    .build()
                cont.invokeOnCancellation {
                    handler.post {
                        handler.removeCallbacks(poll)
                        transformer.cancel()
                    }
                }
                transformer.start(composition, out.path)
                handler.post(poll)
            }
        }

    private fun saveToGallery(file: File): Uri {
        val name = "Edity_${System.currentTimeMillis()}.mp4"
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Edity")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val collection = if (Build.VERSION.SDK_INT >= 29) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        val uri = resolver.insert(collection, values) ?: error("Couldn't save to the gallery.")
        resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
        if (Build.VERSION.SDK_INT >= 29) {
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri
    }
}
