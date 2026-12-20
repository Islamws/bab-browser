package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The send tile says where a link goes, and the way to change it sits next to
 * it rather than only in Settings.
 */
class SendToAppTest {

    private fun state(sendTo: String?) =
        QuickPanel.State("mycima.fly", false, false, false, false, sendTo)

    @Test
    fun theSendTileNamesTheAppItGoesTo() {
        val tile = QuickPanel.items(state("SnapTube")).first { it.key == QuickPanel.SEND_APP }
        assertEquals("SnapTube", tile.label)
    }

    @Test
    fun withNoAppPickedItSaysItWillAsk() {
        val tile = QuickPanel.items(state(null)).first { it.key == QuickPanel.SEND_APP }
        assertEquals("Send to app", tile.label)
        assertEquals("Send to app", QuickPanel.sendLabel(state("   ")))
    }

    @Test
    fun theWayToChangeItSitsBesideItOnlyWhenThereIsOne() {
        val keys = QuickPanel.panel(state("SnapTube")).map { it.key }
        val at = keys.indexOf(QuickPanel.SEND_APP)
        assertEquals(QuickPanel.SEND_APP_CHANGE, keys[at + 1])
        assertEquals(24, keys.size)
        // Nothing picked, nothing to change.
        assertFalse(QuickPanel.panel(state(null)).any { it.key == QuickPanel.SEND_APP_CHANGE })
        assertTrue(QuickPanel.panel(state(null)).size == 23)
    }
}
