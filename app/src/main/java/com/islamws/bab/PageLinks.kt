package com.islamws.bab

/**
 * A pasted address that turns out to be a page rather than a file.
 *
 * The page is fetched the way the browser would fetch it, and the first address
 * on it that answers as a real file is the answer. A page with nothing on it
 * answers null, and the line that asked says so.
 */
object PageLinks {

    fun find(page: String, agent: String?, cookie: String? = null): String? {
        val html = LinkSniffer.fetchText(page, agent, cookie) ?: return null
        val candidates = ArrayList<String>()
        Regex("(https?:)?//[^\"'<>\\s]+").findAll(html).forEach { match ->
            candidates.add(LinkSniffer.resolveAgainst(page, match.value))
        }
        Regex("(href|src)\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).findAll(html).forEach { match ->
            candidates.add(LinkSniffer.resolveAgainst(page, match.groupValues[2]))
        }
        for (candidate in candidates.distinct().take(24)) {
            if (!LinkSniffer.isDownloadable(candidate) && !LinkSniffer.isStream(candidate)) continue
            if (LinkSniffer.isStream(candidate)) return candidate
            val probe = LinkSniffer.probe(candidate, agent, cookie)
            if (probe.ok && probe.size > 0 && LinkSniffer.confirmed(probe, probe.mime)) return candidate
        }
        return null
    }
}
