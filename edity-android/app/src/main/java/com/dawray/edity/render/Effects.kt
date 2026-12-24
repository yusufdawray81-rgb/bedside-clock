package com.dawray.edity.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.TextureOverlay
import com.dawray.edity.audio.Cleanup
import com.dawray.edity.look.Zooms
import com.dawray.edity.plan.AudioFx
import com.dawray.edity.plan.EditPlan
import com.google.common.collect.ImmutableList
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/*
 * Export effects. Media3 hands each effect the frame's time on the finished
 * video's timeline (clip start = 0, each kept part placed after the previous
 * one), which is exactly the plan's output time.
 */

/** Punch-in zooms: scales the frame about the eye point, which keeps the eyes still. */
@OptIn(UnstableApi::class)
class ZoomEffect(private val plan: EditPlan) : MatrixTransformation {
    override fun getMatrix(presentationTimeUs: Long): Matrix {
        val (scale, cx, cy) = Zooms.at(plan.zooms, presentationTimeUs / 1_000_000.0)
        // Frame fractions (y down) to OpenGL coordinates (-1..1, y up).
        val nx = (cx * 2 - 1).toFloat()
        val ny = (1 - cy * 2).toFloat()
        return Matrix().apply { setScale(scale.toFloat(), scale.toFloat(), nx, ny) }
    }
}

/**
 * Auto-reframe: slides wide footage sideways before it's cropped to 9:16, so
 * the crop is centred on [cx] (fraction of the source width) instead of the
 * middle. Frames that aren't wide (a phone clip added later) are left alone.
 */
@OptIn(UnstableApi::class)
class ReframeEffect(private val cx: Double, private val outAspect: Double) : MatrixTransformation {
    private var shift = 0f

    override fun configure(inputWidth: Int, inputHeight: Int): androidx.media3.common.util.Size {
        val srcAspect = inputWidth.toDouble() / inputHeight.coerceAtLeast(1)
        shift = if (srcAspect < outAspect * 1.2) 0f else {
            val visible = outAspect / srcAspect
            val c = cx.coerceIn(visible / 2, 1 - visible / 2)
            // Fractions to OpenGL's -1..1: move the chosen centre to the middle.
            ((0.5 - c) * 2).toFloat()
        }
        return androidx.media3.common.util.Size(inputWidth, inputHeight)
    }

    override fun getMatrix(presentationTimeUs: Long): Matrix = Matrix().apply { setTranslate(shift, 0f) }
}

/** Captions and hook, drawn with the same painter as the preview. Redraws only when something changes. */
@OptIn(UnstableApi::class)
class CaptionOverlay(context: Context, plan: EditPlan, dir: File?, private val width: Int, private val height: Int) : BitmapOverlay() {
    private val painter = OverlayPainter(context, plan, dir)
    private val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bitmap)
    private var lastKey = Long.MIN_VALUE

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val t = presentationTimeUs / 1_000_000.0
        val key = painter.stateKey(t)
        if (key != lastKey) {
            lastKey = key
            bitmap.eraseColor(Color.TRANSPARENT)
            painter.draw(canvas, t, width, height)
        }
        return bitmap
    }
}

@OptIn(UnstableApi::class)
fun captionEffect(context: Context, plan: EditPlan, dir: File?, width: Int, height: Int) =
    OverlayEffect(ImmutableList.of<TextureOverlay>(CaptionOverlay(context, plan, dir, width, height)))

/**
 * Plays the cleaned recording in [file] (mono, 16-bit, [rate]) in place of the
 * clip's own sound, starting at [start] seconds. The clip still sets the pace,
 * so sound and picture can't drift apart.
 */
