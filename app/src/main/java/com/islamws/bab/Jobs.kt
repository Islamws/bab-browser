package com.islamws.bab

/** The states a download can be in, kept in one place so the UI and the
 *  service cannot disagree about the spelling. */
object Jobs {
    const val QUEUED = "queued"
    const val RUNNING = "running"
    const val PAUSED = "paused"
    const val DONE = "done"
    const val FAILED = "failed"
}

data class Job(
    val id: Long,
    val url: String,
    val name: String,
    val mime: String?,
    val total: Long,
    val done: Long,
    val status: String,
    val error: String?,
    val target: String?,
    val created: Long,
    /** The page he started it from: a hotlink-protected server wants these. */
    val referer: String? = null,
    val agent: String? = null,
    val cookie: String? = null,
    /** The address as it went on the wire, and what came back. */
    val sentUrl: String? = null,
    val statusCode: Int = 0,
    val bodySnippet: String? = null,
    /** How it was asked: method, referer, agent, whether a cookie was sent, range. */
    val reqHeaders: String? = null,
    /** The name the page itself was loaded with, for the card to compare. */
    val pageAgent: String? = null,
    /** How the address in use was minted, in words. */
    val mint: String? = null,
    /** What to do with the file once it arrives: [Remux.SOUND] keeps only the sound. */
    val remux: String? = null,
    /** When the row last changed: the newest finish is the one the shade shows. */
    val updated: Long = 0
)

data class Part(val idx: Int, val start: Long, val end: Long, val done: Long)
