package com.dawray.edity

import android.app.Application
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dawray.edity.data.ExportFps
import com.dawray.edity.data.SettingsStore
import com.dawray.edity.data.SpeechQuality
import com.dawray.edity.edit.BedRenderer
import com.dawray.edity.edit.EditJob
import com.dawray.edity.edit.EditState
import com.dawray.edity.edit.Exporter
import com.dawray.edity.edit.Projects
import com.dawray.edity.plan.Kind
import com.dawray.edity.style.RefAnalyzer
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The whole thing on a real Android: hear, cut, style and export a made-up clip (see ci/fixtures.sh). */
@RunWith(AndroidJUnit4::class)
class RealEditTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val app = inst.targetContext.applicationContext as Application
    private val out = app.getExternalFilesDir(null)!!

    private fun fixture(name: String) = File(app.filesDir, name).also { to ->
        File("/data/local/tmp/edity/$name").inputStream().use { i -> to.outputStream().use { i.copyTo(it) } }
    }

    private fun say(line: String) {
        Log.i("RealEdit", line)
        File(out, "report.txt").appendText(line + "\n")
    }

    @Test
    fun editsAndExports() {
        SettingsStore(app).prefs.speechQuality = SpeechQuality.Best
        val raw = fixture("raw.mp4")
        lateinit var job: EditJob
        inst.runOnMainSync {
            job = EditJob(app)
            job.start(listOf(Uri.fromFile(raw).toString()), "", Kind.Talking)
        }
        var last = ""
        val end = System.currentTimeMillis() + 25 * 60_000
        while (System.currentTimeMillis() < end) {
            val s = job.state.value
            if (s is EditState.Running && s.detail != last && !s.detail.endsWith("%")) say("${(s.progress * 100).toInt()}% ${s.detail}").also { last = s.detail }
            if (s is EditState.Done || s is EditState.Failed) break
            Thread.sleep(200)
        }
        val state = job.state.value
        assertTrue("$state", state is EditState.Done)
        val projects = Projects(app)
        val id = (state as EditState.Done).projectId
        val plan = projects.load(id)!!.plan
        say("source ${plan.sources.first().duration}s, edit ${plan.duration}s, ${plan.segments.size} parts, ${plan.overlays.size} photos, ${plan.sfx.size} sounds")
        say("title: ${plan.hook?.text}")
        say("kept: " + plan.words.filter { it.cut == null }.joinToString(" ") { it.text })
        say("cut: " + plan.words.filter { it.cut != null }.joinToString(" ") { "${it.text}(${it.cut})" })
        plan.overlays.forEach { say("photo at ${it.t}: ${it.query}, ${it.credit}, ${it.creditUrl}") }
        assertNotNull(plan.captions)
        // Real photos from the web, saved in the project so the export doesn't need the internet.
        assertTrue("no web photos", plan.overlays.isNotEmpty())
        plan.overlays.forEach { o -> assertTrue("missing ${o.file}", File(projects.dir(id), o.file).length() > 5_000) }
        assertTrue("pauses were cut", plan.duration < plan.sources.first().duration * 0.85)

        val dir = projects.dir(id)
        val before = System.currentTimeMillis()
        val uri = runBlocking { Exporter(app).export(BedRenderer(app).render(plan, dir), dir, ExportFps.Fps60) { } }
        val file = File(out, "export.mp4")
        app.contentResolver.openInputStream(uri)!!.use { i -> file.outputStream().use { i.copyTo(it) } }
        val r = MediaMetadataRetriever().apply { setDataSource(file.path) }
        val seconds = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong() / 1000.0
        say("export took ${(System.currentTimeMillis() - before) / 1000}s: ${seconds}s, ${file.length() / 1024} KB")
        assertTrue("export is ${seconds}s, plan is ${plan.duration}s", abs(seconds - plan.duration) < 0.4)
        val x = MediaExtractor().apply { setDataSource(file.path) }
        val formats = (0 until x.trackCount).map { x.getTrackFormat(it) }
        assertEquals(2, formats.size)
        val video = formats.first { it.getString(MediaFormat.KEY_MIME)!!.startsWith("video/") }
        say("video ${video.getInteger(MediaFormat.KEY_WIDTH)}x${video.getInteger(MediaFormat.KEY_HEIGHT)}")
    }

    @Test
    fun studiesAReference() {
        val stats = RefAnalyzer(app).analyse(fixture("reference.mp4")) { }
        File(out, "reference.txt").writeText(stats.toString())
        say("reference: ${stats.cuts.size} cuts ${stats.cuts}, captions at ${stats.captionY} ${stats.caption}")
        assertEquals(7, stats.cuts.size)
        assertEquals(0.745, stats.captionY!!, 0.02)
    }
}
