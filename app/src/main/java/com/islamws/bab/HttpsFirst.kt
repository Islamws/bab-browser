package com.islamws.bab

/**
 * An http:// link is tried over https first, the way current browsers do.
 * A site that has no working https is remembered, and from then on it is
 * opened as it was asked for. Addresses that only make sense on a home
 * network (an IP, localhost, a .local name, an explicit port) are left alone.
 */
object HttpsFirst {

    /** The https address to try instead, or null to open the link as it is. */
    fun upgrade(url: String, httpOnly: Set<String>): String? {
        if (!url.startsWith("http://", ignoreCase = true)) return null
        val rest = url.substring(7)
        val authority = rest.substringBefore('/').substringBefore('?').substringBefore('#')
        if (authority.isEmpty() || authority.contains('@') || authority.contains(':')) return null
        val host = authority.lowercase().trimEnd('.')
        if (!host.contains('.') || host == "localhost" || host.endsWith(".local") || host.endsWith(".lan")) return null
        if (Regex("^[0-9.]+$").matches(host)) return null
        if (host in httpOnly) return null
        return "https://" + rest
    }

    /** The site a failed upgrade is remembered under. */
    fun hostOf(url: String): String =
        url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
            .substringBefore(':').lowercase().trimEnd('.')

    /** True when strict HTTPS-Only should ask before opening an unencrypted public http:// address. */
    fun needsHttpWarning(url: String, strictHttps: Boolean, allowedHosts: Set<String>): Boolean {
        if (!strictHttps) return false
        if (!url.startsWith("http://", ignoreCase = true)) return false
        val host = hostOf(url)
        if (host.isEmpty() || !host.contains('.') || host == "localhost" ||
            host.endsWith(".local") || host.endsWith(".lan")
        ) {
            return false
        }
        if (Regex("^[0-9.]+$").matches(host)) return false
        return host !in allowedHosts
    }
}
