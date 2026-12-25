package com.islamws.bab

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Full history, clearing only a search, closing old tabs, clean links, and the pull guard. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class OsirisIdeasTest {

    private fun app(): Application = ApplicationProvider.getApplicationContext()

    @Test
    fun historyGoesPastFiveHundredAPageAtATime() {
        val db = Db.get(app())
        db.clearHistory()
        for (i in 0 until 650) db.addHistory("https://example.com/page$i", "Page $i")
        assertEquals(650, db.countHistory())
        val first = db.history(HistoryPaging.PAGE, 0)
        val all = ArrayList(first)
        var offset = first.size
        while (true) {
            val more = db.history(HistoryPaging.PAGE, offset)
            if (more.isEmpty()) break
            all.addAll(more); offset += more.size
        }
        assertEquals(650, all.map { it.url }.toSet().size)
        assertTrue(all.any { it.url == "https://example.com/page0" })
    }

    @Test
    fun clearingASearchLeavesTheRestOfHistory() {
        val db = Db.get(app())
        db.clearHistory()
        db.addHistory("https://www.youtube.com/watch?v=1", "Song")
        db.addHistory("https://www.youtube.com/watch?v=2", "Other song")
        db.addHistory("https://news.example.com/", "News")
        assertEquals(2, db.countHistory("youtube"))
        db.deleteHistoryMatching("youtube")
        assertEquals(1, db.countHistory())
        assertEquals("https://news.example.com/", db.history().single().url)
        assertEquals(0, db.deleteHistoryMatching(""))
        assertEquals(1, db.countHistory())
        // A quote in the search does not break it.
        assertEquals(0, db.searchHistory("it's").size)
    }

    @Test
    fun cleanLinksDropOnlyTracking() {
        assertEquals("https://example.com/a?id=5#top",
            LinkCleaner.clean("https://example.com/a?utm_source=fb&id=5&fbclid=XYZ#top"))
        assertEquals("https://example.com/a", LinkCleaner.clean("https://example.com/a?utm_medium=x&gclid=1"))
        assertEquals("https://www.youtube.com/watch?v=abc&t=30",
            LinkCleaner.clean("https://www.youtube.com/watch?v=abc&si=Qw12&t=30"))
        // "si" and "t" mean something on other sites, so they stay there.
        assertEquals("https://shop.example/item?si=1&t=2", LinkCleaner.clean("https://shop.example/item?si=1&t=2"))
        assertEquals("https://x.com/user/status/1", LinkCleaner.clean("https://x.com/user/status/1?s=20&t=abc"))
        assertEquals("not a link ?utm_source=1", LinkCleaner.clean("not a link ?utm_source=1"))
        assertEquals("https://example.com/", LinkCleaner.clean("https://example.com/"))
    }

    @Test
    fun cleanLinksAreOffUnlessTurnedOn() {
        Prefs.init(app())
        assertFalse(Prefs.cleanLinks)
        val link = "https://example.com/?utm_source=x"
        assertEquals(link, LinkCleaner.forSharing(link))
        Prefs.cleanLinks = true
        assertEquals("https://example.com/", LinkCleaner.forSharing(link))
        Prefs.cleanLinks = false
    }

    @Test
    fun oldTabsCloseOnlyWhenAskedAndNeverTheOnesThatMatter() {
        val day = 24L * 60 * 60 * 1000
        val now = 100 * day
        val tabs = listOf(
            TabAutoClose.Candidate(1, current = true, pinned = false, sound = false, lastSeen = now - 40 * day),
            TabAutoClose.Candidate(2, current = false, pinned = true, sound = false, lastSeen = now - 40 * day),
            TabAutoClose.Candidate(3, current = false, pinned = false, sound = true, lastSeen = now - 40 * day),
            TabAutoClose.Candidate(4, current = false, pinned = false, sound = false, lastSeen = now - 8 * day),
            TabAutoClose.Candidate(5, current = false, pinned = false, sound = false, lastSeen = now - 2 * day),
            TabAutoClose.Candidate(6, current = false, pinned = false, sound = false, lastSeen = 0L)
        )
        assertEquals(emptyList<Int>(), TabAutoClose.toClose(tabs, now, 0))
        assertEquals(listOf(4), TabAutoClose.toClose(tabs, now, 7))
        assertEquals(emptyList<Int>(), TabAutoClose.toClose(tabs, now, 14))
        Prefs.init(app())
        assertEquals(0, Prefs.autoCloseTabsDays)
        assertEquals(listOf(1L, 0L, 3L), TabAutoClose.parse(TabAutoClose.format(listOf(1L, 0L, 3L)), 3))
        assertEquals(null, TabAutoClose.parse("1,2", 3))
    }

    @Test
    fun aPullInsideAScrolledListDoesNotReload() {
        assertTrue(PullGuard.ready(0, pulledPastTop = true, innerScrolled = false))
        assertFalse(PullGuard.ready(0, pulledPastTop = true, innerScrolled = true))
        assertFalse(PullGuard.ready(0, pulledPastTop = false, innerScrolled = false))
        assertTrue(WebScripts.PULL_GUARD_JS.contains("composedPath"))
        assertTrue(WebScripts.PULL_GUARD_JS.contains("BabPull.postMessage('1')"))
        val main = File("src/main/java/com/islamws/bab/MainActivity.kt").readText()
        assertTrue(main.contains("wirePull(web)"))
    }
}
