package com.islamws.bab

import java.net.HttpURLConnection

/** One byte asked for, to learn how big the file behind an address is. Off the main thread. */
object LinkProbe {

    /** The size of the file, or -1 when the server does not say (or does not answer). */
    fun size(context: android.content.Context, url: String, agent: String?, cookie: String?): Long {
        var c: HttpURLConnection? = null
        return try {
            c = Net.open(Urls.encodedRequest(url))
            c.connectTimeout = 15000
            c.readTimeout = 15000
            c.instanceFollowRedirects = true
            c.setRequestProperty("Range", "bytes=0-0")
            agent?.takeIf { it.isNotBlank() }?.let { c.setRequestProperty("User-Agent", it) }
            cookie?.takeIf { it.isNotBlank() }?.let { c.setRequestProperty("Cookie", it) }
            SiteLogins.authorization(context, url, agent)?.let { c.setRequestProperty("Authorization", it) }
            val code = c.responseCode
            when (code) {
                206 -> totalOf(c.getHeaderField("Content-Range"))
                in 200..299 -> c.getHeaderField("Content-Length")?.trim()?.toLongOrNull() ?: -1L
                else -> -1L
            }
        } catch (e: Throwable) {
            -1L
        } finally {
            try {
                c?.disconnect()
            } catch (ignored: Throwable) {
                // gone
            }
        }
    }

    /** "bytes 0-0/12345" is 12345; "*" or nothing is unknown. */
    fun totalOf(contentRange: String?): Long =
        contentRange?.substringAfterLast('/')?.trim()?.toLongOrNull() ?: -1L

    /** What to do with a new link: carry on, start over, or say it would not answer. */
    enum class Verdict { SAME_FILE, OTHER_SIZE, NO_ANSWER }

    fun verdict(oldTotal: Long, newTotal: Long): Verdict = when {
        newTotal < 0 -> Verdict.NO_ANSWER
        oldTotal <= 0 || newTotal == oldTotal -> Verdict.SAME_FILE
        else -> Verdict.OTHER_SIZE
    }
}
