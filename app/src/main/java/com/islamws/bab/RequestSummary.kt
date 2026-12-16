package com.islamws.bab

/**
 * How Bab asked for a file, in words, for the row's own card. A refusal on a
 * signed link is almost always decided by one of these, so they are shown rather
 * than left to guesswork - and the cookie itself is never written down, only
 * whether one was attached.
 */
object RequestSummary {

    fun of(
        referer: String?,
        agent: String?,
        cookie: String?,
        range: String?,
        attempt: String? = null
    ): String {
        val lines = ArrayList<String>()
        lines.add("GET" + (if (range == null) " · no Range" else " · Range: " + range) + (if (attempt == null) "" else " · " + attempt))
        lines.add("Referer: " + (referer?.takeIf { it.isNotBlank() } ?: "none"))
        lines.add("User-Agent: " + (agent?.takeIf { it.isNotBlank() } ?: "none (a plain request)"))
        lines.add(
            "Cookie: " + when {
                cookie.isNullOrBlank() -> "none"
                else -> "attached (" + cookie.length + " characters)"
            }
        )
        return lines.joinToString("\n")
    }
}
