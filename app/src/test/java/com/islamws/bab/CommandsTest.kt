package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandsTest {

    @Test
    fun aCommandStartsWithTheMark() {
        assertTrue(Commands.isCommand(">settings"))
        assertTrue(Commands.isCommand("  > settings"))
        assertFalse(Commands.isCommand("settings"))
        assertFalse(Commands.isCommand("a > b"))
        assertFalse(Commands.isCommand(""))
    }

    @Test
    fun theWordNamesTheCommand() {
        assertEquals(Commands.Command.SETTINGS, Commands.parse(">settings"))
        assertEquals(Commands.Command.SETTINGS, Commands.parse("> Settings "))
        assertEquals(Commands.Command.DOWNLOADS, Commands.parse(">downloads"))
        assertEquals(Commands.Command.NEW_TAB, Commands.parse(">new tab"))
        assertNull(Commands.parse(">"))
        assertNull(Commands.parse(">nonsense"))
        assertNull(Commands.parse("settings"))
    }

    @Test
    fun arabicNamesAnswerToo() {
        assertEquals(Commands.Command.SETTINGS, Commands.parse(">الإعدادات"))
        assertEquals(Commands.Command.HISTORY, Commands.parse(">السجل"))
        assertEquals(Commands.Command.PRIVATE, Commands.parse(">خاص"))
    }

    @Test
    fun theMarkAloneOffersEverything() {
        assertEquals(Commands.Command.values().size, Commands.matching(">").size)
        assertTrue(Commands.matching("settings").isEmpty())
    }

    @Test
    fun matchingNarrowsAsHeTypes() {
        assertEquals(
            listOf(Commands.Command.SETTINGS, Commands.Command.SPACES),
            Commands.matching(">s")
        )
        assertEquals(listOf(Commands.Command.SETTINGS), Commands.matching(">set"))
        assertEquals(listOf(Commands.Command.HISTORY), Commands.matching(">الس"))
        assertTrue(Commands.matching(">zzz").isEmpty())
    }
}
