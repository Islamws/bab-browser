package com.islamws.bab

/**
 * The page translated in place through Google's page proxy, which serves
 * www.example.com as www-example-com.translate.goog with the language in
 * the query. The same tab, the page's own links keep translating, and the
 * proxy's address turns back into the original one for "Show original".
 */
object Translate {

    private const val SUFFIX = ".translate.goog"

    fun isTranslated(url: String): Boolean = Urls.host(url).endsWith(SUFFIX)

    fun urlFor(url: String, language: String): String? {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null
        val scheme = url.substringBefore("://")
        val rest = url.substringAfter("://")
        val authority = rest.substringBefore('/').substringBefore('?').substringBefore('#')
        if (authority.isEmpty() || authority.contains(':') || authority.contains('@')) return null
        if (authority.endsWith(SUFFIX)) return url
        val host = authority.lowercase().replace("-", "--").replace('.', '-')
        var tail = rest.substring(authority.length)
        val fragment = if (tail.contains('#')) "#" + tail.substringAfter('#') else ""
        tail = tail.substringBefore('#')
        val path = tail.substringBefore('?').ifEmpty { "/" }
        val query = if (tail.contains('?')) tail.substringAfter('?') else ""
        val lang = language.ifEmpty { "ar" }
        val params = "_x_tr_sl=auto&_x_tr_tl=$lang&_x_tr_hl=$lang&_x_tr_pto=wapp"
        val joined = if (query.isEmpty()) params else "$query&$params"
        if (scheme != "https") return null
        return "https://" + host + SUFFIX + path + "?" + joined + fragment
    }

    /** The page's own address for a translated one, or null if it is not one. */
    fun originalOf(url: String): String? {
        if (!isTranslated(url)) return null
        val rest = url.substringAfter("://")
        val authority = rest.substringBefore('/').substringBefore('?').substringBefore('#')
        val coded = authority.removeSuffix(SUFFIX)
        val host = coded.replace("--", "\u0000").replace('-', '.').replace('\u0000', '-')
        var tail = rest.substring(authority.length)
        val fragment = if (tail.contains('#')) "#" + tail.substringAfter('#') else ""
        tail = tail.substringBefore('#')
        val path = tail.substringBefore('?')
        val kept = tail.substringAfter('?', "").split('&').filter { it.isNotEmpty() && !it.startsWith("_x_tr_") }
        val query = if (kept.isEmpty()) "" else "?" + kept.joinToString("&")
        return "https://" + host + path + query + fragment
    }
}
