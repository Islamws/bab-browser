package com.islamws.bab

/**
 * The last few decisions Bab made about a page he asked for.
 *
 * Guessing at why a link did not open has cost two builds. Every main-frame
 * navigation now leaves a line here: the site, whether it was allowed, and the
 * rule that stopped it, if one did.
 *
 * Only the site is kept. No path, no query, no fragment, no user name: an
 * address can carry what he searched for, a one-time token, or the account he
 * is signing in with, and this record is shown on a Settings screen he might
 * screenshot. The site and the rule are what answer the question; nothing else
 * is needed to answer it.
 *
 * Nothing here is written for a private tab: those navigations are not recorded
 * at all, because a private tab is not a place Bab keeps a record of.
 */
object NavLog {

    /** How many steps are kept: enough to cover one page and the link he tapped. */
    const val KEEP = 30

    /** One decision: the site, what Bab did, and why. */
    data class Step(val host: String, val what: String, val why: String)

    private val steps = ArrayList<Step>()

    /**
     * A private tab runs in its own process (PrivateActivity is declared with
     * android:process=":private"), so the whole record can be turned off by
     * asking which process this is. Nothing from a private tab is kept, not
     * even in memory: the private process holds an empty record for its life.
     */
    internal fun keepsNothing(processName: String?): Boolean =
        processName != null && processName.endsWith(":private")

    private fun privateProcess(): Boolean {
        val name = try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                android.app.Application.getProcessName()
            } else {
                null
            }
        } catch (e: Throwable) {
            null
        }
        return keepsNothing(name)
    }

    fun record(url: String, what: String, why: String) {
        if (privateProcess()) return
        val site = siteOf(url)
        if (site.isEmpty()) return
        synchronized(steps) {
            steps.add(0, Step(site, what, why))
            while (steps.size > KEEP) steps.removeAt(steps.size - 1)
        }
    }

    /** Newest first. */
    fun recent(): List<Step> = synchronized(steps) { ArrayList(steps) }

    fun clear() {
        synchronized(steps) { steps.clear() }
    }

    /**
     * The site an address belongs to, and nothing else: the user name, the port,
     * the path, the query and the fragment are all dropped. An address with no
     * site (a file the page built, a data address) has nothing worth keeping.
     */
    fun siteOf(url: String): String {
        if (url.isBlank()) return ""
        val clean = url.trim()
        if (!clean.contains("://")) return ""
        // Only a web address has a site worth naming; a file the page built and
        // a data address have nothing to say and are not recorded.
        val scheme = clean.substringBefore("://").lowercase()
        if (scheme != "http" && scheme != "https") return ""
        var host = clean.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
        host = host.substringAfterLast('@')
        if (host.startsWith("[")) {
            // An IPv6 literal in brackets, with or without a port.
            val close = host.indexOf(']')
            host = if (close > 0) host.substring(0, close + 1) else host
            return host.lowercase()
        }
        host = host.substringBefore(':').lowercase().trimEnd('.')
        if (host.isEmpty() || host.any { it == ' ' }) return ""
        // A host has at least one dot, or it is the machine itself.
        if (!host.contains('.') && host != "localhost") return ""
        return host
    }
}
