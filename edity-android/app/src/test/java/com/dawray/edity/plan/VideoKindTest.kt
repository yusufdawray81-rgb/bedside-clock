package com.dawray.edity.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoKindTest {
    /** [n] words spoken back to back from [start], 0.3 s each. */
    private fun talk(src: String, n: Int, start: Double = 0.0): List<Word> =
        (0 until n).map { Word(src, start + it * 0.35, 0.3, "word$it") }

    @Test fun faceAndTalkingIsTalkingToCamera() {
        val v = VideoKind.detect(listOf(VideoKind.Clip("c1", 20.0, 0.3)), talk("c1", 50))
        assertEquals(Kind.Talking, v.kind)
    }

    @Test fun talkingWithNoFaceIsAVoiceover() {
        val v = VideoKind.detect(listOf(VideoKind.Clip("c1", 20.0, null)), talk("c1", 50))
        assertEquals(Kind.Voiceover, v.kind)
        assertTrue(v.why.contains("voiceover"))
    }

    @Test fun aTinyFaceFarAwayIsStillAVoiceover() {
        val v = VideoKind.detect(listOf(VideoKind.Clip("c1", 20.0, 0.05)), talk("c1", 50))
        assertEquals(Kind.Voiceover, v.kind)
    }

    @Test fun noTalkingIsAMontage() {
        val clips = listOf(VideoKind.Clip("c1", 8.0, null), VideoKind.Clip("c2", 12.0, 0.2))
        assertEquals(Kind.Montage, VideoKind.detect(clips, emptyList()).kind)
    }

    @Test fun aFewHeardWordsOverMusicIsStillAMontage() {
        // Speech-to-text often "hears" a few words in music: 8 words over 60 s is a montage.
        val clips = listOf(VideoKind.Clip("c1", 30.0, null), VideoKind.Clip("c2", 30.0, null))
        assertEquals(Kind.Montage, VideoKind.detect(clips, talk("c1", 8)).kind)
    }

    @Test fun talkingClipWithFacePlusSilentBrollIsTalking() {
        val clips = listOf(VideoKind.Clip("c1", 15.0, 0.35), VideoKind.Clip("c2", 6.0, null), VideoKind.Clip("c3", 6.0, null))
        assertEquals(Kind.Talking, VideoKind.detect(clips, talk("c1", 40)).kind)
    }

    @Test fun overlappingWordsCountOnce() {
        val ws = listOf(Word("c1", 0.0, 1.0, "a"), Word("c1", 0.5, 1.0, "b"), Word("c1", 3.0, 0.5, "c"))
        assertEquals(2.0, VideoKind.speechSeconds(ws), 1e-9)
    }

    @Test fun idsRoundTrip() {
        Kind.entries.forEach { assertEquals(it, Kind.fromId(it.id)) }
        assertEquals(Kind.Talking, Kind.fromId(null))
    }
}
