package com.islamws.bab

/**
 * Which addresses belong in the Google tab: the sign-in itself and YouTube,
 * where his account is what he came for. Google Search stays in Bab. Inside
 * the Google tab every Google and YouTube page may load; a link to anywhere
 * else goes back to Bab.
 */
object GeckoHosts {

    /** YouTube's own hosts, and the account pages. */
    private val OPEN_HERE = listOf(
        "youtube.com", "youtu.be", "youtube-nocookie.com",
        "myaccount.google.com", "accounts.google.com", "accounts.youtube.com"
    )

    /** What the Google tab keeps once it is open: Google's and YouTube's own hosts. */
    private val FAMILY = listOf(
        "youtube.com", "youtu.be", "youtube-nocookie.com", "ytimg.com", "ggpht.com",
        "googlevideo.com", "gstatic.com", "googleusercontent.com", "googleapis.com",
        "google.com", "gmail.com", "withgoogle.com", "blogger.com"
    )

    private fun hostOf(url: String?): String {
        if (url.isNullOrBlank()) return ""
        return try {
            (java.net.URI(url.trim()).host ?: "").lowercase()
        } catch (e: Exception) {
            ""
        }
    }

    private fun under(host: String, domains: List<String>): Boolean =
        domains.any { host == it || host.endsWith(".$it") }

    /** Whether Bab should open this address in the Google tab rather than its own. */
    fun opensInGoogleTab(url: String?): Boolean {
        val host = hostOf(url)
        if (host.isEmpty()) return false
        if (!url!!.trim().lowercase().startsWith("http")) return false
        if (under(host, OPEN_HERE)) return true
        // Google's sign-in on its regional hosts and paths.
        return GoogleSignIn.isSignIn(url)
    }

    /** Whether the Google tab keeps this page, or hands it back to Bab. */
    fun staysInGoogleTab(url: String?): Boolean {
        val trimmed = url?.trim()?.lowercase() ?: return true
        // Its own inner pages (about:, data:, blob:) are never handed out.
        if (!trimmed.startsWith("http")) return true
        val host = hostOf(url)
        if (host.isEmpty()) return true
        if (under(host, FAMILY)) return true
        // google.de, google.com.eg and the rest.
        val bare = host.removePrefix("www.")
        return bare.startsWith("google.") || bare.contains(".google.")
    }
}
