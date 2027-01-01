package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RustAdsTest {

    @Test
    fun theListsKeepEveryBlockingLineForRust() {
        assertTrue(Ads.isNetworkLine("||adservice.google."))
        assertTrue(Ads.isNetworkLine("||example.com^\$script,3p,important"))
        assertTrue(Ads.isNetworkLine("@@||example.com/ok.js\$script"))
        assertFalse(Ads.isNetworkLine("! a comment"))
        assertFalse(Ads.isNetworkLine("[Adblock Plus 2.0]"))
        assertFalse(Ads.isNetworkLine("example.com##.banner"))
        assertFalse(Ads.isNetworkLine("example.com#@#.banner"))
        assertFalse(Ads.isNetworkLine("   "))
    }

    @Test
    fun whenRustDecidesItIsAskedAfterTheSameGuards() {
        val engine = Ads.parse(sequenceOf("||ads.example^"))
        val asked = ArrayList<String>()
        try {
            Ads.native = { url, page, kind -> asked.add("$url|$page|$kind"); url.contains("rust-says-block") }
            // Rust's answer is the answer.
            assertTrue(engine.blocks("https://cdn.example/rust-says-block.js", "news.example", "script"))
            assertFalse(engine.blocks("https://ads.example/x.js", "news.example", "script"))
            // The page itself and data: are never even asked about.
            assertFalse(engine.blocks("https://news.example/rust-says-block.js", "news.example", "script"))
            assertFalse(engine.blocks("data:text/plain,rust-says-block", "news.example", "image"))
            assertEquals(2, asked.size)
            assertEquals("https://cdn.example/rust-says-block.js|https://news.example/|script", asked[0])
        } finally {
            Ads.native = null
        }
        // Off again: Bab's own rules.
        assertTrue(engine.blocks("https://ads.example/x.js", "news.example", "script"))
    }

    @Test
    fun aRustFailureFallsBackToBabsOwnEngine() {
        val engine = Ads.parse(sequenceOf("||ads.example^"))
        try {
            Ads.native = { _, _, _ -> throw IllegalStateException("gone") }
            assertTrue(engine.blocks("https://ads.example/x.js", "news.example", "script"))
        } finally {
            Ads.native = null
        }
    }

    @Test
    fun bothNewSwitchesStartOff() {
        val prefs = File("src/main/java/com/islamws/bab/Prefs.kt").readText()
        assertTrue(prefs.contains("sp.getBoolean(\"ads_rust_engine\", false)"))
        assertTrue(prefs.contains("sp.getBoolean(\"youtube_arabic_audio\", false)"))
    }

    @Test
    fun theLibraryIsCreditedAndItsLicenceShips() {
        assertTrue(File("src/main/assets/licenses/adblock-rust-MPL-2.0.txt").readText().contains("Mozilla Public License Version 2.0"))
        assertTrue(File("src/main/java/com/islamws/bab/RustAds.kt").readText().contains("https://github.com/brave/adblock-rust"))
    }

    @Test
    fun arabicAudioOnlyPicksAnArabicTrackAndLeavesHisChoiceAlone() {
        val js = YouTubeAudio.SCRIPT
        assertTrue(js.contains("getAvailableAudioTracks"))
        assertTrue(js.contains("setAudioTrack(arabic)"))
        assertTrue(js.contains("^ar([-_.]"))
        assertTrue(js.contains("العربية"))
        // Once per video, so a track he picks himself afterwards stays.
        assertTrue(js.contains("done[id] = true"))
        assertFalse(YouTubeAudio.ORIGINS.any { it.contains("music.") })
    }
}
