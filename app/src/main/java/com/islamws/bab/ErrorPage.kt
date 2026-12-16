package com.islamws.bab

/**
 * The page shown when a page does not load: what failed, and two ways out -
 * try again, or clear what that one site keeps on the phone and try again. A
 * site's broken offline copy (its service worker) fails every visit with
 * net::ERR_FAILED while a private tab, with nothing stored, opens it fine.
 */
object ErrorPage {

    enum class Action { RETRY, FRESH }

    private const val SCHEME = "bab-error:"

    fun actionOf(url: String): Action? = when (url) {
        SCHEME + "retry" -> Action.RETRY
        SCHEME + "fresh" -> Action.FRESH
        else -> null
    }

    /** The site with and without www, as https and http: all one site to him. */
    fun originsFor(url: String): List<String> {
        val host = Urls.host(url).lowercase()
        if (host.isEmpty()) return emptyList()
        val bare = host.removePrefix("www.")
        val hosts = linkedSetOf(host, bare, "www.$bare")
        return hosts.flatMap { listOf("https://$it", "http://$it") }
    }

    fun html(url: String, description: String?): String {
        val button = "display:block;margin:14px 0;padding:14px 18px;border-radius:14px;" +
            "text-decoration:none;font-weight:bold;text-align:center;"
        return "<html><head><meta name='viewport' content='width=device-width,initial-scale=1'></head>" +
            "<body style='background:#1a1030;color:#f2eff4;font-family:sans-serif;padding:40px 24px'>" +
            "<h3>This page did not load</h3>" +
            "<p style='color:#b3afba;word-break:break-all'>" + escape(url) + "</p>" +
            "<p style='color:#b3afba'>" + escape(description ?: "") + "</p>" +
            "<a href='" + SCHEME + "retry' style='" + button + "background:#cbb8f5;color:#1a1030'>Try again</a>" +
            "<a href='" + SCHEME + "fresh' style='" + button + "background:#2b2140;color:#f2eff4'>" +
            "Clear this site's data and try again</a>" +
            "<p style='color:#8d879a;font-size:13px'>If it opens in a private tab but not here, " +
            "what the site stored on the phone is broken: clearing it fixes that. " +
            "You may have to sign in to this site again.</p>" +
            "</body></html>"
    }

    private fun escape(text: String): String = text
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&#39;")
}
