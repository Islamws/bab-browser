package com.islamws.bab

/**
 * Bookmarks as Chrome and Firefox export them: the old Netscape bookmark
 * file, one HTML page of folders and links. Reading it here means switching
 * to Bab does not mean leaving years of saved sites behind in another
 * browser.
 *
 * Only http and https links are taken. An exported file can also hold
 * javascript: bookmarklets, place: queries and file: addresses from the
 * other computer; none of those belong in Bab's bookmarks, and a
 * javascript: link saved as a bookmark would run in whatever page is open
 * when it is tapped.
 */
object BookmarkImport {

    data class Bookmark(
        val url: String,
        val title: String,
        /** The folders it sat in, outermost first; empty at the top. */
        val folder: List<String>,
        /** When it was saved there, in milliseconds, when the file says. */
        val addedAt: Long?
    )

    /** No import is worth more than this many bookmarks at once. */
    private const val MAX_BOOKMARKS = 10_000

    private val tagPattern = Regex(
        "<\\s*(/?)\\s*(DL|DT|H3|A)\\b([^>]*)>",
        RegexOption.IGNORE_CASE
    )
    private val hrefPattern = Regex(
        """HREF\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""",
        RegexOption.IGNORE_CASE
    )
    private val addDatePattern = Regex(
        """ADD_DATE\s*=\s*(?:"(\d+)"|'(\d+)'|(\d+))""",
        RegexOption.IGNORE_CASE
    )

    /** Whether this text is a Netscape bookmark file rather than a backup. */
    fun looksLikeNetscape(text: String): Boolean {
        val head = text.take(4096).lowercase()
        if (head.contains("netscape-bookmark-file")) return true
        val lower = text.lowercase()
        return lower.contains("<dl") && lower.contains("<a ") && lower.contains("href")
    }

    /**
     * Every usable bookmark in the file, in the order it lists them, each
     * address once. A file that is not a bookmark file gives an empty list,
     * so the caller can refuse it instead of half-importing it.
     */
    fun parse(text: String): List<Bookmark> {
        if (!looksLikeNetscape(text)) return emptyList()
        val found = ArrayList<Bookmark>()
        val seen = HashSet<String>()
        val folders = ArrayList<String>()
        var pendingFolder: String? = null
        var openLink: Triple<String, Long?, List<String>>? = null
        var openFolder = false
        var lastEnd = 0

        fun textSince(end: Int): String = cleanText(text.substring(lastEnd, end))

        for (match in tagPattern.findAll(text)) {
            val closing = match.groupValues[1] == "/"
            val tag = match.groupValues[2].uppercase()
            val attributes = match.groupValues[3]
            when {
                openFolder && closing && tag == "H3" -> {
                    pendingFolder = textSince(match.range.first)
                    openFolder = false
                }
                openLink != null && closing && tag == "A" -> {
                    val (url, addedAt, folder) = openLink!!
                    val title = textSince(match.range.first).ifEmpty { url }
                    if (seen.add(url) && found.size < MAX_BOOKMARKS) {
                        found.add(Bookmark(url, title, folder, addedAt))
                    }
                    openLink = null
                }
                !closing && tag == "H3" -> openFolder = true
                !closing && tag == "DL" -> {
                    folders.add(pendingFolder.orEmpty())
                    pendingFolder = null
                }
                closing && tag == "DL" -> {
                    if (folders.isNotEmpty()) folders.removeAt(folders.size - 1)
                }
                !closing && tag == "A" -> {
                    val url = hrefOf(attributes)
                    openLink = if (url != null && isWebAddress(url)) {
                        Triple(url, addedAtOf(attributes), folders.filter { it.isNotEmpty() })
                    } else {
                        null
                    }
                }
            }
            lastEnd = match.range.last + 1
        }
        return found
    }

    private fun hrefOf(attributes: String): String? {
        val match = hrefPattern.find(attributes) ?: return null
        val raw = match.groupValues.drop(1).firstOrNull { it.isNotEmpty() } ?: return null
        return decodeEntities(raw).trim().ifEmpty { null }
    }

    private fun addedAtOf(attributes: String): Long? {
        val match = addDatePattern.find(attributes) ?: return null
        val seconds = match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }?.toLongOrNull()
            ?: return null
        // The file counts in seconds; a value already in milliseconds is
        // left as it is rather than multiplied into the far future.
        return if (seconds > 100_000_000_000L) seconds else seconds * 1000L
    }

    private fun isWebAddress(url: String): Boolean {
        val lower = url.lowercase()
        return lower.startsWith("http://") || lower.startsWith("https://")
    }

    /** The words between two tags: markup out, entities read, space tidied. */
    private fun cleanText(raw: String): String {
        val withoutTags = raw.replace(Regex("<[^>]*>"), " ")
        return decodeEntities(withoutTags).replace(Regex("\\s+"), " ").trim()
    }

    private fun decodeEntities(text: String): String {
        if (!text.contains('&')) return text
        val out = StringBuilder(text.length)
        var index = 0
        while (index < text.length) {
            val ch = text[index]
            if (ch == '&') {
                val end = text.indexOf(';', index)
                if (end > index && end - index <= 10) {
                    val entity = text.substring(index + 1, end)
                    val decoded = when {
                        entity.equals("amp", true) -> "&"
                        entity.equals("lt", true) -> "<"
                        entity.equals("gt", true) -> ">"
                        entity.equals("quot", true) -> "\""
                        entity.equals("apos", true) -> "'"
                        entity.equals("nbsp", true) -> " "
                        entity.startsWith("#x", true) ->
                            entity.drop(2).toIntOrNull(16)?.let { codePoint(it) }
                        entity.startsWith("#") ->
                            entity.drop(1).toIntOrNull()?.let { codePoint(it) }
                        else -> null
                    }
                    if (decoded != null) {
                        out.append(decoded)
                        index = end + 1
                        continue
                    }
                }
            }
            out.append(ch)
            index++
        }
        return out.toString()
    }

    private fun codePoint(value: Int): String? =
        if (value in 1..0x10FFFF) String(Character.toChars(value)) else null
}
