package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What counts as a PDF, and how its pages are sized in the reader. */
class PdfReaderTest {

    @Test
    fun aPdfIsKnownByItsTypeOrItsName() {
        assertTrue(PdfReader.isPdf("lesson.pdf", null))
        assertTrue(PdfReader.isPdf("LESSON.PDF", "application/octet-stream"))
        assertTrue(PdfReader.isPdf("download", "application/pdf; charset=binary"))
        assertTrue(PdfReader.isPdf(null, "application/x-pdf"))
        assertFalse(PdfReader.isPdf("lesson.pdf.zip", "application/zip"))
        assertFalse(PdfReader.isPdf("page.html", "text/html"))
        assertFalse(PdfReader.isPdf(null, null))
    }

    @Test
    fun pagesKeepTheirShape() {
        assertEquals(1413, PdfReader.heightFor(1000, 595, 841))
        assertEquals(500, PdfReader.heightFor(1000, 1000, 500))
        // A page that says nothing about its size is drawn as A4.
        assertEquals(1414, PdfReader.heightFor(1000, 0, 0))
    }

    @Test
    fun drawingStopsGettingSharperPastALimit() {
        assertEquals(1080, PdfReader.renderWidth(1080, 1f))
        assertEquals(1620, PdfReader.renderWidth(1080, 1.5f))
        assertEquals((1080 * PdfReader.MAX_RENDER_FACTOR).toInt(), PdfReader.renderWidth(1080, 3f))
    }

    @Test
    fun aPageIsDrawnAtTheWidthAskedForAndItsOwnHeight() {
        val (wide, tall) = PdfReader.renderSize(1080, 595, 841)
        assertEquals(1080, wide)
        assertEquals(PdfReader.heightFor(1080, 595, 841), tall)
    }

    @Test
    fun aPageLongerThanTheCapIsDrawnSmallerInsteadOfTaller() {
        // A page ten times longer than it is wide: drawn at the width asked for
        // it would be ten thousand pixels tall, which is more memory than the
        // phone will give and leaves the page permanently blank.
        val (wide, tall) = PdfReader.renderSize(1080, 1000, 10000)
        assertEquals(PdfReader.MAX_PAGE_HEIGHT, tall)
        assertTrue(wide < 1080)
        // Smaller, but the same shape, so nothing is stretched.
        assertEquals(1000.0 / 10000.0, wide.toDouble() / tall, 0.001)
    }

    @Test
    fun noPageIsEverDrawnTallerThanTheCap() {
        listOf(0 to 0, 595 to 841, 1000 to 5000, 100 to 100000).forEach { (pw, ph) ->
            val (wide, tall) = PdfReader.renderSize(1620, pw, ph)
            assertTrue("$pw x $ph drew $tall", tall <= PdfReader.MAX_PAGE_HEIGHT)
            assertTrue(wide >= 1)
        }
    }

    @Test
    fun thePicturesHeKeepsTakeAnEighthOfTheHeapAndNoMore() {
        // A 512 MB heap: a fifth of it would be a hundred megabytes of bitmaps.
        assertEquals(48 * 1024 * 1024, PdfReader.cacheBytes(512L * 1024 * 1024))
        assertEquals(16 * 1024 * 1024, PdfReader.cacheBytes(128L * 1024 * 1024))
        // However big the phone, the pictures never take more than the ceiling.
        assertEquals(PdfReader.MAX_CACHE_BYTES, PdfReader.cacheBytes(4096L * 1024 * 1024))
        // A tiny heap still gets something rather than nothing.
        assertEquals(4 * 1024 * 1024, PdfReader.cacheBytes(16L * 1024 * 1024))
    }

    @Test
    fun theCounterSaysWhereHeIs() {
        assertEquals("1 / 20", PdfReader.counter(0, 20))
        assertEquals("20 / 20", PdfReader.counter(25, 20))
        assertEquals("", PdfReader.counter(0, 0))
    }
}
