package com.islamws.bab

/**
 * The download list as a plain text file, the way IDM exports its queue: one
 * address a line, so it opens anywhere and comes back through Add link on
 * this phone or another. Lines that start with # are notes and are skipped.
 */
object LinkList {

    /** Every download's address, the unfinished ones first, each once. */
    fun export(jobs: List<Job>, stamp: String): String {
        val seen = HashSet<String>()
        val unfinished = jobs.filter { it.status != Jobs.DONE }
        val finished = jobs.filter { it.status == Jobs.DONE }
        val out = StringBuilder()
        out.append("# Bab download links, ").append(stamp).append('\n')
        out.append("# Open Bab's downloads, Add link, From a file to bring them back.\n")
        for (job in unfinished + finished) {
            val url = job.url.trim()
            if (!url.startsWith("http://") && !url.startsWith("https://")) continue
            if (!seen.add(PasteLinks.comparable(url))) continue
            out.append(url).append('\n')
        }
        return out.toString()
    }

    /** The addresses in a file he picked, notes and blank lines left out. */
    fun read(text: String?): List<String> {
        if (text.isNullOrBlank()) return emptyList()
        val kept = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        return PasteLinks.read(kept.joinToString("\n")).links
    }
}
