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
        text.split('\n', '\r', ' ', '\t').flatMap { expand(it.trim().trim(',', ';', '"', '\'', '<', '>')) }.forEach { raw ->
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

    /** Most addresses one numbered pattern may turn into. */
    const val MAX_EXPANDED = 1000

    private val RANGE = Regex("\\[(\\d{1,6})-(\\d{1,6})]")

    /** A run of letters, `[a-z]` or `[A-Z]`, one letter to one letter. */
    private val LETTERS = Regex("\\[([a-zA-Z])-([a-zA-Z])]")

    /**
     * A numbered pattern, the way IDM writes it: `pic[01-20].jpg` is twenty
     * addresses, pic01.jpg to pic20.jpg, with the zeros kept when the first
     * number is written with them. Several brackets multiply. Anything that is
     * not a pattern comes back as it was.
     */
    fun expand(raw: String): List<String> {
        val numbered = RANGE.find(raw)
        val letters = LETTERS.find(raw)?.takeIf { m ->
            val (a, b) = m.destructured
            // Both small or both capital: "[a-Z]" is not a run.
            a[0].isLowerCase() == b[0].isLowerCase()
        }
        if (letters != null && (numbered == null || letters.range.first < numbered.range.first)) {
            val (a, b) = letters.destructured
            val from = a[0]
            val to = b[0]
            val step = if (to >= from) 1 else -1
            val out = ArrayList<String>()
            var c = from
            while (true) {
                val one = raw.substring(0, letters.range.first) + c + raw.substring(letters.range.last + 1)
                for (each in expand(one)) {
                    out.add(each)
                    if (out.size >= MAX_EXPANDED) return out
                }
                if (c == to) break
                c += step
            }
            return out
        }
        val match = numbered ?: return listOf(raw)
        val (fromText, toText) = match.destructured
        val from = fromText.toInt()
        val to = toText.toInt()
        val step = if (to >= from) 1 else -1
        val count = Math.abs(to - from) + 1
        if (count > MAX_EXPANDED) return listOf(raw)
        val width = if (fromText.length > 1 && fromText.startsWith("0") || fromText.length == toText.length) fromText.length else 0
        val out = ArrayList<String>()
        var n = from
        while (true) {
            val number = if (width > 0) n.toString().padStart(width, '0') else n.toString()
            val one = raw.substring(0, match.range.first) + number + raw.substring(match.range.last + 1)
            for (each in expand(one)) {
                out.add(each)
                if (out.size >= MAX_EXPANDED) return out
            }
            if (n == to) break
            n += step
        }
        return out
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
