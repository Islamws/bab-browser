package com.islamws.bab

/**
 * The name Bab gives when it asks a server for a file.
 *
 * Some hosts hand a file to a browser and an nginx 403 to anything else, and the
 * test is the full User-Agent string, not merely a word of it: "Bab/1.0" and
 * "okhttp" are refused, and so is a bare "Mozilla/5.0". So every request Bab
 * makes for a file carries the string the page's own browser sends, taken from
 * the WebView. There is no empty case: a request with no name is exactly what a
 * stranger looks like to those hosts.
 */
object Agents {

    /** Only used before a WebView has been created, and in tests. */
    const val FALLBACK =
        "Mozilla/5.0 (Linux; Android 11; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/120.0.0.0 Mobile Safari/537.36"

    @Volatile
    private var browser: String? = null

    /** The browser's own string, remembered the first time it is known. */
    fun remember(agent: String?) {
        val clean = agent?.trim()
        if (!clean.isNullOrEmpty()) browser = clean
    }

    fun browserAgent(): String? = browser

    /**
     * What to send: the browser's own string; the one the page was fetched with
     * when that is all we have; otherwise a browser string rather than nothing.
     */
    fun effective(stored: String?): String {
        browser?.takeIf { it.isNotBlank() }?.let { return plain(it) }
        stored?.trim()?.takeIf { it.isNotBlank() }?.let { return plain(it) }
        return plain(FALLBACK)
    }

    /**
     * The same string with the marks of an embedded browser taken out: the "wv"
     * token and the "Version/4.0" token. Some hosts refuse anything that looks
     * like a WebView, and a phone browser sends neither.
     */
    fun plain(agent: String): String {
        var out = agent.replace("; wv", "").replace(" wv;", "").replace(" wv)", ")")
        out = out.replace("Version/4.0 ", "").replace(" Version/4.0", "")
        while (out.contains("  ")) out = out.replace("  ", " ")
        return out.trim()
    }
}
