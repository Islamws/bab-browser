package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrismIdeasTest {

    @Test
    fun ifRangePrefersAStrongEtagThenTheDate() {
        assertEquals("\"abc\"", Validators.ifRange(Validators.Seen("\"abc\"", "Mon, 01 Jan 2026 00:00:00 GMT")))
        assertEquals("Mon, 01 Jan 2026 00:00:00 GMT", Validators.ifRange(Validators.Seen("W/\"abc\"", "Mon, 01 Jan 2026 00:00:00 GMT")))
        assertNull(Validators.ifRange(Validators.Seen(null, null)))
        assertNull(Validators.ifRange(null))
    }

    @Test
    fun aChangedFileIsToldByItsEtagOrElseItsDate() {
        val before = Validators.Seen("\"v1\"", "Mon, 01 Jan 2026 00:00:00 GMT")
        assertFalse(Validators.changed(before, Validators.Seen("\"v1\"", "Tue, 02 Jan 2026 00:00:00 GMT")))
        assertTrue(Validators.changed(before, Validators.Seen("\"v2\"", null)))
        assertFalse(Validators.changed(before, Validators.Seen("W/\"v1\"", null)))
        assertTrue(Validators.changed(Validators.Seen(null, "a"), Validators.Seen(null, "b")))
        assertFalse(Validators.changed(null, Validators.Seen("\"x\"", null)))
        assertFalse(Validators.changed(before, Validators.Seen(null, null)))
    }

    @Test
    fun spaceKeepsAMarginAndUnknownFreeSpaceIsNoBar() {
        assertEquals(700L, Space.needed(1000L, 300L))
        assertEquals(0L, Space.needed(1000L, 2000L))
        assertTrue(Space.enough(Space.MARGIN + 700L, 700L))
        assertFalse(Space.enough(Space.MARGIN + 699L, 700L))
        assertTrue(Space.enough(-1L, 700L))
        assertTrue(Space.enough(0L, 0L))
    }

    @Test
    fun digestMatchesTheRfcExample() {
        val challenge = DigestAuth.parse(
            "Digest realm=\"testrealm@host.com\", qop=\"auth,auth-int\", " +
                "nonce=\"dcd98b7102dd2f0e8b11d0f600bfb0c093\", opaque=\"5ccc069c403ebaf9f0171e9517f40e41\""
        )!!
        assertEquals("auth", challenge.qop)
        val header = DigestAuth.header("Mufasa", "Circle Of Life", "GET", "/dir/index.html", challenge, 1, "0a4f113b")
        assertTrue(header, header.contains("response=\"6629fae49393a05397450978507c4ef1\""))
        assertTrue(header.contains("nc=00000001"))
        assertTrue(header.contains("opaque=\"5ccc069c403ebaf9f0171e9517f40e41\""))
        assertNull(DigestAuth.parse("Basic realm=\"x\""))
        assertEquals("/a/b?c=1", DigestAuth.uriOf("https://h.com/a/b?c=1"))
        assertEquals("/", DigestAuth.uriOf("https://h.com"))
    }

    @Test
    fun lettersExpandLikeNumbersAndMultiply() {
        assertEquals(listOf("pa.jpg", "pb.jpg", "pc.jpg"), PasteLinks.expand("p[a-c].jpg"))
        assertEquals(listOf("C", "B", "A"), PasteLinks.expand("[C-A]"))
        assertEquals(listOf("a1", "a2", "b1", "b2"), PasteLinks.expand("[a-b][1-2]"))
        assertEquals(listOf("x[a-Z]"), PasteLinks.expand("x[a-Z]"))
        assertEquals(listOf("p01", "p02"), PasteLinks.expand("p[01-02]"))
    }

    @Test
    fun aNewLinkCarriesOnOnlyWhenItIsTheSameSize() {
        assertEquals(LinkProbe.Verdict.SAME_FILE, LinkProbe.verdict(100L, 100L))
        assertEquals(LinkProbe.Verdict.SAME_FILE, LinkProbe.verdict(0L, 100L))
        assertEquals(LinkProbe.Verdict.OTHER_SIZE, LinkProbe.verdict(100L, 101L))
        assertEquals(LinkProbe.Verdict.NO_ANSWER, LinkProbe.verdict(100L, -1L))
        assertEquals(12345L, LinkProbe.totalOf("bytes 0-0/12345"))
        assertEquals(-1L, LinkProbe.totalOf("bytes 0-0/*"))
    }

    @Test
    fun onlyOneCopiedFileLinkIsOfferedAndOnlyOnce() {
        assertEquals("https://a.com/x.zip", ClipOffer.pick(" https://a.com/x.zip ", ""))
        assertNull(ClipOffer.pick("https://a.com/x.zip", "https://a.com/x.zip"))
        assertNull(ClipOffer.pick("https://a.com/page", ""))
        assertNull(ClipOffer.pick("look https://a.com/x.zip", ""))
        assertNull(ClipOffer.pick(null, ""))
    }

    @Test
    fun theCrawlerFindsLinksAndTellsFilesFromPages() {
        val html = """<a href="/docs/a.pdf">a</a> <a href='b.html'>b</a> <img src="//cdn.x.com/p.jpg">
            <img srcset="s1.png 1x, s2.png 2x"> <a href="#top">t</a> <a href="mailto:x@y.z">m</a>
            <a href="javascript:void(0)">j</a> <a href="https://x.com/f.zip?dl=1#frag">z</a>"""
        val links = Crawler.links(html, "https://x.com/dir/index.html")
        assertTrue(links.contains("https://x.com/docs/a.pdf"))
        assertTrue(links.contains("https://x.com/dir/b.html"))
        assertTrue(links.contains("https://cdn.x.com/p.jpg"))
        assertTrue(links.contains("https://x.com/dir/s2.png"))
        assertTrue(links.contains("https://x.com/f.zip?dl=1"))
        assertFalse(links.any { it.contains("mailto") || it.contains("javascript") || it.endsWith("#top") })
        assertEquals(Crawler.DOCUMENTS, Crawler.kind("https://x.com/docs/a.pdf"))
        assertEquals(Crawler.ARCHIVES, Crawler.kind("https://x.com/f.zip?dl=1"))
        assertTrue(Crawler.isPage("https://x.com/dir/b.html"))
        assertTrue(Crawler.isPage("https://x.com/dir/"))
        assertFalse(Crawler.isPage("https://x.com/a.pdf"))
        assertTrue(Crawler.sameSite("https://cdn.x.com/p.jpg", "https://www.x.com/"))
        assertFalse(Crawler.sameSite("https://y.com/p.jpg", "https://x.com/"))
        assertEquals(setOf("pdf", "zip", "mp3"), Crawler.endings("pdf, .zip mp3"))
        assertTrue(Crawler.wanted("https://x.com/a.pdf", setOf(Crawler.DOCUMENTS), emptySet()))
        assertFalse(Crawler.wanted("https://x.com/a.pdf", setOf(Crawler.IMAGES), emptySet()))
        assertTrue(Crawler.wanted("https://x.com/a.pdf", emptySet(), setOf("pdf")))
    }
}
