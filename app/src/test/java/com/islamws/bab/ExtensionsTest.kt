package com.islamws.bab

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * An extension reads its header the way user script sites write it, runs only
 * on the sites it names, and is kept, switched and removed by its own id.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class ExtensionsTest {

    private fun app(): Application = ApplicationProvider.getApplicationContext()

    private val sample = """
        // ==UserScript==
        // @name         Wide reader
        // @name:ar      قارئ عريض
        // @namespace    example.test
        // @description  Makes articles wider
        // @version      2.1
        // @match        https://*.example.com/articles/*
        // @include      http*://news.test/*
        // @exclude      *://*.example.com/articles/private*
        // @run-at       document-start
        // @grant        GM_addStyle
        // @grant        GM_xmlhttpRequest
        // @require      https://cdn.test/lib.js
        // ==/UserScript==
        GM_addStyle('article{max-width:none}');
    """.trimIndent()

    @Before
    fun clean() {
        File(app().filesDir, "extensions.json").delete()
        Extensions.forget()
    }

    @Test
    fun theHeaderIsReadAsWritten() {
        val meta = Extensions.parse(sample)
        assertEquals("Wide reader", meta.name)
        assertEquals("example.test", meta.namespace)
        assertEquals("Makes articles wider", meta.description)
        assertEquals("2.1", meta.version)
        assertEquals(listOf("https://*.example.com/articles/*"), meta.matches)
        assertEquals(listOf("http*://news.test/*"), meta.includes)
        assertEquals(1, meta.excludes.size)
        assertEquals(Extensions.RUN_START, meta.runAt)
        assertEquals(listOf("https://cdn.test/lib.js"), meta.requires)
        assertEquals(listOf("GM_xmlhttpRequest"), meta.missingGrants)
        assertFalse(meta.everySite)
    }

    @Test
    fun aScriptWithNoHeaderRunsEverywhereAtTheEnd() {
        val meta = Extensions.parse("document.body.style.background = 'red';")
        assertEquals("Untitled extension", meta.name)
        assertTrue(meta.everySite)
        assertEquals(Extensions.RUN_END, meta.runAt)
        assertTrue(Extensions.runsOn(meta, "https://anything.test/page"))
        assertEquals("Every site", Extensions.sitesLabel(meta))
    }

    @Test
    fun itRunsOnlyWhereItSays() {
        val meta = Extensions.parse(sample)
        assertTrue(Extensions.runsOn(meta, "https://www.example.com/articles/one"))
        assertTrue(Extensions.runsOn(meta, "https://example.com/articles/two?x=1"))
        assertTrue(Extensions.runsOn(meta, "http://news.test/today"))
        assertTrue(Extensions.runsOn(meta, "https://news.test/today"))
        // The match pattern says https only.
        assertFalse(Extensions.runsOn(meta, "http://example.com/articles/one"))
        assertFalse(Extensions.runsOn(meta, "https://example.com/videos/one"))
        assertFalse(Extensions.runsOn(meta, "https://notexample.com/articles/one"))
        assertFalse(Extensions.runsOn(meta, "https://evil.test/?u=https://example.com/articles/x"))
        // Excluded.
        assertFalse(Extensions.runsOn(meta, "https://www.example.com/articles/private-notes"))
    }

    @Test
    fun neverOutsideTheWeb() {
        val meta = Extensions.parse("// ==UserScript==\n// @match <all_urls>\n// ==/UserScript==\n")
        assertTrue(Extensions.runsOn(meta, "https://a.test/"))
        assertFalse(Extensions.runsOn(meta, "about:blank"))
        assertFalse(Extensions.runsOn(meta, "file:///sdcard/x.html"))
        assertFalse(Extensions.runsOn(meta, "javascript:alert(1)"))
        assertFalse(Extensions.runsOn(meta, null))
    }

    @Test
    fun matchPatternsBecomeRegularExpressions() {
        assertEquals("^https?://.*$", Extensions.matchPatternRegex("<all_urls>"))
        assertNull(Extensions.matchPatternRegex("not a pattern"))
        assertNull(Extensions.matchPatternRegex("ftp://example.com/*"))
        assertNull(Extensions.matchPatternRegex("https://ex*ample.com/*"))
        val re = Regex(Extensions.matchPatternRegex("*://*.test.org/*")!!)
        assertTrue(re.matches("https://test.org/"))
        assertTrue(re.matches("http://a.b.test.org/path"))
        assertTrue(re.matches("https://test.org:8080/path"))
        assertFalse(re.matches("https://test.org.evil.com/"))
    }

    @Test
    fun includesAcceptGlobsAndRegularExpressions() {
        val glob = Regex(Extensions.includeRegex("https://site.test/*/watch*")!!)
        assertTrue(glob.matches("https://site.test/a/watch?v=1"))
        assertFalse(glob.matches("https://site.test/watch"))
        val raw = Extensions.includeRegex("/^https:\\/\\/x\\.test\\/\\d+$/")!!
        assertTrue(Regex(raw).containsMatchIn("https://x.test/42"))
        assertNull(Extensions.includeRegex("/([unclosed/"))
    }

    @Test
    fun theWrappedScriptRunsOnceAndKeepsItsErrors() {
        val ext = Extensions.Extension("abc123", sample, true, "", "var lib = 1;", 0)
        val js = Extensions.wrap(ext)
        assertTrue(js.contains("__bab[\"abc123\"]"))
        assertTrue(js.contains("function GM_addStyle"))
        assertTrue(js.contains("var lib = 1;"))
        assertTrue(js.indexOf("var lib = 1;") < js.indexOf("GM_addStyle('article"))
        assertTrue(js.contains("catch (e)"))
    }

    @Test
    fun startAndEndScriptsArePickedSeparately() {
        val start = Extensions.Extension("s", sample, true, "", "", 0)
        val end = Extensions.Extension("e", "// ==UserScript==\n// @name End\n// ==/UserScript==\nvar x;", true, "", "", 0)
        val off = Extensions.Extension("o", "// ==UserScript==\n// @name Off\n// ==/UserScript==\nvar y;", false, "", "", 0)
        val list = listOf(start, end, off)
        val url = "https://www.example.com/articles/1"
        val atStart = Extensions.scriptFor(list, url, atStart = true)!!
        assertTrue(atStart.contains("\"s\""))
        assertFalse(atStart.contains("\"e\""))
        val atEnd = Extensions.scriptFor(list, url, atStart = false)!!
        assertTrue(atEnd.contains("\"e\""))
        assertFalse(atEnd.contains("\"o\""))
        assertNull(Extensions.scriptFor(list, "https://elsewhere.test/", atStart = true))
        val documentStart = Extensions.documentStartScript(list)!!
        assertTrue(documentStart.contains("window.top !== window"))
        assertTrue(documentStart.contains("\"s\""))
        assertFalse(documentStart.contains("\"e\""))
    }

    @Test
    fun installingKeepsSwitchesAndRemoves() {
        val before = Extensions.revision
        val ext = Extensions.install(app(), sample, "https://site.test/wide.user.js", "")
        assertNotNull(ext)
        assertTrue(Extensions.revision > before)
        assertEquals(1, Extensions.list(app()).size)

        // The same name and namespace again is an update, not a second copy.
        val newer = sample.replace("@version      2.1", "@version      2.2")
        val updated = Extensions.install(app(), newer, "", "")!!
        assertEquals(ext!!.id, updated.id)
        assertEquals("https://site.test/wide.user.js", updated.source)
        assertEquals(1, Extensions.list(app()).size)
        assertEquals("2.2", Extensions.list(app()).first().meta.version)

        assertTrue(Extensions.setEnabled(app(), ext.id, false))
        Extensions.forget()
        assertFalse(Extensions.list(app()).first().enabled)

        assertTrue(Extensions.delete(app(), ext.id))
        Extensions.forget()
        assertTrue(Extensions.list(app()).isEmpty())
    }

    @Test
    fun emptyOrHugeScriptsAreRefused() {
        assertNull(Extensions.install(app(), "   ", "", ""))
        assertNull(Extensions.install(app(), "x".repeat(Extensions.MAX_BYTES + 1), "", ""))
    }

    @Test
    fun userScriptAddressesAreRecognised() {
        assertTrue(Extensions.looksLikeScript("https://greasyfork.org/scripts/1/code/x.user.js"))
        assertTrue(Extensions.looksLikeScript("https://a.test/x.user.js?v=2#top"))
        assertFalse(Extensions.looksLikeScript("https://a.test/app.js"))
        assertFalse(Extensions.looksLikeScript("file:///sdcard/x.user.js"))
        assertFalse(Extensions.looksLikeScript(null))
    }

    @Test
    fun theReadyMadeOnesAreValid() {
        Extensions.STARTERS.forEach { (title, code) ->
            val meta = Extensions.parse(code)
            assertEquals(title, meta.name)
            assertTrue(meta.missingGrants.isEmpty())
            assertTrue(Extensions.runsOn(meta, "https://any.test/"))
        }
    }
}
