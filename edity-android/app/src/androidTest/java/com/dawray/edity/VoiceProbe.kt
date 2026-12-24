package com.dawray.edity

import android.app.Application
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dawray.edity.audio.VoiceCleaner
import com.dawray.edity.audio.WavHeader
import com.dawray.edity.plan.Source
import com.dawray.edity.transcribe.AudioDecoder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VoiceProbe {
    @Test fun probe() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        val out = app.getExternalFilesDir(null)!!
        val raw = File(app.filesDir, "raw.mp4").also { to -> File("/data/local/tmp/edity/raw.mp4").inputStream().use { i -> to.outputStream().use { i.copyTo(it) } } }
        fun save(name: String, a: FloatArray, rate: Int) {
            val b = ByteBuffer.allocate(a.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            a.forEach { b.putShort((it * 32767).toInt().coerceIn(-32768, 32767).toShort()) }
            File(out, name).writeBytes(WavHeader.mono(rate, a.size.toLong()) + b.array())
        }
        save("before.wav", AudioDecoder.decode(app, Uri.fromFile(raw), 48_000), 48_000)
        val made = VoiceCleaner(app).clean(Source("a", Uri.fromFile(raw).toString(), 24.12), out)!!
        val clean = File(out, made.file)
        save("after16.wav", AudioDecoder.decode(app, Uri.fromFile(clean)), 16_000)
        save("before16.wav", AudioDecoder.decode(app, Uri.fromFile(raw)), 16_000)
    }
}
