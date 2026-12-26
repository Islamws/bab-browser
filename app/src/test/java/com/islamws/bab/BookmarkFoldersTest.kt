package com.islamws.bab

import android.app.Application
import android.content.Intent
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Bookmarks as tiles and in folders: the database, the rules, and the screen opening both ways. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class BookmarkFoldersTest {

    private fun app(): Application = ApplicationProvider.getApplicationContext()

    private fun fresh(): Db {
        val db = Db.get(app())
        db.bookmarksIn().forEach { db.removeBookmark(it.url) }
        db.clearHistory()
        return db
    }

    @Test
    fun foldersKeepTheirBookmarksAndRebookmarkingKeepsTheFolder() {
        val db = fresh()
        db.addBookmark("https://yallakora.com/", "Yallakora", "Football")
        db.addBookmark("https://en.wikipedia.org/wiki/Egypt", "Egypt")
        assertEquals(listOf("Football"), db.bookmarkFolders())
        assertEquals(1, db.bookmarksIn("Football").size)
        // Saving the same page again updates it, and it stays in its folder.
        db.addBookmark("https://yallakora.com/", "Yallakora live")
        assertEquals("Yallakora live", db.bookmarksIn("Football").single().title)
        db.setBookmarkFolder("https://en.wikipedia.org/wiki/Egypt", "Reading")
        db.renameBookmarkFolder("Reading", "Books")
        assertEquals(listOf("Books", "Football"), db.bookmarkFolders())
        db.renameBookmarkFolder("Books", "")
        assertEquals(listOf("Football"), db.bookmarkFolders())
        assertEquals(2, db.bookmarksIn().size)
    }

    @Test
    fun mostOpenedFollowsHistoryThenTheNewest() {
        val db = fresh()
        listOf("a", "b", "c", "d", "e").forEach { db.addBookmark("https://$it.example/", it.uppercase()) }
        repeat(3) { db.addHistory("https://c.example/", "C") }
        db.addHistory("https://a.example/", "A")
        val top = db.mostOpenedBookmarks(4).map { it.url }
        assertEquals("https://c.example/", top[0])
        assertEquals("https://a.example/", top[1])
        assertEquals(4, top.size)
        assertEquals(4, top.toSet().size)
    }

    @Test
    fun backupCarriesTheFolder() {
        val db = fresh()
        db.addBookmark("https://github.com/", "GitHub", "Work")
        val text = Backup.export(db)
        db.removeBookmark("https://github.com/")
        Backup.import(db, text)
        assertEquals("Work", db.bookmarksIn().single { it.url == "https://github.com/" }.folder)
    }

    @Test
    fun theLooksRules() {
        assertEquals("Y", BookmarkLook.letter("YouTube", "https://youtube.com"))
        assertEquals("G", BookmarkLook.letter("", "https://www.github.com/x"))
        assertEquals("Ancient Egypt", BookmarkLook.shortName("Ancient Egypt - Wikipedia", "https://w.org"))
        assertEquals(BookmarkLook.siteColour("https://youtube.com/a"), BookmarkLook.siteColour("https://www.youtube.com/b"))
        assertEquals(listOf("football", "Work"), BookmarkLook.folders(listOf("Work", "football"), listOf("WORK", " ")))
    }

    @Test
    fun theScreenOpensAsTilesAndAsFolders() {
        Prefs.init(app())
        val db = fresh()
        db.addBookmark("https://yallakora.com/", "Yallakora", "Football")
        Prefs.bookmarksView = BookmarkLook.TILES
        val intent = Intent(app(), BookmarksActivity::class.java)
            .putExtra(BookmarksActivity.EXTRA_PAGE_URL, "https://news.example/")
        var activity = Robolectric.buildActivity(BookmarksActivity::class.java, intent).setup().get()
        assertTrue(texts(activity.window.decorView).contains("Football"))
        Prefs.bookmarksView = BookmarkLook.FOLDERS
        activity = Robolectric.buildActivity(BookmarksActivity::class.java, intent).setup().get()
        val shown = texts(activity.window.decorView)
        assertTrue(shown.toString(), shown.contains("Bookmark this page"))
        assertTrue(shown.contains("All bookmarks"))
        Prefs.bookmarksView = BookmarkLook.TILES
    }

    private fun texts(v: android.view.View): List<String> = when (v) {
        is TextView -> listOf(v.text.toString())
        is android.view.ViewGroup -> (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
        else -> emptyList()
    }
}
