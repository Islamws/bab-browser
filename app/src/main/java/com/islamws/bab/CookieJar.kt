package com.islamws.bab

/**
 * The cookies one job carries, from the page that hands out its address to the
 * last byte of the file.
 *
 * A download page sets a session when it is loaded, and the form that mints the
 * address answers a plain "Security error" page without that session. So the jar
 * is filled by the page fetch, spent by the form submission, and then used for
 * every request the job makes - never a second, empty jar somewhere else.
 */
class CookieJar(initial: String? = null) {

    private val cookies = LinkedHashMap<String, String>()

    init {
        addFrom(initial)
    }

    /** What goes on the wire, or null when the jar is empty. */
    fun header(): String? {
        if (cookies.isEmpty()) return null
        return cookies.entries.joinToString("; ") { it.key + "=" + it.value }
    }

    fun isEmpty(): Boolean = cookies.isEmpty()

    fun names(): List<String> = cookies.keys.toList()

    /** Reads a Cookie header ("a=1; b=2"). */
    fun addFrom(header: String?) {
        if (header.isNullOrBlank()) return
        header.split(";").forEach { part ->
            val pair = part.trim()
            val cut = pair.indexOf('=')
            if (cut > 0) {
                val name = pair.substring(0, cut).trim()
                val value = pair.substring(cut + 1).trim()
                if (name.isNotEmpty()) cookies[name] = value
            }
        }
    }

    /**
     * Reads Set-Cookie headers. Only the name and value are kept: the attributes
     * belong to a browser's rules about hosts and paths, and every request this
     * job makes is for the same page or the file it handed out.
     */
    fun absorb(setCookieHeaders: List<String>?) {
        if (setCookieHeaders == null) return
        setCookieHeaders.forEach { line ->
            val first = line.substringBefore(';').trim()
            val cut = first.indexOf('=')
            if (cut > 0) {
                val name = first.substring(0, cut).trim()
                val value = first.substring(cut + 1).trim()
                if (name.isEmpty()) return@forEach
                val dead = line.contains("Max-Age=0", true) ||
                    line.contains("Expires=Thu, 01 Jan 1970", true)
                if (dead) cookies.remove(name) else cookies[name] = value
            }
        }
    }

    /** The jar as it would be written down, for the job record. */
    fun asHeader(): String? = header()
}
