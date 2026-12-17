package com.islamws.bab

/**
 * The one question a transfer asks before it reads another byte: has anyone told
 * me to stop?
 *
 * It is asked about the job in hand, by its own id, because a download that is
 * paused or cancelled must stop even when another job started after it. The
 * connection itself is closed by the caller (dropConnections), so a blocking read
 * cannot outlive the decision.
 */
object Transfer {

    fun continues(paused: Boolean, cancelled: Boolean, stopped: Boolean): Boolean =
        !paused && !cancelled && !stopped

    /** The reason a transfer stopped, in words for the row. */
    fun why(paused: Boolean, cancelled: Boolean): String = when {
        cancelled -> "Cancelled"
        paused -> "Paused"
        else -> "Stopped"
    }
}
