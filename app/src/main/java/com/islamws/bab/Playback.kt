package com.islamws.bab

/**
 * What the page's own player asked for, and whether Bab got in its way.
 *
 * A video that sits at 00:00 with nothing said is the worst kind of failure: the
 * page looks fine and the reason is invisible. This keeps the last media request
 * - the file, the manifest or the segment - with the host, the kind, and whether
 * Bab blocked it, so the reason can be read instead of guessed.
 */
object Playback {

    class Seen(val url: String, val kind: String, val blocked: Boolean, val at: Long)

    @Volatile
    private var last: Seen? = null

    private val SEGMENTS = listOf("ts", "m4s", "m4v", "m4f", "cmfv", "cmfa", "aac")

    /** Whether this request is the player's own traffic, which Bab leaves alone. */
    fun isPlayback(url: String, kind: String): Boolean {
        if (kind == "media") return true
        val path = url.substringBefore('#').substringBefore('?').lowercase()
        val ext = if (path.contains('.')) path.substringAfterLast('.') else ""
        if (ext in SEGMENTS) return true
        return ext == "m3u8" || ext == "mpd" || ext == "mp4" || ext == "webm" ||
            ext == "m4a" || ext == "mp3" || ext == "aac" || ext == "ogg" || ext == "opus"
    }

    fun note(url: String, kind: String, blocked: Boolean) {
        if (!isPlayback(url, kind)) return
        last = Seen(url, kind, blocked, System.currentTimeMillis())
    }

    fun last(): Seen? = last

    @Volatile
    private var popupUrl: String? = null

    @Volatile
    private var popupAt: Long = 0L

    @Volatile
    private var pageError: String? = null

    /**
     * A window the page tried to open. A player that opens its advertisement in a
     * popup and finds the popup refused often reloads the whole page instead of
     * playing, so this is worth knowing about.
     */
    fun popup(url: String?, gesture: Boolean) {
        popupUrl = (if (gesture) "his tap opened " else "the page opened ") + (url ?: "a blank window")
        popupAt = System.currentTimeMillis()
    }

    fun lastPopup(): String? = popupUrl

    /** The page's own complaint, when it makes one. */
    fun console(text: String?) {
        val clean = text?.trim().orEmpty()
        if (clean.isEmpty()) return
        if (!clean.contains("error", true) && !clean.contains("fail", true) &&
            !clean.contains("denied", true) && !clean.contains("refused", true)
        ) return
        pageError = clean.take(300)
    }

    fun lastPageError(): String? = pageError

    /** One line for Settings, or null when nothing has played yet. */
    fun line(): String? {
        val seen = last ?: return null
        val host = Urls.host(seen.url)
        val what = if (seen.kind == "media") "media" else LinkSniffer.kind(seen.url).lowercase()
        return if (seen.blocked) {
            "Bab blocked the player's last request (" + what + " from " + host + ")"
        } else {
            "The player's last request was " + what + " from " + host + ", which Bab passed through"
        }
    }
}
