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
    val updated: Long = 0,
    /** Higher goes first in the queue; "download this first" raises it. */
    val priority: Long = 0,
    /** The folder category he picked on the card; null means Bab decides. */
    val category: String? = null,
    /** This file waits for Wi-Fi even when the general setting is off. */
    val wifiOnly: Boolean = false,
    /** SHA-256 of the finished file, for the details sheet. */
    val sha256: String? = null
)

data class Part(val idx: Int, val start: Long, val end: Long, val done: Long)
