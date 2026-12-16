package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The hiding part of the lists: plain selectors only, per site or for every
 * site, with the lists' own exceptions and switches honoured.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class CosmeticTest {

    private fun cosmetic(vararg lines: String) = Cosmetic.parse(lines.asSequence())

    @Test
    fun genericAndSiteRulesAreKeptApart() {
        val c = cosmetic("##.ad-box", "news.test##.promo", "##div[id^=\"banner\"]")
        assertEquals(listOf(".ad-box", "div[id^=\"banner\"]"), c.generic.toList())
        assertEquals(listOf(".promo"), c.selectorsFor("news.test", false))
        assertEquals(listOf(".promo"), c.selectorsFor("www.sport.news.test", false))
        assertTrue(c.selectorsFor("other.test", false).isEmpty())
        assertEquals(listOf(".promo", ".ad-box", "div[id^=\"banner\"]"), c.selectorsFor("news.test", true))
    }

    @Test
    fun exceptionsWin() {
        val c = cosmetic("##.ad-box", "##.sponsor", "#@#.sponsor", "shop.test#@#.ad-box", "~blog.test##.side-ad")
        val here = c.selectorsFor("news.test", true)
        assertTrue(".ad-box" in here)
        assertFalse(".sponsor" in here)
        assertTrue(".side-ad" in here)
        assertFalse(".ad-box" in c.selectorsFor("shop.test", true))
        assertFalse(".side-ad" in c.selectorsFor("blog.test", true))
    }

    @Test
    fun switchesTurnHidingOff() {
        val c = cosmetic("##.ad-box", "news.test##.promo", "@@||news.test^\$generichide", "@@||bank.test^\$elemhide")
        assertEquals(listOf(".promo"), c.selectorsFor("news.test", true))
        assertFalse(c.genericOn("news.test"))
        assertTrue(c.selectorsFor("bank.test", true).isEmpty())
        assertTrue(c.genericOn("other.test"))
    }

    @Test
    fun onlyPlainSelectorsAreUsed() {
        val c = cosmetic(
            "news.test##.a:has-text(Sponsored)",
            "news.test##+js(set-constant, x, 1)",
            "news.test##^script:has-text(ad)",
            "news.test#?#.b:-abp-has(.c)",
            "news.test#\$#body { overflow: auto }",
            "news.test##.x { color: red }",
            "google.*##.ad",
            "news.test##.ok:has(> .ad)"
        )
        assertEquals(listOf(".ok:has(> .ad)"), c.selectorsFor("news.test", true))
    }

    @Test
    fun thePageScriptsCarryTheRules() {
        val c = cosmetic("##.ad-box", "news.test##.promo", "shop.test#@#.ad-box", "@@||quiet.test^\$generichide")
        val page = c.pageScript("news.test", withGeneric = false)
        assertNotNull(page)
        assertTrue(page!!.contains(".promo{display:none!important}"))
        assertFalse(page.contains(".ad-box"))
        assertNull(c.pageScript("other.test", withGeneric = false))

        val early = c.documentStartScript(setOf("www.off.test"))!!
        assertTrue(early.contains("window.top !== window"))
        assertTrue(early.contains("\".ad-box\""))
        assertTrue(early.contains("\"off.test\""))
        assertTrue(early.contains("\"quiet.test\""))
        assertTrue(early.contains("\"shop.test\""))
    }

    @Test
    fun linesSurviveBeingWrittenAndReadAgain() {
        val first = cosmetic("##.ad-box", "news.test##.promo", "#@#.ok", "@@||x.test^\$generichide", "||ads.test^")
        assertEquals(4, first.raw.size)
        val second = Cosmetic.parse(first.raw.asSequence())
        assertEquals(first.size, second.size)
        assertEquals(first.selectorsFor("news.test", true), second.selectorsFor("news.test", true))
    }
}
