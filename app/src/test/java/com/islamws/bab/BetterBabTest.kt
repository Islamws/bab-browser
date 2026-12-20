package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class BetterBabTest {

    private val release = """
        {"tag_name":"apk","assets":[
          {"name":"bab-1.0.137.apk","browser_download_url":"https://github.com/Islamws/bab-browser/releases/download/apk/bab-1.0.137.apk"},
          {"name":"bab-1.0.138.apk","browser_download_url":"https://github.com/Islamws/bab-browser/releases/download/apk/bab-1.0.138.apk"},
          {"name":"bab.apk","browser_download_url":"https://github.com/Islamws/bab-browser/releases/download/apk/bab.apk"},
          {"name":"bab-apk.zip","browser_download_url":"https://github.com/Islamws/bab-browser/releases/download/apk/bab-apk.zip"}
        ]}
    """.trimIndent()

    @Test
    fun theNewestNumberedBuildIsOffered() {
        val found = Updater.pick(release)!!
        assertEquals(138, found.build)
        assertTrue(found.url.endsWith("bab-1.0.138.apk"))
        assertTrue(Updater.isNewer(137, found))
        assertFalse(Updater.isNewer(138, found))
        assertFalse(Updater.isNewer(139, found))
    }

    @Test
    fun aBuildPublishedOnlyAsAZipIsFetchedAsTheLatestApk() {
        val zipOnly = """{"assets":[{"name":"bab-1.0.136.zip","browser_download_url":"https://x/bab-1.0.136.zip"},
            {"name":"bab.apk","browser_download_url":"https://x/bab.apk"}]}"""
        val found = Updater.pick(zipOnly)!!
        assertEquals(136, found.build)
        assertEquals("https://x/bab.apk", found.url)
        assertNull(Updater.pick("""{"assets":[]}"""))
        assertNull(Updater.pick("not json"))
    }

    @Test
    fun anUpdateIsAskedForTwiceADayAtMost() {
        val hour = 60L * 60 * 1000
        assertTrue(Updater.due(0L, 100 * hour))
        assertFalse(Updater.due(10 * hour, 15 * hour))
        assertTrue(Updater.due(10 * hour, 22 * hour))
        assertTrue(Updater.due(50 * hour, 10 * hour))
    }

    @Test
    fun httpIsTriedOverHttpsWhereItCanBe() {
        assertEquals("https://example.com/a?b=1", HttpsFirst.upgrade("http://example.com/a?b=1", emptySet()))
        assertEquals("https://www.site.org", HttpsFirst.upgrade("http://www.site.org", emptySet()))
        assertNull(HttpsFirst.upgrade("https://example.com/", emptySet()))
        assertNull(HttpsFirst.upgrade("http://192.168.1.1/", emptySet()))
        assertNull(HttpsFirst.upgrade("http://localhost/", emptySet()))
        assertNull(HttpsFirst.upgrade("http://router.local/", emptySet()))
        assertNull(HttpsFirst.upgrade("http://example.com:8080/", emptySet()))
        assertNull(HttpsFirst.upgrade("http://example.com/", setOf("example.com")))
        assertEquals("example.com", HttpsFirst.hostOf("https://Example.com:443/x"))
    }

    @Test
    fun aPageIsTranslatedInPlaceAndComesBack() {
        val there = Translate.urlFor("https://en.wikipedia.org/wiki/Cairo?a=1#History", "ar")!!
        assertEquals(
            "https://en-wikipedia-org.translate.goog/wiki/Cairo?a=1&_x_tr_sl=auto&_x_tr_tl=ar&_x_tr_hl=ar&_x_tr_pto=wapp#History",
            there
        )
        assertTrue(Translate.isTranslated(there))
        assertEquals("https://en.wikipedia.org/wiki/Cairo?a=1#History", Translate.originalOf(there))
        val dashed = Translate.urlFor("https://my-site.example.com/", "ar")!!
        assertTrue(dashed.startsWith("https://my--site-example-com.translate.goog/"))
        assertEquals("https://my-site.example.com/", Translate.originalOf(dashed))
        assertNull(Translate.originalOf("https://example.com/"))
        assertNull(Translate.urlFor("about:blank", "ar"))
    }

    @Test
    fun onlyTabsLeftAloneAreSleptAndNeverTheOneHeIsOn() {
        val now = TabSleep.AFTER_MS * 10
        val old = now - TabSleep.AFTER_MS - 1
        val tabs = listOf(
            TabSleep.Candidate(1, current = true, sound = false, asleep = false, hasPage = true, lastSeen = old),
            TabSleep.Candidate(2, current = false, sound = false, asleep = false, hasPage = true, lastSeen = old),
            TabSleep.Candidate(3, current = false, sound = true, asleep = false, hasPage = true, lastSeen = old),
            TabSleep.Candidate(4, current = false, sound = false, asleep = true, hasPage = true, lastSeen = old),
            TabSleep.Candidate(5, current = false, sound = false, asleep = false, hasPage = false, lastSeen = old),
            TabSleep.Candidate(6, current = false, sound = false, asleep = false, hasPage = true, lastSeen = now - 1000)
        )
        assertEquals(listOf(2), TabSleep.toSleep(tabs, now))
        assertEquals(listOf(2, 6), TabSleep.toSleep(tabs, now, all = true))
    }

    @Test
    fun aPageSavedAgainMovesToTheTop() {
        val a = ReadLater.Item("https://a", "A", 1, null)
        val b = ReadLater.Item("https://b", "B", 2, "<p>b</p>")
        val again = ReadLater.Item("https://a", "A2", 3, "<p>a</p>")
        val list = ReadLater.merged(ReadLater.merged(listOf(a), b), again)
        assertEquals(listOf("https://a", "https://b"), list.map { it.url })
        assertEquals("A2", list[0].title)
        val many = (1..150).fold(emptyList<ReadLater.Item>()) { acc, i ->
            ReadLater.merged(acc, ReadLater.Item("https://p/$i", "", i.toLong(), null))
        }
        assertEquals(ReadLater.KEEP, many.size)
        assertEquals("https://p/150", many[0].url)
    }

    @Test
    fun theCookieRulesNameOnlyConsentTools() {
        val js = CookieBanners.JS
        assertTrue(js.contains("#onetrust-consent-sdk"))
        assertTrue(js.contains("display:none!important"))
        assertFalse(CookieBanners.SELECTORS.any { it == "body" || it == "html" || it == "div" })
    }
}
