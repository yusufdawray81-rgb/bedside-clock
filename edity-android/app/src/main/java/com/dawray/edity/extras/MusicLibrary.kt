package com.dawray.edity.extras

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.dawray.edity.audio.Beats
import com.dawray.edity.audio.Loudness
import com.dawray.edity.transcribe.AudioDecoder
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * The owner's music folder (picked in Settings). Each track is analysed once on
 * the phone (tempo, beats, loudness, mood) and remembered in music_index.json.
 */
class MusicLibrary(private val context: Context) {
    private val indexFile = File(context.filesDir, "music_index.json")
    private val json = Json { ignoreUnknownKeys = true }

    data class FileEntry(val uri: String, val name: String, val size: Long)

    fun files(folder: String): List<FileEntry> {
        val tree = Uri.parse(folder)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val out = mutableListOf<FileEntry>()
        context.contentResolver.query(
            children,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
            ),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val mime = c.getString(2).orEmpty()
                val name = c.getString(1).orEmpty()
                val isAudio = mime.startsWith("audio/") || name.lowercase().let { n -> listOf(".mp3", ".m4a", ".aac", ".wav", ".ogg", ".flac").any { n.endsWith(it) } }
                if (!isAudio) continue
                out += FileEntry(DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)).toString(), name, c.getLong(3))
            }
        }
        return out
    }

    private fun loadIndex(): List<TrackInfo> =
        runCatching { json.decodeFromString(ListSerializer(TrackInfo.serializer()), indexFile.readText()) }.getOrDefault(emptyList())

    private fun saveIndex(tracks: List<TrackInfo>) = indexFile.writeText(json.encodeToString(ListSerializer(TrackInfo.serializer()), tracks))

    /**
     * Tracks that are analysed and still in the folder. Analyses up to
     * [maxNew] new tracks per call so a big library is tagged a few at a time.
     */
    fun tracks(folder: String, maxNew: Int = 3, onAnalyse: (String) -> Unit = {}): List<TrackInfo> {
        val files = runCatching { files(folder) }.getOrDefault(emptyList())
        val known = loadIndex().filter { t -> files.any { it.uri == t.uri && it.size == t.size } }.toMutableList()
        files.filter { f -> known.none { it.uri == f.uri } }.take(maxNew).forEach { f ->
            onAnalyse(f.name)
            analyse(f)?.let { known += it }
        }
        saveIndex(known)
        return known
    }

    private fun analyse(f: FileEntry): TrackInfo? = runCatching {
        // The first minute is plenty for tempo and level; background music keeps a steady beat.
        val rate = 11_025
        val audio = AudioDecoder.decode(context, Uri.parse(f.uri), rate, maxSeconds = 60.0)
        if (audio.size < rate * 5) return null
        val grid = Beats.detect(audio, rate)
        TrackInfo(
            uri = f.uri,
            name = f.name,
            size = f.size,
            bpm = grid.bpm,
            firstBeat = grid.firstBeat,
            lufs = Loudness.integratedLufs(audio, rate),
            mood = MusicPick.mood(f.name, grid.bpm),
        )
    }.getOrNull()
}
