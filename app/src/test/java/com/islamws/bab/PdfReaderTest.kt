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
    fun theCounterSaysWhereHeIs() {
        assertEquals("1 / 20", PdfReader.counter(0, 20))
        assertEquals("20 / 20", PdfReader.counter(25, 20))
        assertEquals("", PdfReader.counter(0, 0))
    }
}
