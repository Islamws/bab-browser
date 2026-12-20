package com.islamws.bab

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The shield's count: on from the first launch, and the numbers it shows. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class AdCountTest {

    private fun app(): Application = ApplicationProvider.getApplicationContext()

    @Test
    fun theShieldIsOnWithoutHimFindingIt() {
        Prefs.init(app())
        assertTrue("blocking must be on before he has touched anything", Prefs.adsEnabled)
    }

    @Test
    fun whatIsStoppedIsCountedOnTheSiteAndInTotal() {
        Prefs.init(app())
        val before = Ads.blockedSoFar()
        val here = Ads.blockedOn("ads.example")
        Ads.noteBlocked("ads.example")
        Ads.noteBlocked("ads.example")
        assertEquals(before + 2, Ads.blockedSoFar())
        assertEquals(here + 2, Ads.blockedOn("ads.example"))
        // Another site's count is its own.
        assertEquals(0, Ads.blockedOn("other.example"))
    }

    @Test
    fun aRequestIsKnownByWhatItAsksFor() {
        assertEquals("image", Ads.kindOf("image/webp,*/*"))
        assertEquals("stylesheet", Ads.kindOf("text/css,*/*;q=0.1"))
        assertEquals("script", Ads.kindOf("application/javascript"))
        assertEquals("subdocument", Ads.kindOf("text/html"))
        assertEquals("media", Ads.kindOf("video/mp4"))
        assertEquals("font", Ads.kindOf("font/woff2"))
        assertEquals("xmlhttprequest", Ads.kindOf(null))
        assertEquals("xmlhttprequest", Ads.kindOf("application/json"))
    }
}