@OptIn(UnstableApi::class)
class CleanVoiceProcessor(private val file: File, private val rate: Int, private val start: Double) : BaseAudioProcessor() {
    private var input: java.io.RandomAccessFile? = null
    private val block = ShortArray(8192)
    private var blockAt = -1L
    private var blockSize = 0
    private var frame = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun onFlush() { frame = 0 }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size).order(ByteOrder.nativeOrder())
        val ch = inputAudioFormat.channelCount
        val float = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        repeat(size / inputAudioFormat.bytesPerFrame) {
            val at = (start + frame / inputAudioFormat.sampleRate.toDouble()) * rate
            val i = at.toLong()
            val f = at - i
            val v = sample(i) * (1 - f) + sample(i + 1) * f
            repeat(ch) { if (float) out.putFloat((v / 32768).toFloat()) else out.putShort(v.toInt().toShort()) }
            frame++
        }
        inputBuffer.position(inputBuffer.limit())
        out.flip()
    }

    private fun sample(i: Long): Double {
        if (i < 0) return 0.0
        if (blockAt < 0 || i < blockAt || i >= blockAt + block.size) {
            val from = i
            val f = input ?: java.io.RandomAccessFile(file, "r").also { input = it }
            val bytes = ByteArray(block.size * 2)
            f.seek(com.dawray.edity.audio.WavHeader.BYTES + from * 2)
            var n = 0
            while (n < bytes.size) { val r = f.read(bytes, n, bytes.size - n); if (r < 0) break; n += r }
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(block)
            blockAt = from
            blockSize = n / 2
        }
        val k = (i - blockAt).toInt()
        return if (k < blockSize) block[k].toDouble() else 0.0
    }

    override fun onReset() {
        input?.close()
        input = null
        blockAt = -1
        frame = 0
    }
}

/** Noise reduction, -14 LUFS gain and a limiter, on 16-bit or float PCM. */
@OptIn(UnstableApi::class)
class CleanupAudioProcessor(private val fx: AudioFx) : BaseAudioProcessor() {
    private var channels: List<Cleanup> = emptyList()

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        channels = List(inputAudioFormat.channelCount) {
            Cleanup(inputAudioFormat.sampleRate, fx.gainDb, fx.gateDb, fx.denoise)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        val size = input.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size).order(ByteOrder.nativeOrder())
        val n = channels.size
        var ch = 0
        if (inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) {
            while (input.remaining() >= 4) {
                out.putFloat(channels[ch].process(input.getFloat().toDouble()).toFloat())
                ch = (ch + 1) % n
            }
        } else {
            while (input.remaining() >= 2) {
                val y = channels[ch].process(input.getShort() / 32768.0)
                out.putShort((y * 32767).toInt().coerceIn(-32768, 32767).toShort())
                ch = (ch + 1) % n
            }
        }
        out.flip()
    }

    override fun onReset() {
        channels = emptyList()
    }
}

/**
 * A 6 ms fade at both ends of a kept part, so joining two of them never
 * clicks. Short enough that no letter is lost. [seconds] is the part's length.
 */
@OptIn(UnstableApi::class)
class JoinFade(private val seconds: Double) : BaseAudioProcessor() {
    private var frame = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun onFlush() { frame = 0 }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        val size = input.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size).order(ByteOrder.nativeOrder())
        val ch = inputAudioFormat.channelCount
        val total = (seconds * inputAudioFormat.sampleRate).toLong()
        val fade = (0.006 * inputAudioFormat.sampleRate).coerceAtLeast(1.0)
        val float = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        while (input.remaining() >= inputAudioFormat.bytesPerFrame) {
            val g = minOf(frame / fade, (total - frame) / fade, 1.0).coerceAtLeast(0.0)
            for (k in 0 until ch) if (float) out.putFloat((input.getFloat() * g).toFloat()) else out.putShort((input.getShort() * g).toInt().toShort())
            frame++
        }
        out.flip()
    }
}

/** Turns the clips' own sound up or down (0 = muted). */
@OptIn(UnstableApi::class)
class VolumeAudioProcessor(private val gain: Double) : BaseAudioProcessor() {
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        val size = input.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size).order(ByteOrder.nativeOrder())
        if (inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) {
            while (input.remaining() >= 4) out.putFloat((input.getFloat() * gain).toFloat().coerceIn(-1f, 1f))
        } else {
            while (input.remaining() >= 2) out.putShort((input.getShort() * gain).toInt().coerceIn(-32768, 32767).toShort())
        }
        out.flip()
    }
}

/** The Adjust sliders and filter as one colour matrix (same in preview and export). */
@OptIn(UnstableApi::class)
class GradeEffect(grade: com.dawray.edity.plan.Grade) : androidx.media3.effect.RgbMatrix {
    private val matrix = com.dawray.edity.look.ColorGrade.columnMajor(grade)
    override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray = matrix
}

/** Colour for the preview player: the matrix can change while playing, without rebuilding the player. */
@OptIn(UnstableApi::class)
class LiveGradeEffect : androidx.media3.effect.RgbMatrix {
    @Volatile var matrix: FloatArray = com.dawray.edity.look.ColorGrade.columnMajor(com.dawray.edity.plan.Grade())
    override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray = matrix
}
