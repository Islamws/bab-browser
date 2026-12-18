package com.islamws.bab

/**
 * How a tile is written down and read back.
 *
 * One line per tile in the order they appear on the page: the address, then a
 * name if he gave it one, then a colour if he chose one, separated by bars. An
 * address alone is a whole line, so the shortcuts written by older builds read
 * back exactly as they were.
 *
 * This lives apart from the page so the reading and writing is testable without
 * a device - a tile that comes back with a different name or a different colour
 * is the kind of thing he notices and we do not.
 */
object Tiles {

    data class Tile(val url: String, val name: String = "", val colour: Int? = null)

    fun parse(text: String?): List<Tile> = (text ?: "").split("\n")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map { line ->
            val parts = line.split("|")
            Tile(
                parts[0].trim(),
                parts.getOrNull(1)?.trim().orEmpty(),
                parts.getOrNull(2)?.trim()?.toIntOrNull()
            )
        }
        .filter { it.url.isNotEmpty() }

    fun write(list: List<Tile>): String = list.joinToString("\n") { tile ->
        val name = tile.name.replace("|", " ").trim()
        val colour = tile.colour?.toString().orEmpty()
        when {
            name.isEmpty() && colour.isEmpty() -> tile.url
            colour.isEmpty() -> tile.url + "|" + name
            else -> tile.url + "|" + name + "|" + colour
        }
    }
}
