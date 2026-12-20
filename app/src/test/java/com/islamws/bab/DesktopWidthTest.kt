package com.islamws.bab

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopWidthTest {

    private val js = WebScripts.DESKTOP_JS

    @Test
    fun thePagesOwnPhoneWidthIsAnsweredWithTheDesktopWidth() {
        assertTrue(js.contains("width=1280"))
        // A page that declares its own viewport is the common case, and leaving
        // it alone is what kept desktop mode looking like the phone layout.
        assertFalse(js.contains("if (document.querySelector('meta[name=viewport]')) { return true; }"))
        assertTrue(js.contains("setAttribute('content', WIDTH)"))
    }

    @Test
    fun theWidthIsOnlyWatchedWhileThePageIsLoading() {
        assertTrue(js.contains("MutationObserver"))
        assertTrue(js.contains("DOMContentLoaded"))
        assertTrue(js.contains("watch.disconnect()"))
    }
}
