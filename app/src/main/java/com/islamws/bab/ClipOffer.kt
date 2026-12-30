package com.islamws.bab

/** Which copied text is worth offering as a download. */
object ClipOffer {

    /**
     * The link to offer, or null: the copied text must be one http(s) address
     * to a file, not one already offered.
     */
    fun pick(text: String?, lastOffered: String): String? {
        val t = text?.trim() ?: return null
        if (t.isEmpty() || t.length > 2048 || t.any { it.isWhitespace() }) return null
        if (!t.startsWith("http://") && !t.startsWith("https://")) return null
        if (t == lastOffered) return null
        if (!LinkSniffer.isDownloadable(t)) return null
        return t
    }
}
