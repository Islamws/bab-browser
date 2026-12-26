package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaGrabberTest {

    @Test
    fun `classifies streams videos audio images docs and archives`() {
        assertEquals(MediaGrabber.Kind.STREAM, MediaGrabber.classify("https://example.com/live/master.m3u8"))
        assertEquals(MediaGrabber.Kind.STREAM, MediaGrabber.classify("https://example.com/video.mpd?token=1"))
        assertEquals(MediaGrabber.Kind.VIDEO, MediaGrabber.classify("https://example.com/clip.mp4"))
        assertEquals(MediaGrabber.Kind.AUDIO, MediaGrabber.classify("https://example.com/song.mp3"))
        assertEquals(MediaGrabber.Kind.IMAGE, MediaGrabber.classify("https://example.com/pic.webp"))
        assertEquals(MediaGrabber.Kind.DOCUMENT, MediaGrabber.classify("https://example.com/book.pdf"))
        assertEquals(MediaGrabber.Kind.ARCHIVE, MediaGrabber.classify("https://example.com/backup.tar.gz"))
    }

    @Test
    fun `ignores non-http schemes tracking pixels and unknown pages`() {
        assertNull(MediaGrabber.classify("data:image/png;base64,abc"))
        assertNull(MediaGrabber.classify("javascript:void(0)"))
        assertNull(MediaGrabber.classify("https://example.com/favicon.ico"))
        assertNull(MediaGrabber.classify("https://example.com/spacer.gif"))
        assertNull(MediaGrabber.classify("https://example.com/about"))
    }

    @Test
    fun `parses double-quoted WebView JSON, resolves relative URLs, and deduplicates`() {
        val inner = """[
            {"u": "/media/clip.mp4", "t": "Clip"},
            {"u": "https://example.com/media/clip.mp4", "t": "Duplicate"},
            {"u": "https://cdn.example.com/cover.jpg", "t": "Cover"},
            {"u": "https://cdn.example.com/file.pdf", "t": "Manual"},
            {"u": "data:image/gif;base64,R0lGODlh", "t": "Inline"}
        ]"""
        val quoted = "\"" + inner.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "") + "\""
        val items = MediaGrabber.parse(quoted, "https://example.com/page/index.html")
        assertEquals(3, items.size)
        assertEquals("https://example.com/media/clip.mp4", items[0].url)
        assertEquals(MediaGrabber.Kind.VIDEO, items[0].kind)
        assertEquals(MediaGrabber.Kind.IMAGE, items[1].kind)
        assertEquals(MediaGrabber.Kind.DOCUMENT, items[2].kind)
        assertEquals(1, MediaGrabber.filter(items, MediaGrabber.Kind.DOCUMENT).size)
        assertEquals(3, MediaGrabber.filter(items, null).size)
    }

    @Test
    fun `handles empty or malformed input safely`() {
        assertTrue(MediaGrabber.parse(null, "https://example.com").isEmpty())
        assertTrue(MediaGrabber.parse("null", "https://example.com").isEmpty())
        assertTrue(MediaGrabber.parse("{bad", "https://example.com").isEmpty())
        assertNotNull(MediaGrabber.COLLECT_JS)
    }
}
