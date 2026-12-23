package com.islamws.bab

import android.webkit.CookieManager
import android.webkit.WebStorage

/**
 * "Clear when Bab closes": cookies, site storage, the cache and history go,
 * except for the sites he keeps, which stay signed in. Off unless he turns it
 * on. It runs when Bab is closed with Back, and again whenever Bab starts from
 * nothing, since a phone that ends Bab in the background never says so.
 */
object ExitClean {

    /** The sites to keep, one per line as he typed them, made plain. */
    fun keepList(text: String): List<String> =
        text.split('\n', ',', ' ').map { DesktopSite.key(Urls.host(if (it.contains("://")) it else "https://" + it.trim())) }
            .filter { it.isNotBlank() && it.contains('.') }.distinct()

    /** True when an origin or cookie host belongs to a kept site. */
    fun kept(host: String, keep: List<String>): Boolean {
        val h = host.lowercase().trimStart('.')
        return keep.any { h == it || h.endsWith(".$it") }
    }

    /** Each "name=value" of a cookie line, in order, without empty ones. */
    fun cookiePairs(line: String?): List<String> =
        line.orEmpty().split(';').map { it.trim() }.filter { it.contains('=') && it.substringBefore('=').isNotBlank() }

    /**
     * Clears one cookie jar, then puts back the kept sites' cookies. Android
     * cannot list a jar, so the kept ones are read first by asking for each
     * site's address. They come back valid for a year.
     */
    fun clearCookies(manager: CookieManager, keep: List<String>, done: () -> Unit) {
        val saved = LinkedHashMap<String, List<String>>()
        keep.forEach { site ->
            val pairs = (cookiePairs(manager.getCookie("https://$site")) + cookiePairs(manager.getCookie("https://www.$site")))
                .distinctBy { it.substringBefore('=') }
            if (pairs.isNotEmpty()) saved[site] = pairs
        }
        manager.removeAllCookies {
            saved.forEach { (site, pairs) ->
                pairs.forEach { pair ->
                    manager.setCookie("https://$site", "$pair; Domain=$site; Path=/; Max-Age=31536000; Secure")
                }
            }
            manager.flush()
            done()
        }
    }

    /** Site storage of every site not kept. */
    fun clearStorage(storage: WebStorage, keep: List<String>) {
        storage.getOrigins { origins ->
            origins?.keys?.forEach { origin ->
                val o = origin?.toString() ?: return@forEach
                if (!kept(Urls.host(o), keep)) storage.deleteOrigin(o)
            }
        }
    }
}
