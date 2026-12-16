package com.islamws.bab

/**
 * Whether a failed download is worth another try. A server that was busy, a
 * connection that dropped or a timeout is worth it; a page that is not there, a
 * refusal or a file the server will never send is not, and he is told why
 * instead of watching it try for ever.
 */
object Retry {

    const val MAX_ATTEMPTS = 3

    private val transientWords = listOf(
        "timeout", "timed out", "connection", "reset", "unable to resolve host",
        "temporarily", "try again", "broken pipe", "eof", "429", "500", "502", "503", "504"
    )

    private val permanentWords = listOf(
        "404", "403", "401", "410", "not found", "forbidden", "unauthorized",
        "no such file", "unsupported", "malformed"
    )

    fun isTransient(reason: String?): Boolean {
        if (reason.isNullOrBlank()) return true
        val text = reason.lowercase()
        if (permanentWords.any { text.contains(it) }) return false
        return transientWords.any { text.contains(it) }
    }

    fun shouldTryAgain(reason: String?, attemptsSoFar: Int): Boolean =
        attemptsSoFar < MAX_ATTEMPTS && isTransient(reason)
}
