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

/**
 * The parts of the new features that are plain rules: spaces and which tab
 * belongs where, a page that is already open, web app manifests, offline
 * pages, the full-page picture, reading aloud, "clear when Bab closes",
 * site permissions and text sizes, Markdown and going to a PDF page.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class NewFeaturesTest {

    private fun app(): Application = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        Prefs.init(app())
        Spaces.init(app())
        SiteText.init(app())
        SitePerms.init(app())
    }

    // ---- Spaces --------------------------------------------------------

    @Test
    fun withNoSpaceMadeEverythingIsMain() {
        assertEquals(listOf(Spaces.MAIN), Spaces.all().map { it.id })
        assertEquals(Spaces.MAIN, Spaces.current)
    }

    @Test
    fun spacesAreKeptAndMainCannotGo() {
        val work = Spaces.add("Work\tstuff\n", isolated = true)
        assertEquals("Work stuff", work.name)
        assertEquals("space_" + work.id, work.profile)
        assertEquals(2, Spaces.all().size)
        Spaces.rename(work.id, "Office")
        assertEquals("Office", Spaces.find(work.id).name)
        Spaces.remove(Spaces.MAIN)
        assertTrue(Spaces.all().any { it.isMain })
        Spaces.current = work.id
        Spaces.remove(work.id)
        assertEquals(Spaces.MAIN, Spaces.current)
        assertNull(Spaces.main.profile)
    }

    @Test
    fun theSpacesListSurvivesBeingWrittenDown() {
        val list = listOf(Spaces.Space("a", "Films", 1, false), Spaces.Space("b", "Work", 2, true))
        assertEquals(list, Spaces.parse(Spaces.format(list)))
        assertEquals(emptyList<Spaces.Space>(), Spaces.parse("broken line\n\t\t"))
    }

    @Test
    fun tabsComeBackInTheirSpacesEvenWhenSomeAreDropped() {
        val saved = Spaces.formatTabs(
            listOf("w" to "https://a.com", Spaces.MAIN to "https://b.com", "w" to "https://b.com", "gone" to "https://c.com")
        )
        // The sign-in page that was second is not restored, so the list is shorter.
        val back = Spaces.spacesFor(
            listOf("https://a.com", "https://b.com", "https://b.com", "https://c.com", "https://new.com"),
            saved,
            setOf(Spaces.MAIN, "w")
        )
        assertEquals(listOf("w", Spaces.MAIN, "w", Spaces.MAIN, Spaces.MAIN), back)
    }

    @Test
    fun theArcsAndSwipesStayInsideTheSpace() {
        val spaceOf = listOf("", "w", "", "w", "")
        assertEquals(2, Spaces.neighbour(spaceOf, 0, 1, wrap = false))
        assertNull(Spaces.neighbour(spaceOf, 0, -1, wrap = false))
        assertEquals(4, Spaces.neighbour(spaceOf, 0, -1, wrap = true))
        assertEquals(3, Spaces.neighbour(spaceOf, 1, 1, wrap = false))
        assertEquals(1, Spaces.neighbour(spaceOf, 3, 1, wrap = true))
        assertNull(Spaces.neighbour(listOf("", "w"), 1, 1, wrap = true))
    }

    // ---- Already open --------------------------------------------------

    @Test
    fun theSamePageIsRecognisedThroughSmallDifferences() {
        assertTrue(Tabs.sameAddress("https://www.example.com/a/", "http://example.com/a"))
        assertTrue(Tabs.sameAddress("https://example.com/a#part", "https://example.com/a"))
        assertFalse(Tabs.sameAddress("https://example.com/a", "https://example.com/b"))
        assertFalse(Tabs.sameAddress("about:blank", "about:blank"))
        assertFalse(Tabs.sameAddress(null, "https://example.com"))
    }

    // ---- Web apps ------------------------------------------------------

    @Test
    fun aManifestGivesTheNameStartColourAndIcons() {
        val json = """{"name":"Example Mail","short_name":"Mail","start_url":"/inbox?src=pwa",
            "theme_color":"#1a73e8","icons":[{"src":"/i/48.png","sizes":"48x48"},
            {"src":"icons/192.png","sizes":"192x192"},{"src":"/m.png","sizes":"512x512","purpose":"maskable"}]}"""
        val found = WebApps.readManifest(json, "https://mail.example.com/app/manifest.json", "https://mail.example.com/u/0")!!
        assertEquals("Mail", found.name)
        assertEquals("https://mail.example.com/inbox?src=pwa", found.start)
        assertEquals(0xFF1A73E8.toInt(), found.colour)
        assertEquals("https://mail.example.com/app/icons/192.png", WebApps.pickIcon(found.icons)!!.url)
    }

    @Test
    fun aStartPageOnAnotherSiteIsNotTaken() {
        val found = WebApps.readManifest("""{"start_url":"https://evil.example/"}""", "https://good.com/m.json", "https://good.com/page")!!
        assertEquals("https://good.com/page", found.start)
        assertNull(WebApps.readManifest("not json", "https://good.com/m.json", "https://good.com/"))
    }

    @Test
    fun iconSizesAndColoursAreRead() {
        assertEquals(192, WebApps.biggest("48x48 192x192"))
        assertEquals(512, WebApps.biggest("any"))
        assertEquals(0, WebApps.biggest(null))
        assertEquals(0xFFAABBCC.toInt(), WebApps.parseColour("#abc"))
        assertNull(WebApps.parseColour("not a colour"))
        assertNull(WebApps.pickIcon(listOf(WebApps.Icon("https://a/x.svg", 512, false))))
        assertEquals(WebApps.idFor("https://m.youtube.com/watch"), WebApps.idFor("https://www.youtube.com/"))
    }

    @Test
    fun webAppsAreKeptAndForgotten() {
        val app = WebApps.App("webapp_x.com", "X", "https://x.com/", "x.com", 5)
        WebApps.save(app(), app)
        assertEquals(app, WebApps.find(app(), "webapp_x.com"))
        WebApps.remove(app(), app.id)
        assertNull(WebApps.find(app(), "webapp_x.com"))
    }

    // ---- Offline pages and the full-page picture ----------------------------

    @Test
    fun offlinePagesHaveSafeNamesAndOnlyThemOpenAsFiles() {
        val name = PageTools.fileName("مقال: <script> / \"test\"", 123L)
        assertTrue(name.startsWith("123_"))
        assertTrue(name.endsWith(".mht"))
        assertFalse(name.contains("/") || name.contains("<") || name.contains("\""))
        val dir = PageTools.offlineDir(app())
        val file = java.io.File(dir, name).apply { writeText("x") }
        assertTrue(PageTools.isOffline(app(), android.net.Uri.fromFile(file).toString()))
        assertFalse(PageTools.isOffline(app(), "file:///sdcard/secret.txt"))
        assertFalse(PageTools.isOffline(app(), "file://" + dir.path + "/../x.mht"))
        assertFalse(PageTools.isOffline(app(), "https://example.com"))
        assertEquals(1, PageTools.offlinePages(app()).size)
        file.delete()
    }

    @Test
    fun thePictureIsTakenScreenByScreenToTheBottom() {
        assertEquals(listOf(0), PageTools.stops(800, 1000))
        assertEquals(listOf(0, 1000, 1500), PageTools.stops(2500, 1000))
        assertEquals(listOf(0, 1000), PageTools.stops(2000, 1000))
        assertTrue(PageTools.stops(1_000_000, 1000).size <= PageTools.MOST_SCREENS)
        assertEquals(1f, PageTools.shrinkFor(1080, 2000))
        assertTrue(PageTools.shrinkFor(1080, 60000) < 1f)
        // A screen that is all one colour is not drawn yet; a busy one is.
        assertEquals(1f, PageTools.flatShare(IntArray(100) { 0xFFFFFFFF.toInt() }))
        assertTrue(PageTools.flatShare(IntArray(100) { if (it % 3 == 0) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }) < 0.9f)
        // The next screen starts right under where the page really stopped.
        assertEquals(875, PageTools.nextStop(0, 1000, 5000, null))
        assertEquals(1575, PageTools.nextStop(700, 1000, 5000, 0)) // a smooth scroll fell short
        assertEquals(null, PageTools.nextStop(4000, 1000, 5000, 3000)) // the bottom
        assertEquals(null, PageTools.nextStop(2000, 1000, 5000, 2000)) // it would not scroll on
    }

    // ---- Listen ------------------------------------------------------

    @Test
    fun longPagesAreReadInPiecesTheVoiceTakes() {
        val text = (1..400).joinToString(" ") { "Sentence number $it is here." }
        val parts = PageTools.pieces(text, 500)
        assertTrue(parts.size > 1)
        assertTrue(parts.all { it.length <= 501 })
        assertEquals(text.replace(" ", ""), parts.joinToString("").replace(" ", ""))
        assertTrue(PageTools.pieces("   ").isEmpty())
        assertTrue(PageTools.isArabic("هذا نص عربي طويل مع some English"))
        assertFalse(PageTools.isArabic("An English page with كلمة"))
    }

    // ---- Clear when Bab closes ------------------------------------------

    @Test
    fun theKeptSitesAreReadAndMatched() {
        val keep = ExitClean.keepList("https://mail.google.com/u/0\nfacebook.com, www.github.com  nonsense")
        assertEquals(listOf("mail.google.com", "facebook.com", "github.com"), keep)
        assertTrue(ExitClean.kept(".m.facebook.com", keep))
        assertTrue(ExitClean.kept("github.com", keep))
        assertFalse(ExitClean.kept("notfacebook.com", keep))
        assertEquals(listOf("a=1", "b=x=y"), ExitClean.cookiePairs("a=1; ; b=x=y; =bad"))
        assertFalse(Prefs.clearOnExit)
        assertFalse(Prefs.lockPrivate)
        assertFalse(Prefs.lockPasswords)
    }

    // ---- Site permissions and text sizes -----------------------------

    @Test
    fun aBlockStaysABlockAndAllowsAreRecorded() {
        SitePerms.noteAllowed("www.meet.example.com", SitePerms.CAMERA)
        assertEquals(SitePerms.ALLOWED, SitePerms.state("meet.example.com", SitePerms.CAMERA))
        SitePerms.set("meet.example.com", SitePerms.MIC, SitePerms.BLOCKED)
        SitePerms.noteAllowed("meet.example.com", SitePerms.MIC)
        assertTrue(SitePerms.isBlocked("m.meet.example.com", SitePerms.MIC))
        assertEquals(1, SitePerms.all().size)
        SitePerms.forget("meet.example.com")
        assertTrue(SitePerms.all().isEmpty())
    }

    @Test
    fun aSiteKeepsItsOwnTextSizeAndOthersTheUsualOne() {
        Prefs.textZoom = 100
        SiteText.set("www.news.example", 140)
        assertEquals(140, SiteText.zoomFor("m.news.example"))
        assertEquals(100, SiteText.zoomFor("other.example"))
        SiteText.set("news.example", 100)
        assertNull(SiteText.own("news.example"))
    }

    // ---- Markdown and PDF pages ------------------------------------------

    @Test
    fun markdownIsFormattedAndCannotRunAScript() {
        val html = Markdown.toHtml(
            "# Title\n\nSome **bold** and *it* and `code`.\n\n- one\n- [x] done\n\n" +
                "<script>alert(1)</script>\n\n[ok](https://a.com) [bad](javascript:alert(1))\n\n" +
                "```\n<b>raw</b>\n```\n\n| a | b |\n|---|---|\n| 1 | 2 |"
        )
        assertTrue(html.contains("<h1 dir=\"auto\">Title</h1>"))
        assertTrue(html.contains("<strong>bold</strong>"))
        assertTrue(html.contains("<em>it</em>"))
        assertTrue(html.contains("<code>code</code>"))
        assertTrue(html.contains("<li>☑ done</li>"))
        assertTrue(html.contains("<a href=\"https://a.com\">ok</a>"))
        assertFalse(html.contains("<script"))
        assertFalse(html.contains("javascript:alert(1)\""))
        assertTrue(html.contains("&lt;b&gt;raw&lt;/b&gt;"))
        assertTrue(html.contains("<th>a</th>"))
        assertTrue(Markdown.page("x", "t", dark = true).contains("default-src 'none'"))
        assertTrue(Markdown.isMarkdown("README.md", null))
        assertFalse(Markdown.isMarkdown("a.pdf", "application/pdf"))
    }

    @Test
    fun aTypedPageNumberIsCheckedAgainstTheDocument() {
        assertEquals(0, PdfReader.pageFor("1", 10))
        assertEquals(9, PdfReader.pageFor(" 10 ", 10))
        assertNull(PdfReader.pageFor("11", 10))
        assertNull(PdfReader.pageFor("0", 10))
        assertNull(PdfReader.pageFor("abc", 10))
    }

    // ---- What's new and the guide -----------------------------------------

    @Test
    fun whatsNewShowsOnceAndTheGuideCanBePlayedAgain() {
        // Settings live in one store for the whole run, so this starts from a
        // phone that has seen neither.
        Prefs.whatsNewSeen = 0
        Prefs.tourSeen = 0
        assertTrue(WhatsNew.due())
        Prefs.whatsNewSeen = WhatsNew.VERSION
        assertFalse(WhatsNew.due())
        assertNotNull(WhatsNew.earlier.firstOrNull { it.first == "Spaces" })
        assertEquals(0, Prefs.tourSeen)
    }

    @Test
    fun anEmptyBandAtTheBottomIsCut() {
        val pic = android.graphics.Bitmap.createBitmap(200, 2000, android.graphics.Bitmap.Config.ARGB_8888)
        pic.eraseColor(android.graphics.Color.WHITE)
        val c = android.graphics.Canvas(pic)
        val p = android.graphics.Paint().apply { color = android.graphics.Color.BLACK }
        for (x in 0 until 200 step 20) c.drawRect(x.toFloat(), 0f, x + 10f, 800f, p)
        val keep = PageTools.contentBottom(pic)
        assertTrue("kept $keep", keep in 800..900)
    }
}
