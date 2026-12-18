package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A tile has to come back the way it went in: the address, the name he gave it,
 * the colour he chose, and the order he dragged it to. He has complained before
 * when a chosen order reset itself, so this is the part worth pinning down.
 */
class TilesTest {

    @Test
    fun anAddressAloneIsAWholeTile() {
        val tiles = Tiles.parse("https://github.com\nhttps://youtube.com")
        assertEquals(2, tiles.size)
        assertEquals("https://github.com", tiles[0].url)
        assertEquals("", tiles[0].name)
        assertNull(tiles[0].colour)
    }

    @Test
    fun aNameAndAColourSurvive() {
        val tiles = Tiles.parse("https://github.com|Git|-1")
        assertEquals("Git", tiles[0].name)
        assertEquals(-1, tiles[0].colour)
    }

    @Test
    fun whatIsWrittenCanBeReadAgain() {
        val list = listOf(
            Tiles.Tile("https://github.com", "Git", null),
            Tiles.Tile("https://youtube.com"),
            Tiles.Tile("bab://downloads", "Downloads", 0xFF7C4DFF.toInt()),
            Tiles.Tile("https://x.com", "", 0xFF222222.toInt())
        )
        val again = Tiles.parse(Tiles.write(list))
        assertEquals(list.size, again.size)
        assertEquals(list[0], again[0])
        assertEquals(list[1], again[1])
        assertEquals(list[2], again[2])
        assertEquals(list[3], again[3])
    }

    @Test
    fun theOrderIsTheOrderHeDraggedThemTo() {
        val list = listOf(
            Tiles.Tile("https://a.example"),
            Tiles.Tile("https://b.example"),
            Tiles.Tile("https://c.example")
        )
        val moved = list.toMutableList()
        val first = moved.removeAt(0)
        moved.add(2, first)
        val again = Tiles.parse(Tiles.write(moved))
        assertEquals(listOf("https://b.example", "https://c.example", "https://a.example"), again.map { it.url })
    }

    @Test
    fun aNameWithABarInItDoesNotBreakTheLine() {
        val written = Tiles.write(listOf(Tiles.Tile("https://a.example", "A|B", null)))
        val again = Tiles.parse(written)
        assertEquals(1, again.size)
        assertEquals("https://a.example", again[0].url)
        assertEquals("A B", again[0].name)
    }

    @Test
    fun anEmptyPageIsNoTiles() {
        assertTrue(Tiles.parse("").isEmpty())
        assertTrue(Tiles.parse(null).isEmpty())
        assertTrue(Tiles.parse("\n \n").isEmpty())
    }
}
