package com.dawray.edity.extras

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StockPhotosTest {
    @Test fun onlyFreeToReuseLicencesAreKept() {
        assertEquals("CC0", StockPhotos.commonsLicense("CC0"))
        assertEquals("Public domain", StockPhotos.commonsLicense("Public domain"))
        assertEquals("CC BY 4.0", StockPhotos.commonsLicense("CC BY 4.0"))
        assertEquals("CC BY 2.0", StockPhotos.commonsLicense("CC-BY-2.0"))
        assertNull(StockPhotos.commonsLicense("CC BY-SA 4.0"))
        assertNull(StockPhotos.commonsLicense("CC BY-NC 2.0"))
        assertNull(StockPhotos.commonsLicense("GFDL"))
        assertEquals("CC BY 2.0", StockPhotos.openverseLicense("by", "2.0"))
        assertEquals("Public domain", StockPhotos.openverseLicense("pdm", "1.0"))
        assertNull(StockPhotos.openverseLicense("by-sa", "2.0"))
    }

    @Test fun readsOpenverseResults() {
        val body = """
            {"result_count": 2, "results": [
              {"id": "a1", "title": "Money", "foreign_landing_url": "https://www.flickr.com/photos/x/1",
               "url": "https://live.staticflickr.com/1_b.jpg", "creator": "Jo", "license": "by", "license_version": "2.0",
               "thumbnail": "https://api.openverse.org/v1/images/a1/thumb/", "width": 1024, "height": 683},
              {"id": "a2", "url": "https://x/2.jpg", "creator": "Sam", "license": "by-sa", "license_version": "2.0"}
            ]}
        """.trimIndent()
        val list = StockPhotos.parseOpenverse(body)
        assertEquals(1, list.size)
        val p = list.first()
        assertEquals("Openverse", p.source)
        assertTrue(p.needsCredit)
        assertEquals("Photo by Jo, CC BY 2.0, via Openverse", p.credit)
        assertEquals(1024.0 / 683, p.aspect, 1e-9)
    }

    @Test fun readsCommonsResultsInRankOrder() {
        val body = """
            {"batchcomplete": true, "query": {"pages": [
              {"pageid": 2, "index": 2, "title": "File:B.jpg", "imageinfo": [{"url": "https://upload.wikimedia.org/b.jpg",
                "thumburl": "https://upload.wikimedia.org/thumb/b.jpg/1280px-b.jpg", "thumbwidth": 1280, "thumbheight": 853,
                "descriptionurl": "https://commons.wikimedia.org/wiki/File:B.jpg",
                "extmetadata": {"Artist": {"value": "<a href=\"//x\">Ann &amp; Bo</a>"}, "LicenseShortName": {"value": "CC0"}}}]},
              {"pageid": 1, "index": 1, "title": "File:A.jpg", "imageinfo": [{"url": "https://upload.wikimedia.org/a.jpg",
                "width": 800, "height": 800, "descriptionurl": "https://commons.wikimedia.org/wiki/File:A.jpg",
                "extmetadata": {"Artist": {"value": "Cy"}, "LicenseShortName": {"value": "CC BY-SA 3.0"}}}]}
            ]}}
        """.trimIndent()
        val list = StockPhotos.parseCommons(body)
        assertEquals(1, list.size)
        val p = list.first()
        assertEquals("Ann & Bo", p.author)
        assertEquals("https://upload.wikimedia.org/thumb/b.jpg/330px-b.jpg", p.thumbUrl)
        assertFalse(p.needsCredit)
        assertEquals("Photo by Ann & Bo, CC0", p.credit)
        assertEquals("Photo by Jazmin Quaynor, CC0", p.copy(author = "Jazmin Quaynor jazminantoinette").credit)
        assertEquals("Photo by Karsten Würth, CC0", p.copy(author = "Karsten Würth (@inf1783) inf1783").credit)
        assertEquals("Photo by Fabrizio Verrecchia, CC0", p.copy(author = "Photo by Fabrizio Verrecchia on Unsplash").credit)
        assertEquals("Photo by ${p.source}, CC0", p.copy(author = "").credit)
    }

    @Test fun picturesShapedLikeTheBoxComeFirst() {
        fun photo(id: String, aspect: Double) = StockPhotos.Photo(id, id, id, "", "CC0", id, aspect, "Openverse")
        val sorted = StockPhotos.sortByShape(listOf(photo("wide", 1.8), photo("tall", 0.6)), "portrait")
        assertEquals("tall", sorted.first().id)
    }
}
