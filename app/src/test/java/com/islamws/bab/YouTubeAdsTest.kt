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

    @Test
    fun theSoundTheAdWasSilencedWithIsGivenBack() {
        // The video element is the one the real video plays in afterwards, so a
        // mute that is never put back leaves him watching silent.
        assertTrue(YouTubeAds.SCRIPT.contains("wasMuted"))
        assertTrue(YouTubeAds.SCRIPT.contains("muted = wasMuted"))
        assertTrue(YouTubeAds.SCRIPT.contains("giveBackSound()"))
    }

    @Test
    fun theJumpToTheEndIsGuardedAndGivenUpOn() {
        // A live stream has no end to jump to, and one that has not loaded far
        // enough refuses the jump: neither may throw, and neither may be retried
        // for ever.
        assertTrue(YouTubeAds.SCRIPT.contains("v.seekable"))
        assertTrue(YouTubeAds.SCRIPT.contains("isFinite(end)"))
        assertTrue(YouTubeAds.SCRIPT.contains("seeks >= 3"))
    }
}
