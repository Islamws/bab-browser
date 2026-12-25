package com.islamws.bab

import android.net.Uri

/**
 * Takes the tracking tags out of a link before he copies or shares it:
 * utm_source and the rest, Facebook's fbclid, Google's gclid and the like.
 * They only tell the next site where the link came from; the page they lead
 * to is the same without them. Anything that is not such a tag stays exactly
 * as it was, in the same order, so a link that needs its query still works.
 */
object LinkCleaner {

    /** Tags that are tracking wherever they appear. */
    private val ALWAYS = setOf(
        "fbclid", "gclid", "dclid", "gbraid", "wbraid", "gclsrc", "msclkid", "yclid",
        "twclid", "ttclid", "li_fat_id", "mc_cid", "mc_eid", "igshid", "igsh",
        "_hsenc", "_hsmi", "mkt_tok", "oly_anon_id", "oly_enc_id", "vero_id", "vero_conv",
        "_ga", "_gl", "srsltid"
    )

    /** Tags that are tracking only on these sites; elsewhere they may mean something. */
    private val PER_SITE = mapOf(
        "youtube.com" to setOf("si", "pp"),
        "youtu.be" to setOf("si"),
        "spotify.com" to setOf("si", "context"),
        "x.com" to setOf("s", "t", "ref_src", "ref_url"),
        "twitter.com" to setOf("s", "t", "ref_src", "ref_url"),
        "instagram.com" to setOf("utm_medium", "img_index"),
        "tiktok.com" to setOf("_r", "_t", "is_from_webapp", "sender_device", "sender_web_id", "share_app_id")
    )

    fun isTracking(name: String, host: String): Boolean {
        val n = name.lowercase()
        if (n.startsWith("utm_") || n in ALWAYS) return true
        val h = host.lowercase().removePrefix("www.").removePrefix("m.").removePrefix("open.")
        return PER_SITE.entries.any { (site, tags) -> (h == site || h.endsWith(".$site")) && n in tags }
    }

    /** The link without its tracking tags; anything that is not an http(s) link comes back untouched. */
    fun clean(link: String): String {
        val text = link.trim()
        if (!text.startsWith("http://", true) && !text.startsWith("https://", true)) return link
        if (text.any { it.isWhitespace() }) return link
        val q = text.indexOf('?')
        if (q < 0) return link
        val hashAt = text.indexOf('#', q)
        val query = if (hashAt < 0) text.substring(q + 1) else text.substring(q + 1, hashAt)
        val fragment = if (hashAt < 0) "" else text.substring(hashAt)
        val host = hostOf(text.substring(0, q))
        val kept = query.split('&').filter { part ->
            if (part.isEmpty()) return@filter false
            val name = Uri.decode(part.substringBefore('='))
            !isTracking(name, host)
        }
        val base = text.substring(0, q)
        return base + (if (kept.isEmpty()) "" else "?" + kept.joinToString("&")) + fragment
    }

    private fun hostOf(beforeQuery: String): String {
        val afterScheme = beforeQuery.substringAfter("://")
        return afterScheme.substringBefore('/').substringBefore('#').substringAfter('@').substringBefore(':')
    }

    /** What is copied or shared: cleaned when he turned the setting on. */
    fun forSharing(link: String): String = if (Prefs.cleanLinks) clean(link) else link
}
