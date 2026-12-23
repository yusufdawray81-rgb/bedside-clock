package com.dawray.edity.extras

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoIndexTest {
    private val index = PhotoIndex(File("src/main/assets/photos.json").readText())

    @Test fun everyPickBelongsToATopicAndIsFreeToUse() {
        assertEquals(emptySet<String>(), index.ids - PhotoTopics.all.map { it.id }.toSet())
        val all = index.ids.flatMap { index.of(it) }
        assertTrue(all.size > 200)
        for (p in all) {
            assertTrue(p.url, p.url.startsWith("https://") && p.thumbUrl.startsWith("https://") && p.pageUrl.startsWith("https://"))
            assertTrue(p.license, p.license == "CC0" || p.license == "Public domain" || Regex("CC BY \\d\\.\\d").matches(p.license))
            if (p.needsCredit) assertTrue(p.pageUrl, p.author.isNotBlank())
        }
    }

    /** These never come from a live search, so there have to be enough to fill a group. */
    @Test fun faithHasItsOwnPhotos() {
        for (t in PhotoTopics.all.filter { it.sacred }) assertTrue("${t.id}: ${index.of(t.id).size}", index.of(t.id).size >= 3)
    }

    @Test fun faithWordsAreNeverSearchedByAnEdit() {
        for (q in listOf("Quran", "prayer beads dhikr", "Allah", "a mosque", "Salah", "prophets")) assertTrue(q, PhotoTopics.isFaith(q))
        for (q in listOf("laptop desk", "rain window", "good book")) assertTrue(q, !PhotoTopics.isFaith(q))
        assertEquals(emptyList<StockPhotos.Photo>(), StockPhotos().trusted("quran book", 5))
    }

    @Test fun searchingFindsThePicksFirst() {
        assertTrue(index.search("laptop").isNotEmpty())
        assertTrue(index.search("read quran").first().title.contains("Qur", true))
    }
}
