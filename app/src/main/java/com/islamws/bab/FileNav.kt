package com.islamws.bab

/**
 * A link that turns out to be a file. Tapping a release asset goes through a
 * redirect to another host and comes back with a content-disposition rather than
 * a path ending in the ending, so the address alone does not always say it is a
 * file. These are the rules that decide it, kept apart from the WebView so they
 * can be checked.
 */
object FileNav {

    /** Endings that are a file and nothing else. */
    private val FILE_ENDINGS = setOf(
        "zip", "rar", "7z", "tar", "gz", "apk", "apks", "xapk", "exe", "msi", "dmg", "iso",
        "mp4", "mkv", "avi", "mov", "m4v", "webm", "flv", "ts",
        "mp3", "m4a", "aac", "ogg", "opus", "wav", "flac",
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
        "jpg", "jpeg", "png", "gif", "webp", "srt", "vtt"
    )

    /** Endings a browser is meant to show rather than save. */
    private val PAGE_ENDINGS = setOf(
        "html", "htm", "xhtml", "php", "asp", "aspx", "jsp", "js", "css", "json", "xml", "svg", "txt"
    )

    /** The last part of the address, without the query or the fragment. */
    fun lastPart(url: String): String =
        url.substringBefore('#').substringBefore('?').substringAfterLast('/')

    fun endingOf(url: String): String {
        val part = lastPart(url).lowercase()
        val dot = part.lastIndexOf('.')
        return if (dot <= 0 || dot == part.length - 1) "" else part.substring(dot + 1)
    }

    /** The address itself says it is a file: a known ending that is never a page. */
    fun looksLikeFile(url: String): Boolean = endingOf(url) in FILE_ENDINGS

    fun looksLikePage(url: String): Boolean = endingOf(url) in PAGE_ENDINGS

    /**
     * An address with nothing to say: no ending at all, or one nobody knows. The
     * response has to answer for it, which is what the probe is for.
     */
    fun needsProbe(url: String): Boolean {
        val ending = endingOf(url)
        return ending.isEmpty() || (ending !in FILE_ENDINGS && ending !in PAGE_ENDINGS)
    }

    /** A download-ish address, worth a look before the page loads it. */
    fun suspicious(url: String, pageHost: String?): Boolean {
        if (looksLikeFile(url) || looksLikePage(url)) return false
        val path = url.substringBefore('?').lowercase()
        val host = Urls.host(url)
        val otherHost = pageHost != null && pageHost.isNotEmpty() && !host.endsWith(pageHost) && !pageHost.endsWith(host)
        return otherHost || path.contains("download") || path.contains("/releases/") || path.contains("/get/")
    }

    /**
     * Google's and YouTube's own pages are never fetched a second time on the
     * side. Signing in hands over one-time tickets from host to host
     * (accounts.google.com, accounts.youtube.com, www.youtube.com/signin): a
     * side request spends the ticket before the page can, and comes from
     * something that is not the browser, so Google refuses the sign-in.
     */
    fun mayProbe(url: String, pageHost: String?): Boolean =
        !UserAgents.isGoogleSite(Urls.host(url)) && suspicious(url, pageHost)

    /**
     * Whether a response is a file rather than a page. A disposition of
     * attachment settles it; otherwise the type does, and anything a browser
     * cannot show - a zip, an apk, an unknown binary - is a file.
     */
    fun isFileResponse(mime: String?, disposition: String?): Boolean {
        val said = (disposition ?: "").lowercase()
        if (said.contains("attachment")) return true
        val type = (mime ?: "").lowercase().trim()
        if (type.isEmpty()) return false
        if (type.startsWith("text/html") || type.startsWith("application/xhtml")) return false
        if (type.startsWith("text/")) return false
        if (type.startsWith("image/")) return false
        if (type.startsWith("application/json") || type.startsWith("application/xml")) return false
        if (type.startsWith("application/javascript")) return false
        if (type.startsWith("video/") || type.startsWith("audio/")) return true
        if (type.startsWith("application/")) return true
        return false
    }

    /** Where an address should go when Bab is handed it, before any response. */
    enum class Route { DOWNLOAD, PAGE }

    /**
     * An address that names a file goes to the downloader, whether he tapped it
     * in a page, pasted it in the address bar, or arrived from another app with
     * it. Anything else is opened as a page and the response decides.
     */
    fun route(url: String): Route = if (looksLikeFile(url)) Route.DOWNLOAD else Route.PAGE

    /** The name to save it under: the response's own suggestion, else the address. */
    fun fileName(disposition: String?, url: String): String? {
        val fromHeader = Urls.fileNameFromDisposition(disposition)
        if (fromHeader != null && fromHeader.isNotBlank()) return fromHeader
        val last = lastPart(url)
        return last.ifBlank { null }
    }
}
