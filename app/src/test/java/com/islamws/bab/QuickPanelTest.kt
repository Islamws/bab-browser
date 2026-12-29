package com.islamws.bab

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The quick panel is one card of shortcuts in the order he asked for, and the
 * ones that have an on state say so. The text size runs in tens of percent
 * between the two ends and never leaves them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class QuickPanelTest {

    private fun app(): Application = ApplicationProvider.getApplicationContext()

    private fun state(
        bookmarked: Boolean = false,
        pinned: Boolean = false,
        desktop: Boolean = false,
        reader: Boolean = false
    ) = QuickPanel.State("mycima.fly", bookmarked, pinned, desktop, reader)

    @Test
    fun theShortcutsComeInHisOrder() {
        val keys = QuickPanel.items(state()).map { it.key }
        assertEquals(
            listOf(
                QuickPanel.BOOKMARK, QuickPanel.PIN, QuickPanel.DESKTOP, QuickPanel.READER,
                QuickPanel.SETTINGS, QuickPanel.SHIELD, QuickPanel.NEW_TAB, QuickPanel.SHARE,
                QuickPanel.COPY, QuickPanel.FIND, QuickPanel.TRANSLATE, QuickPanel.PDF,
                QuickPanel.RELOAD, QuickPanel.PRIVATE, QuickPanel.BOOKMARKS, QuickPanel.HISTORY,
                QuickPanel.DOWNLOADS, QuickPanel.PASSWORDS, QuickPanel.EDIT, QuickPanel.OPEN_APP,
                QuickPanel.EXTENSIONS, QuickPanel.SEND_APP, QuickPanel.SCAN_QR,
                QuickPanel.SAVE_LATER, QuickPanel.READ_LIST,
                QuickPanel.SPACES, QuickPanel.ADD_HOME, QuickPanel.SAVE_OFFLINE, QuickPanel.OFFLINE_LIST,
                QuickPanel.SCREENSHOT, QuickPanel.LISTEN, QuickPanel.SITE_TEXT, QuickPanel.VOICE,
                QuickPanel.GRAB_MEDIA
            ),
            keys
        )
        assertEquals(34, keys.size)
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun everyShortcutHasANameAndAnIcon() {
        QuickPanel.items(state()).forEach { item ->
            assertTrue(item.label.isNotBlank())
            assertTrue(item.icon != 0)
        }
    }

    @Test
    fun theOnesWithAStateShowIt() {
        val off = QuickPanel.items(state()).associateBy { it.key }
        assertFalse(off.getValue(QuickPanel.DESKTOP).on)
        assertFalse(off.getValue(QuickPanel.READER).on)
        assertFalse(off.getValue(QuickPanel.BOOKMARK).on)
        assertFalse(off.getValue(QuickPanel.PIN).on)

        val on = QuickPanel.items(state(bookmarked = true, pinned = true, desktop = true, reader = true))
            .associateBy { it.key }
        assertTrue(on.getValue(QuickPanel.DESKTOP).on)
        assertTrue(on.getValue(QuickPanel.READER).on)
        assertTrue(on.getValue(QuickPanel.BOOKMARK).on)
        assertTrue(on.getValue(QuickPanel.PIN).on)

        // The rest are plain actions and never claim to be switched on.
        assertFalse(on.getValue(QuickPanel.SHARE).on)
        assertFalse(on.getValue(QuickPanel.EDIT).on)
    }

    @Test
    fun theTextSizeRunsInTensBetweenTheEnds() {
        assertEquals(QuickPanel.TEXT_MIN, QuickPanel.percentFor(0))
        assertEquals(100, QuickPanel.percentFor(5))
        assertEquals(QuickPanel.TEXT_MAX, QuickPanel.percentFor(QuickPanel.steps()))
        assertEquals(0, QuickPanel.progressFor(50))
        assertEquals(5, QuickPanel.progressFor(100))
        assertEquals(QuickPanel.steps(), QuickPanel.progressFor(200))
        // A stored value from outside the scale still lands on a real step.
        assertEquals(0, QuickPanel.progressFor(10))
        assertEquals(QuickPanel.steps(), QuickPanel.progressFor(900))
    }

    @Test
    fun theTextSizeIsRememberedAndHeldBetweenTheEnds() {
        Prefs.init(app())
        Prefs.textZoom = 130
        assertEquals(130, Prefs.textZoom)
        Prefs.textZoom = 500
        assertEquals(200, Prefs.textZoom)
        Prefs.textZoom = 1
        assertEquals(50, Prefs.textZoom)
        Prefs.textZoom = 100
    }

    @Test
    fun hisOrderAndHiddenTilesShapeThePanel() {
        val all = QuickPanel.items(state())
        val order = listOf(QuickPanel.SCAN_QR, QuickPanel.BOOKMARK, "gone_tile")
        val hidden = setOf(QuickPanel.PIN, QuickPanel.EDIT)
        val shown = QuickPanel.arrange(all, order, hidden).map { it.key }
        assertEquals(QuickPanel.SCAN_QR, shown[0])
        assertEquals(QuickPanel.BOOKMARK, shown[1])
        assertFalse(shown.contains(QuickPanel.PIN))
        // Edit can never be hidden: it is the way back.
        assertTrue(shown.contains(QuickPanel.EDIT))
        // Every other tile is still there, the ones his order did not name at the end.
        assertEquals(all.size - 1, shown.size)
        assertEquals(all.map { it.key }, QuickPanel.arrange(all, emptyList(), emptySet()).map { it.key })
    }

    @Test
    fun aTileMovesOnePlaceAndStopsAtTheEnds() {
        val keys = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), QuickPanel.move(keys, "b", -1))
        assertEquals(listOf("a", "c", "b"), QuickPanel.move(keys, "b", 1))
        assertEquals(keys, QuickPanel.move(keys, "a", -1))
        assertEquals(keys, QuickPanel.move(keys, "c", 1))
        assertEquals(keys, QuickPanel.move(keys, "x", 1))
    }

    @Test
    fun theOrderIsKeptBetweenRuns() {
        Prefs.init(app())
        Prefs.quickOrder = listOf(QuickPanel.VOICE, QuickPanel.BOOKMARK)
        Prefs.quickHidden = setOf(QuickPanel.SHIELD)
        assertEquals(listOf(QuickPanel.VOICE, QuickPanel.BOOKMARK), Prefs.quickOrder)
        assertEquals(setOf(QuickPanel.SHIELD), Prefs.quickHidden)
        Prefs.quickOrder = emptyList()
        Prefs.quickHidden = emptySet()
        assertTrue(Prefs.quickOrder.isEmpty())
    }
}
