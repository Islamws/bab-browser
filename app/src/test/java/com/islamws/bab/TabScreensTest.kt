package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabScreensTest {

    @Test
    fun sixLooksAndAnUnknownOneIsTheClassic() {
        assertEquals(6, TabScreens.names.size)
        assertEquals(TabScreens.names.size, TabScreens.descriptions.size)
        assertEquals(TabScreens.CLASSIC, TabScreens.clamp(42))
        assertEquals("Grid", TabScreens.name(TabScreens.GRID))
        assertTrue(TabScreens.dark(TabScreens.STACK))
        assertTrue(TabScreens.dark(TabScreens.GLASS))
        assertFalse(TabScreens.dark(TabScreens.LIST))
    }

    @Test
    fun theGridIsTwoToARow() {
        assertEquals(listOf(listOf(1, 2), listOf(3, 4), listOf(5)), TabScreens.rows(listOf(1, 2, 3, 4, 5)))
        assertTrue(TabScreens.rows(emptyList<Int>()).isEmpty())
    }

    @Test
    fun theListGroupsSitesWithMoreThanOneTab() {
        val hosts = listOf("mediafire.com", "econventa.com", "mediafire.com", "google.com", "")
        assertEquals(
            listOf("mediafire.com" to listOf(0, 2), "Other" to listOf(1, 3, 4)),
            TabScreens.groups(hosts)
        )
        assertEquals(listOf("" to listOf(0, 1)), TabScreens.groups(listOf("a.com", "b.com")))
    }

    @Test
    fun theSearchLooksAtEveryField() {
        assertTrue(TabScreens.matches("", "x"))
        assertTrue(TabScreens.matches(" Mounir ", "Mohamed Mounir Watan", "mediafire.com"))
        assertTrue(TabScreens.matches("FIRE", "title", "mediafire.com"))
        assertFalse(TabScreens.matches("youtube", "title", "mediafire.com"))
    }
}
