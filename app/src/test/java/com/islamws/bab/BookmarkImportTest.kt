package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The bookmark file Chrome and Firefox export has to come in whole: folders,
 * dates and Arabic titles, with the dangerous leftovers of the other browser
 * left behind.
 */
class BookmarkImportTest {

    private val chromeExport = """
        <!DOCTYPE NETSCAPE-Bookmark-file-1>
        <META HTTP-EQUIV="Content-Type" CONTENT="text/html; charset=UTF-8">
        <TITLE>Bookmarks</TITLE>
        <H1>Bookmarks</H1>
        <DL><p>
            <DT><H3 ADD_DATE="1700000000">Bookmarks bar</H3>
            <DL><p>
                <DT><A HREF="https://example.com/one" ADD_DATE="1700000100">First &amp; best</A>
                <DT><H3>أخبار</H3>
                <DL><p>
                    <DT><A HREF="https://news.example/&#x627;لأهرام" ADD_DATE="1700000200">الأهرام</A>
                </DL><p>
                <DT><A HREF="javascript:alert(1)">Bookmarklet</A>
                <DT><A HREF="place:sort=8">Most visited</A>
                <DT><A HREF="file:///etc/passwd">A file</A>
            </DL><p>
            <DT><A HREF="https://example.com/one">The same one again</A>
            <DT><A HREF='https://example.org/two'>Second</A>
        </DL>
    """.trimIndent()

    @Test
    fun aChromeExportIsReadWhole() {
        assertTrue(BookmarkImport.looksLikeNetscape(chromeExport))
        val bookmarks = BookmarkImport.parse(chromeExport)
        assertEquals(bookmarks.toString(), 3, bookmarks.size)

        val first = bookmarks[0]
        assertEquals("https://example.com/one", first.url)
        assertEquals("First & best", first.title)
        assertEquals(listOf("Bookmarks bar"), first.folder)
        assertEquals(1700000100000L, first.addedAt)

        val news = bookmarks[1]
        assertEquals("الأهرام", news.title)
        assertEquals(listOf("Bookmarks bar", "أخبار"), news.folder)

        assertEquals("https://example.org/two", bookmarks[2].url)
        assertEquals(emptyList<String>(), bookmarks[2].folder)
    }

    @Test
    fun onlyWebAddressesComeIn() {
        val urls = BookmarkImport.parse(chromeExport).map { it.url }
        assertFalse(urls.toString(), urls.any { it.startsWith("javascript:") })
        assertFalse(urls.toString(), urls.any { it.startsWith("place:") })
        assertFalse(urls.toString(), urls.any { it.startsWith("file:") })
    }

    @Test
    fun aFileThatIsNotBookmarksGivesNothing() {
        assertFalse(BookmarkImport.looksLikeNetscape("{\"app\": \"bab\"}"))
        assertEquals(emptyList<BookmarkImport.Bookmark>(), BookmarkImport.parse("hello"))
        assertEquals(emptyList<BookmarkImport.Bookmark>(), BookmarkImport.parse(""))
    }

    @Test
    fun entitiesAndBareTitlesAreRead() {
        val text = """
            <!DOCTYPE NETSCAPE-Bookmark-file-1>
            <DL><p>
                <DT><A HREF="https://example.com/?a=1&amp;b=2">Tom &lt;Jerry&gt; &#39;cartoon&#39;</A>
                <DT><A HREF="https://example.com/bare"></A>
            </DL>
        """.trimIndent()
        val bookmarks = BookmarkImport.parse(text)
        assertEquals(2, bookmarks.size)
        assertEquals("https://example.com/?a=1&b=2", bookmarks[0].url)
        assertEquals("Tom <Jerry> 'cartoon'", bookmarks[0].title)
        assertEquals("https://example.com/bare", bookmarks[1].title)
    }
}
