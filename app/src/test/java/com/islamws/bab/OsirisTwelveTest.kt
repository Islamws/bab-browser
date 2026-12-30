package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OsirisTwelveTest {

    @Test
    fun barButtonsKeepKnownKeysOnceAndAtMostThree() {
        assertEquals(
            listOf(BarActions.FORWARD, QuickPanel.RELOAD, QuickPanel.SHARE),
            BarActions.decode("forward,nonsense,reload,forward,share,find", BarActions.MAX_BUTTONS)
        )
        assertEquals(emptyList<String>(), BarActions.decode("", 3))
        assertEquals(emptyList<String>(), BarActions.decode(null, 3))
    }

    @Test
    fun tickingAddsUntilFullAndUntickingTakesAway() {
        var keys = emptyList<String>()
        keys = BarActions.toggle(keys, BarActions.FORWARD, 2)
        keys = BarActions.toggle(keys, QuickPanel.RELOAD, 2)
        assertEquals(keys, BarActions.toggle(keys, QuickPanel.SHARE, 2))
        assertEquals(listOf(QuickPanel.RELOAD), BarActions.toggle(keys, BarActions.FORWARD, 2))
        assertEquals(keys, BarActions.toggle(keys, "made-up", 3))
    }

    @Test
    fun theFirstPresetIsTheBarAsItWasAndEveryPresetIsKnown() {
        assertTrue(BarActions.PRESETS.first().second.isEmpty())
        BarActions.PRESETS.forEach { (_, keys) ->
            keys.forEach { assertNotNull(BarActions.find(it)) }
            assertTrue(keys.size <= BarActions.MAX_BUTTONS)
        }
    }

    @Test
    fun theTitleGivesRoomToTheButtons() {
        assertEquals(200, BarActions.titleRoom(0))
        assertTrue(BarActions.titleRoom(3) < BarActions.titleRoom(1))
        assertTrue(BarActions.titleRoom(3) >= 92)
    }

    @Test
    fun anOffSwipeHasALabel() {
        assertEquals("Off", BarActions.label(null))
        assertEquals("Read later", BarActions.label(QuickPanel.SAVE_LATER))
    }

    @Test
    fun settingsSearchFindsEveryWordInAnyOrder() {
        assertTrue(SettingsSearch.matches("Download on Wi-Fi only", "wifi"))
        assertTrue(SettingsSearch.matches("Download on Wi-Fi only", "only download"))
        assertFalse(SettingsSearch.matches("Night mode", "download"))
        assertTrue(SettingsSearch.matches("التحميل على الواي فاي بس", "الواي"))
        assertTrue(SettingsSearch.matches("الإعدادات", "الاعدادات"))
        assertTrue(SettingsSearch.matches("anything", "   "))
    }

    @Test
    fun withoutSettingsMotionKeepsEveryLength() {
        assertEquals(180L, Motion.ms(180))
        assertTrue(Motion.haptics())
    }
}
