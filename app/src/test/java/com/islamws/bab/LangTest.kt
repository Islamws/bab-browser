package com.islamws.bab

import android.widget.TextView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class LangTest {

    private val dictionary = mapOf("New tab" to "تبويب جديد", "Close all" to "اقفل الكل")

    @After
    fun back() {
        Prefs.language = Lang.PHONE
    }

    @Test
    fun knownWordsChangeAndTheRestStay() {
        assertEquals("تبويب جديد", Lang.translate("New tab", dictionary))
        assertEquals("  تبويب جديد", Lang.translate("  New tab", dictionary))
        assertEquals("mediafire.com", Lang.translate("mediafire.com", dictionary))
        assertEquals("", Lang.translate("", dictionary))
    }

    @Test
    fun linesWithNumbersAndNames() {
        assertEquals("اقفل الكل 5", Lang.translate("Close all 5", dictionary))
        assertEquals("رجّع 2", Lang.translate("Reopen 2", dictionary))
        assertEquals("ابحث عن \"محمد منير\"", Lang.translate("Search for \"محمد منير\"", dictionary))
        assertEquals("اتحفظ في Downloads/Bab", Lang.translate("Saved to Downloads/Bab", dictionary))
    }

    @Test
    fun theDictionaryFileReadsAndHasNoEmptyLines() {
        val text = java.io.File("src/main/assets/lang/ar.tsv").readText()
        val words = Lang.parse(text)
        assertTrue(words.size > 400)
        text.lines().filter { it.isNotBlank() }.forEach { line ->
            assertTrue("bad line: $line", line.split('\t').size == 2 && line.split('\t').all { it.isNotBlank() })
        }
        // Every tile in the panel has its Arabic.
        listOf("Bookmark", "Pin tab", "Desktop", "Reader", "Settings", "Shield", "New tab", "Share",
            "Copy link", "Find", "Translate", "Save PDF", "Reload", "Incognito", "Bookmarks", "History",
            "Downloads", "Passwords", "Edit panel", "Open in app", "Extensions", "Scan QR", "Read later",
            "Saved pages", "Spaces", "Add to Home", "Save offline", "Offline pages", "Screenshot",
            "Text here", "Voice search", "Change app", "Listen", "Stop reading", "Send to app"
        ).forEach { assertTrue("missing $it", words.containsKey(it)) }
    }

    @Test
    fun englishStaysEnglishAndArabicTurnsTheScreen() {
        val app = RuntimeEnvironment.getApplication()
        Prefs.init(app)
        Lang.init(app)
        Prefs.whatsNewSeen = WhatsNew.VERSION
        Prefs.tourSeen = GestureTour.VERSION
        Prefs.language = Lang.ENGLISH
        assertEquals("New tab", Lang.t("New tab"))
        Prefs.language = Lang.ARABIC
        assertEquals("تبويب جديد", Lang.t("New tab"))
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        Lang.apply(activity.window.decorView)
        val hint = activity.findViewById<TextView>(R.id.addressInput).hint.toString()
        assertEquals("ابحث أو اكتب عنوان", hint)
        Prefs.whatsNewSeen = 0
        Prefs.tourSeen = 0
    }
}
