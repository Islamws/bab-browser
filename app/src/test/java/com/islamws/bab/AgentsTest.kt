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
    fun blankStoredNamesFallBackToABrowserName() {
        assertTrue(Agents.effective("   ").contains("Mozilla/5.0"))
    }
}
