package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdsTest {

    private fun engine(vararg lines: String) = Ads.parse(lines.asSequence())

    @Test
    fun hostRuleStopsTheWholeSite() {
        val ads = engine("||ads.example.com^")
        assertTrue(ads.blocks("https://ads.example.com/banner.js", "news.test", "script"))
        assertTrue(ads.blocks("https://cdn.ads.example.com/x.png", "news.test", "image"))
    }

    @Test
    fun thePageItselfIsNeverBlocked() {
        val ads = engine("||news.test^")
        assertFalse(ads.blocks("https://news.test/index.html", "news.test", "document"))
    }

    @Test
    fun exceptionRulesWin() {
        val ads = engine("||ads.example.com^", "@@||ads.example.com/allowed^")
        assertFalse(ads.blocks("https://ads.example.com/allowed/x.js", "news.test", "script"))
        assertTrue(ads.blocks("https://ads.example.com/other/x.js", "news.test", "script"))
    }

    @Test
    fun resourceTypesAreRespected() {
        val ads = engine("||example.com^\$image")
        assertTrue(ads.blocks("https://example.com/a.png", "news.test", "image"))
        assertFalse(ads.blocks("https://example.com/a.js", "news.test", "script"))
    }

    @Test
    fun thirdPartyRulesOnlyHitOtherSites() {
        val ads = engine("||tracker.test^\$third-party")
        assertTrue(ads.blocks("https://tracker.test/p.gif", "news.test", "image"))
        assertFalse(ads.blocks("https://tracker.test/p.gif", "tracker.test", "image"))
    }

    @Test
    fun domainRulesAndTheirExceptions() {
        val ads = engine("||metrics.test^\$domain=news.test", "||metrics.test^\$domain=~sport.test")
        // The first rule names one site, the second blocks everywhere except one.
        assertTrue(ads.blocks("https://metrics.test/a.js", "news.test", "script"))
        assertTrue(ads.blocks("https://metrics.test/a.js", "other.test", "script"))
        assertFalse(ads.blocks("https://metrics.test/a.js", "sport.test", "script"))
    }

    @Test
    fun wildcardsAndSeparators() {
        val ads = engine("*/advert/*", "||example.com/banner^")
        assertTrue(ads.blocks("https://cdn.test/advert/1.jpg", "news.test", "image"))
        assertTrue(ads.blocks("https://example.com/banner?x=1", "news.test", "xmlhttprequest"))
        assertFalse(ads.blocks("https://example.com/banners", "news.test", "xmlhttprequest"))
    }

    @Test
    fun cosmeticAndUnknownRulesAreDropped() {
        assertNull(Ads.parseLine("example.com##.ad"))
        assertNull(Ads.parseLine("example.com#@#.ad"))
        assertNull(Ads.parseLine("! a comment"))
        assertNull(Ads.parseLine("||example.com^\$somethingWeDoNotKnow"))
        assertNull(Ads.parseLine(""))
    }

    @Test
    fun rulesSurviveBeingWrittenAndReadAgain() {
        val first = engine("||ads.example.com^", "*/advert/*", "@@||ads.example.com/ok^")
        val second = Ads.parse(first.dump().asSequence())
        assertEquals(first.size, second.size)
        assertTrue(second.blocks("https://ads.example.com/x.js", "news.test", "script"))
    }

    @Test
    fun anEmptyEngineBlocksNothing() {
        val ads = engine()
        assertEquals(0, ads.size)
        assertFalse(ads.blocks("https://ads.example.com/x.js", "news.test", "script"))
    }

    @Test
    fun aRuleIsFoundByAWordItMustContain() {
        assertEquals("banner", Ads.tokenOf("/banner/ad"))
        assertEquals("example", Ads.tokenOf("||ads.example.com^"))
        // A word next to a wildcard, or at an end that is not anchored, may
        // be part of a longer word in the address.
        assertNull(Ads.tokenOf("banner*"))
        assertEquals("advert", Ads.tokenOf("*/advert/*"))
        assertNull(Ads.tokenOf("ad"))
        assertEquals("tracking", Ads.tokenOf("|https://x.test/tracking|"))
    }

    @Test
    fun wordIndexedRulesStillMatch() {
        val ads = engine("/advert/*", "-banner-ad.", "||cdn.test/promo/*\$image", "@@||cdn.test/promo/ok\$image")
        assertTrue(ads.blocks("https://site.test/advert/x.js", "news.test", "script"))
        assertTrue(ads.blocks("https://site.test/img/top-banner-ad.png", "news.test", "image"))
        assertTrue(ads.blocks("https://cdn.test/promo/a.jpg", "news.test", "image"))
        assertFalse(ads.blocks("https://cdn.test/promo/ok.jpg", "news.test", "image"))
        assertFalse(ads.blocks("https://site.test/adverts/x.js", "news.test", "script"))
    }

    @Test
    fun anExceptionWinsWhateverOrderTheListsCameIn() {
        val ads = engine("@@||ads.example.com/allowed/", "||ads.example.com^")
        assertFalse(ads.blocks("https://ads.example.com/allowed/x.js", "news.test", "script"))
        assertTrue(ads.blocks("https://ads.example.com/other/x.js", "news.test", "script"))
    }

    @Test
    fun popupRulesOnlyStopWindows() {
        val ads = engine("||popads.test^\$popup", "||adserver.test^", "||cdn.test/img/*\$image")
        assertFalse(ads.blocks("https://popads.test/script.js", "news.test", "script"))
        assertTrue(ads.blocksPopup("https://popads.test/landing", "news.test"))
        assertTrue(ads.blocksPopup("https://www.adserver.test/click", "news.test"))
        assertFalse(ads.blocksPopup("https://cdn.test/img/x", "news.test"))
        assertFalse(ads.blocksPopup("https://friend.test/", "news.test"))
        assertFalse(ads.blocksPopup("https://popads.test/landing", "popads.test"))
    }
}
