package com.islamws.bab

/**
 * The plain rules behind the bookmarks screen, apart from Android so they
 * can be tested: a site's colour and letter, the folder list, and searching.
 */
object BookmarkLook {

    const val TILES = "tiles"
    const val FOLDERS = "folders"

    private val SITE_COLOURS = longArrayOf(
        0xFFC4302B, 0xFF2F6FDB, 0xFF1F8A4C, 0xFFB4441C, 0xFF4A5663,
        0xFF9A5B00, 0xFF6B3FD1, 0xFF0E6E8C, 0xFFA0151B, 0xFF5D5D72
    )

    private val FOLDER_COLOURS = longArrayOf(
        0xFF1F7A4A, 0xFF2F5FBF, 0xFFA0501C, 0xFF0E6E8C, 0xFF9A2A5A, 0xFF6B4E00
    )

    /** The colour "All" takes when chosen, and the first folder after it. */
    const val ALL_COLOUR = 0xFF5B3FD1.toInt()

    fun host(url: String): String =
        url.substringAfter("://", url).substringBefore('/').substringBefore('?').substringBefore('#')
            .substringAfter('@').substringBefore(':').lowercase().removePrefix("www.").removePrefix("m.")

    /** The same site always gets the same colour. */
    fun siteColour(url: String): Int {
        val h = host(url)
        var sum = 0
        h.forEach { sum = sum * 31 + it.code }
        return SITE_COLOURS[Math.floorMod(sum, SITE_COLOURS.size)].toInt()
    }

    fun folderColour(index: Int): Int = FOLDER_COLOURS[Math.floorMod(index, FOLDER_COLOURS.size)].toInt()

    /** The letter on a site's tile: its title's first letter, else the site's. */
    fun letter(title: String, url: String): String {
        val source = title.trim().ifEmpty { host(url) }
        val first = source.firstOrNull { it.isLetterOrDigit() } ?: return "•"
        return first.uppercaseChar().toString()
    }

    /** The short name under a tile: the title up to its first separator, else the site. */
    fun shortName(title: String, url: String): String {
        val t = title.trim()
        if (t.isEmpty()) return host(url)
        val cut = t.split(" - ", " – ", " — ", " | ", " · ", ": ").first().trim()
        return cut.ifEmpty { t }
    }

    /** Folders that hold bookmarks and folders he made that are still empty, once each, by name. */
    fun folders(withBookmarks: List<String>, made: List<String>): List<String> {
        val seen = HashSet<String>()
        return (withBookmarks + made).map { it.trim() }.filter { it.isNotEmpty() && seen.add(it.lowercase()) }
            .sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    fun matches(b: Bookmark, query: String): Boolean =
        query.isBlank() || b.title.contains(query.trim(), true) || b.url.contains(query.trim(), true)

    fun parseMade(saved: String): List<String> = saved.split('\n').map { it.trim() }.filter { it.isNotEmpty() }

    fun formatMade(list: List<String>): String = list.joinToString("\n")
}
