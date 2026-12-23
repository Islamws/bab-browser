package com.islamws.bab

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A backup has to survive the trip: what he exports has to come back on another
 * phone with the same addresses and titles.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class BackupTest {

    private fun app(): Application = ApplicationProvider.getApplicationContext()

    @Test
    fun whatIsExportedCanBeImportedAgain() {
        val db = Db.get(app())
        db.addBookmark("https://example.com/one", "First")
        db.addHistory("https://example.com/two", "Second")

        val text = Backup.export(db)
        assertTrue(text, text.contains("\"app\": \"bab\""))
        assertTrue(text, text.contains("https://example.com/one"))
        assertTrue(text, text.contains("https://example.com/two"))

        val (bookmarks, history) = Backup.import(db, text)
        assertTrue("nothing was imported", bookmarks >= 1 && history >= 1)
        assertTrue(db.bookmarks().any { it.url == "https://example.com/one" })
        assertTrue(db.history().any { it.url == "https://example.com/two" })
    }

    @Test
    fun aFileThatIsNotABackupIsRefused() {
        val db = Db.get(app())
        var refused = false
        try {
            Backup.import(db, "this is not json")
        } catch (e: Throwable) {
            refused = true
        }
        assertTrue("a bad file should be refused, not half imported", refused)
    }

    @Test
    fun theFileNameSaysWhatItIsAndWhen() {
        val name = Backup.fileName()
        assertTrue(name, name.startsWith("bab-backup-"))
        assertTrue(name, name.endsWith(".json"))
    }

    @Test
    fun theSavedSitesAreComparedWithoutWwwOrPort() {
        assertTrue(Passwords.matches("example.com", "www.example.com"))
        assertTrue(Passwords.matches("Example.COM", "example.com:443"))
        assertTrue(!Passwords.matches("example.com", "other.com"))
        assertEquals("example.com", Passwords.site("www.Example.com:8080"))
    }

    @Test
    fun aChromeBookmarksFileImportsAsBookmarks() {
        val db = Db.get(app())
        val text = """
            <!DOCTYPE NETSCAPE-Bookmark-file-1>
            <DL><p>
                <DT><H3>Bar</H3>
                <DL><p>
                    <DT><A HREF="https://imported.example/page" ADD_DATE="1700000000">Imported</A>
                    <DT><A HREF="javascript:alert(1)">Never</A>
                </DL><p>
            </DL>
        """.trimIndent()
        val (bookmarks, history) = Backup.import(db, text)
        assertEquals(1, bookmarks)
        assertEquals(0, history)
        assertTrue(db.bookmarks().any { it.url == "https://imported.example/page" })
        assertTrue(db.bookmarks().none { it.url.startsWith("javascript:") })
    }

    @Test
    fun aBackupCannotSmuggleInAScriptBookmark() {
        val db = Db.get(app())
        val text = """{"app":"bab","version":1,"bookmarks":[
            {"url":"https://safe.example/","title":"Safe"},
            {"url":"javascript:alert(1)","title":"Trap"},
            {"url":"file:///etc/passwd","title":"Trap"}
        ],"history":[{"url":"https://safe.example/seen","title":"Seen"}]}"""
        val (bookmarks, history) = Backup.import(db, text)
        assertEquals(1, bookmarks)
        assertEquals(1, history)
        assertTrue(db.bookmarks().none { it.title == "Trap" })
    }
}
