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
 * The suggestions under the address bar come from what he has already been to
 * and what he saved. This runs the real database, so a broken query is caught
 * on the build machine instead of while he is typing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class SuggestionsTest {

    private fun app(): Application = ApplicationProvider.getApplicationContext()

    @Test
    fun whatHeVisitedAndSavedComesBack() {
        val db = Db.get(app())
        db.addHistory("https://mycima.fly/series", "mycima سيمبا")
        db.addBookmark("https://mycima.fly/watch", "مشاهدة مسلسل")
        val found = db.suggest("mycima", 6)
        assertTrue("nothing came back", found.isNotEmpty())
        assertTrue(found.any { it.url == "https://mycima.fly/series" })
        assertTrue(found.any { it.url == "https://mycima.fly/watch" })
    }

    @Test
    fun oneAddressIsOfferedOnceEvenIfItIsInBothLists() {
        val db = Db.get(app())
        db.addHistory("https://example.com/page", "Example page")
        db.addBookmark("https://example.com/page", "Example page")
        val found = db.suggest("example.com", 6)
        assertEquals(1, found.count { it.url == "https://example.com/page" })
    }

    @Test
    fun oneLetterIsNotWorthASearch() {
        val db = Db.get(app())
        db.addHistory("https://example.com/page", "Example page")
        assertTrue(db.suggest("e", 6).isEmpty())
    }

    @Test
    fun theTitleIsReadableNotEncoded() {
        val db = Db.get(app())
        db.addHistory("https://mycima.fly/%D9%85%D8%B4%D8%A7%D9%87%D8%AF%D8%A9", "x")
        val found = db.suggest("mycima.fly", 6)
        assertTrue(found.isNotEmpty())
        val shown = Urls.displayName("x", Urls.host(found[0].url))
        assertTrue(shown.isNotEmpty())
        assertTrue(Urls.prettyReadable(found[0].url).contains("مشاهدة"))
    }
}
