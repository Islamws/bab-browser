package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PasteLinksTest {

    @Test
    fun oneAddressPerLineIsRead() {
        val read = PasteLinks.read("https://a.example/one.mp4\nhttps://b.example/two.zip")
        assertEquals(2, read.links.size)
        assertEquals(0, read.duplicates)
    }

    @Test
    fun theSameAddressTwiceIsOne() {
        val read = PasteLinks.read("https://a.example/one.mp4\nhttps://a.example/one.mp4")
        assertEquals(1, read.links.size)
        assertEquals(1, read.duplicates)
    }

    @Test
    fun anAddressHeAlreadyHasIsSkipped() {
        val read = PasteLinks.read("https://a.example/one.mp4", listOf("http://www.a.example/one.mp4"))
        assertEquals(0, read.links.size)
        assertEquals(1, read.duplicates)
    }

    @Test
    fun aLineThatIsNotALinkIsCountedNotFatal() {
        val read = PasteLinks.read("hello\nhttps://a.example/x.mp4")
        assertEquals(1, read.links.size)
        assertEquals(1, read.rejected)
    }

    @Test
    fun blankLinesAreIgnored() {
        val read = PasteLinks.read("\n\n  \nhttps://a.example/x.mp4\n\n")
        assertEquals(1, read.links.size)
        assertEquals(0, read.rejected)
    }

    @Test
    fun theSummarySaysWhatItUnderstood() {
        val read = PasteLinks.read("https://a.example/1.mp4\nhttps://a.example/1.mp4\nnope")
        val summary = PasteLinks.summary(read)
        assertTrue(summary.contains("1 link"))
        assertTrue(summary.contains("1 already here"))
        assertTrue(summary.contains("1 line is not a link"))
    }
}
