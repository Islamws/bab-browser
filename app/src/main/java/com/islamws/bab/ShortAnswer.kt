package com.islamws.bab

/**
 * A server can send a message ("too many connections") under the headers of
 * the file. The start of every answer to a range request is held until more
 * of it has come, so such a message never ends up in the finished file. The
 * idea is from Prism (MIT, Jan Sechovec and contributors), written anew.
 */
object ShortAnswer {

    /** This much of an answer is held before any of it is written. */
    const val HOLD = 64 * 1024

    /** Two answers the same, and no longer than this, are a message, not the file. */
    const val MESSAGE = 8 * 1024

    enum class Verdict {
        /** The first answer from here that broke off: not written, asked again. */
        WAIT,
        /** A server's message: not written. */
        MESSAGE,
        /** The file: the line just drops early, and it is written. */
        FILE
    }

    /**
     * Two answers from the same place that both broke off: a message when they
     * differ where the file can't, or when they are just the same short text.
     */
    fun isMessage(before: ByteArray, now: ByteArray): Boolean {
        val both = minOf(before.size, now.size)
        for (i in 0 until both) if (before[i] != now[i]) return true
        return before.size == now.size && now.size <= MESSAGE
    }

    fun judge(before: ByteArray?, now: ByteArray): Verdict = when {
        before == null -> Verdict.WAIT
        isMessage(before, now) -> Verdict.MESSAGE
        else -> Verdict.FILE
    }

    /**
     * A connection that worked and then is told to slow down is often only
     * counted once more by the server right after it was lost: asked again a
     * few times, it is not yet the server's limit.
     */
    const val WORKED_RETRIES = 3

    fun countsAsLimit(worked: Boolean, inRow: Int): Boolean = !worked || inRow > WORKED_RETRIES

    /** What the connection asks for, as Chrome does for media: the bytes as they are kept. */
    const val ENCODING = "identity;q=1, *;q=0"
}
