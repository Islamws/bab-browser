package com.islamws.bab

import java.net.HttpURLConnection
import java.util.concurrent.ConcurrentHashMap

/**
 * The first answer for a file, held open until the downloader takes it.
 *
 * A browser asks for a file once: the answer that says "this is a file" is
 * the same answer whose bytes are saved. Some links work exactly once, so a
 * size probe followed by a second request for the bytes gets a 403 on the
 * second, while any browser that is handed the link downloads it. Here the
 * tap's own request is made once, and the downloader carries on reading it.
 */
object Handoff {

    /** How long an answer is held for him to say yes before it is let go. */
    private const val KEEP_MS = 5 * 60 * 1000L

    class Live(
        val url: String,
        val connection: HttpURLConnection,
        val code: Int,
        val mime: String?,
        val size: Long,
        val disposition: String?,
        val at: Long = System.currentTimeMillis()
    )

    private val held = ConcurrentHashMap<String, Live>()

    /**
     * Asks for [url] once, the way the page's browser would, and answers with
     * the open connection when the server said yes. Nothing is read from the
     * body here.
     */
    fun open(url: String, agent: String, cookie: String?, referer: String?): Live? {
        val connection = Net.open(Urls.encodedRequest(url))
        return try {
            connection.connectTimeout = 15000
            connection.readTimeout = 20000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", agent)
            referer?.takeIf { it.isNotBlank() }?.let { connection.setRequestProperty("Referer", it) }
            cookie?.takeIf { it.isNotBlank() }?.let { connection.setRequestProperty("Cookie", it) }
            connection.setRequestProperty("Accept", "*/*")
            connection.connect()
            val code = connection.responseCode
            if (code !in 200..299) {
                connection.disconnect()
                return null
            }
            Live(
                url = url,
                connection = connection,
                code = code,
                mime = connection.contentType,
                size = connection.contentLengthLong,
                disposition = connection.getHeaderField("Content-Disposition")
            )
        } catch (e: Throwable) {
            try {
                connection.disconnect()
            } catch (ignored: Throwable) {
                // already gone
            }
            null
        }
    }

    /** Holds an answer for the downloader; older ones are let go. */
    fun keep(live: Live) {
        sweep()
        held.put(live.url, live)?.let { old -> if (old !== live) close(old) }
    }

    /** The held answer for this address, if it is still fresh; it is no longer held after. */
    fun take(url: String): Live? {
        val live = held.remove(url) ?: return null
        if (System.currentTimeMillis() - live.at > KEEP_MS) {
            close(live)
            return null
        }
        return live
    }

    /** He said no: the answer is closed. */
    fun drop(url: String) {
        held.remove(url)?.let { close(it) }
    }

    fun isHeld(url: String): Boolean = held.containsKey(url)

    private fun sweep() {
        val now = System.currentTimeMillis()
        held.entries.removeAll { (_, live) ->
            val stale = now - live.at > KEEP_MS
            if (stale) close(live)
            stale
        }
    }

    private fun close(live: Live) {
        try {
            live.connection.disconnect()
        } catch (ignored: Throwable) {
            // already gone
        }
    }
}
