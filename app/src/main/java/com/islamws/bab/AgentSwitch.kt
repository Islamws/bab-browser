package com.islamws.bab

/**
 * Moving between a desktop site and a phone site means changing the name Bab
 * sends. The engine reloads a loading page whose name changes, which dropped
 * the link he tapped and brought back the page he left, so a link that needs
 * the other name is loaded fresh instead of being let through.
 */
object AgentSwitch {

    fun needsFreshLoad(mainFrame: Boolean, current: String?, wanted: String): Boolean =
        mainFrame && wanted.isNotEmpty() && current != wanted

    /** The page he came from, as a browser would say it; nothing for a page of Bab's own. */
    fun headersFrom(from: String?): Map<String, String> {
        val page = from ?: return emptyMap()
        return if (page.startsWith("https://") || page.startsWith("http://")) {
            mapOf("Referer" to page)
        } else {
            emptyMap()
        }
    }
}
