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
    fun keepsThePageNameWhenTheBrowserIsUnknown() {
        assertEquals("Mozilla/5.0 (Linux; Android 11) Page", Agents.effective("Mozilla/5.0 (Linux; Android 11) Page"))
    }

    @Test
    fun neverSendsBabItselfOrOkhttp() {
        val name = Agents.effective(null)
        assertTrue(!name.startsWith("Bab/"))
        assertTrue(!name.contains("okhttp"))
    }

    @Test
    fun aWebViewNameIsMadePlainChrome() {
        val webview = "Mozilla/5.0 (Linux; Android 17; MTN-NX1 Build/HONORM TN-NXX; wv) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/159.0.8154.58 Mobile Safari/537.36"
        val plain = Agents.plain(webview)
        assertTrue(!plain.contains("wv"))
        assertTrue(!plain.contains("Version/4.0"))
        assertTrue(plain.contains("Chrome/159.0.8154.58"))
        assertTrue(plain.contains("AppleWebKit/537.36"))
        assertTrue(plain.contains("Mobile Safari/537.36"))
        assertTrue(!plain.contains("  "))
        assertTrue(plain.startsWith("Mozilla/5.0"))
    }

    @Test
    fun aPlainNameIsLeftAlone() {
        val chrome = "Mozilla/5.0 (Linux; Android 11; Pixel 5) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
        assertEquals(chrome, Agents.plain(chrome))
    }

    @Test
    fun blankStoredNamesFallBackToABrowserName() {
        assertTrue(Agents.effective("   ").contains("Mozilla/5.0"))
    }
}
