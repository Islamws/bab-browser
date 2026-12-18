package com.islamws.bab

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class YouTubeAdsTest {

    @Test
    fun theScriptNamesEveryAdKeyAndOnlyYouTubeGetsIt() {
        YouTubeAds.AD_KEYS.forEach { assertTrue(it, YouTubeAds.SCRIPT.contains("'$it'")) }
        assertTrue(YouTubeAds.ORIGINS.all { it.startsWith("https://") && it.contains("youtube") })
        assertFalse(YouTubeAds.SCRIPT.contains("\$"))
        // Kept where a JavaScript engine can check that it runs.
        File("build/youtube-ads.js").writeText(YouTubeAds.SCRIPT)
    }
}
