package com.islamws.bab

/**
 * What a server's answer says about the file before any of it is kept: how big
 * it is, and whether the server serves it in pieces.
 *
 * The pieces matter more than the size. A server that answers a one-byte range
 * with a 206 will answer several ranges at once, and the file can be fetched on
 * several connections; a server that answers 200 to the same request is going
 * to send the whole file on one connection however it is asked, so Bab asks
 * once and then gets out of the way.
 *
 * Kept here, apart from the network code, so the reading is testable without a
 * device.
 */
object Ranges {

    /** The size the answer named, and whether the server serves pieces. */
    class Sized(val total: Long, val pieces: Boolean)

    /**
     * Reads one answer.
     *
     * A 206 carries the file's size after the slash of its Content-Range, which
     * is the only place it appears when the answer is a piece. A 200 is the
     * whole file, so its Content-Length is the size and the server does not
     * serve pieces. Anything else says nothing.
     */
    fun read(code: Int, contentRange: String?, contentLength: Long): Sized {
        val length = if (contentLength > 0) contentLength else 0L
        val total = contentRange?.substringAfterLast('/', "")?.trim()?.toLongOrNull() ?: 0L
        return when {
            code == 206 && total > 0 -> Sized(total, true)
            code == 206 -> Sized(length, true)
            code in 200..299 -> Sized(length, false)
            else -> Sized(0L, false)
        }
    }

    /** A Content-Range's size, or 0 when it names none. */
    fun totalOf(contentRange: String?): Long =
        contentRange?.substringAfterLast('/', "")?.trim()?.toLongOrNull() ?: 0L
}
