package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentsTest {

    @Test
    fun alwaysSendsABrowserName() {
        val name = Agents.effective(null)
        assertTrue(name.isNotBlank())
        assertTrue(name.contains("Mozilla/5.0"))
        assertTrue(name.contains("Chrome/"))
        assertTrue(name.contains("Safari/537.36"))
    }

    @Test
    fun theJobsOwnNameIsSentExactlyAsItIs() {
        val webview = "Mozilla/5.0 (Linux; Android 17; MTN-NX1 Build/HONORM TN-NXX; wv) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/159.0.8154.58 Mobile Safari/537.36"
        assertEquals(webview, Agents.effective(webview))
    }

    @Test
    fun neverSendsBabItselfOrOkhttp() {
        val name = Agents.effective(null)
        assertTrue(!name.startsWith("Bab/"))
        assertTrue(!name.contains("okhttp"))
    }

    @Test
    fun blankStoredNamesFallBackToABrowserName() {
        assertTrue(Agents.effective("   ").contains("Mozilla/5.0"))
    }
}
