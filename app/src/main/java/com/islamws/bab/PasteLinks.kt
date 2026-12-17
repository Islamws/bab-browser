package com.islamws.bab

/**
 * A pasted list of addresses, read before anything is downloaded.
 *
 * He should see what Bab understood - how many, which files, and what it will
 * skip - before a single request goes out, and a list with one bad line in it
 * must not fail as a whole.
 */
object PasteLinks {

    class Read(val links: List<String>, val duplicates: Int, val rejected: Int)

    /** One address per line, blank lines ignored, duplicates dropped. */
    fun read(text: String?, known: List<String> = emptyList()): Read {
        if (text.isNullOrBlank()) return Read(emptyList(), 0, 0)
        val seen = HashSet<String>()
        known.forEach { seen.add(comparable(it)) }
        val links = ArrayList<String>()
        var duplicates = 0
        var rejected = 0
        text.split('\n', '\r', ' ', '\t').forEach { piece ->
            val raw = piece.trim().trim(',', ';', '"', '\'', '<', '>')
            if (raw.isEmpty()) return@forEach
            if (!raw.startsWith("http://") && !raw.startsWith("https://")) {
                rejected++
                return@forEach
            }
            val key = comparable(raw)
            if (!seen.add(key)) {
                duplicates++
                return@forEach
            }
            links.add(raw)
        }
        return Read(links, duplicates, rejected)
    }

    /** The same address written two ways is one address. */
    fun comparable(url: String): String {
        var text = url.trim()
        if (text.startsWith("http://")) text = text.removePrefix("http://")
        if (text.startsWith("https://")) text = text.removePrefix("https://")
        if (text.startsWith("www.")) text = text.removePrefix("www.")
        text = text.substringBefore('#')
        return text.trimEnd('/').lowercase()
    }

    /** What the sheet says before he confirms. */
    fun summary(read: Read): String {
        val parts = ArrayList<String>()
        parts.add(if (read.links.size == 1) "1 link" else read.links.size.toString() + " links")
        if (read.duplicates > 0) {
            parts.add(if (read.duplicates == 1) "1 already here" else read.duplicates.toString() + " already here")
        }
        if (read.rejected > 0) {
            parts.add(if (read.rejected == 1) "1 line is not a link" else read.rejected.toString() + " lines are not links")
        }
        return parts.joinToString("   ·   ")
    }
}
