package com.islamws.bab

/** Whether a download fits on the phone before it starts, not halfway through. */
object Space {

    /** Room kept free besides the file, so the phone is not left with nothing. */
    const val MARGIN = 20L * 1024 * 1024

    /** Bytes still to come: the whole less what has already arrived. */
    fun needed(total: Long, arrived: Long): Long = (total - arrived.coerceAtLeast(0L)).coerceAtLeast(0L)

    fun enough(free: Long, needed: Long): Boolean = needed <= 0L || free < 0L || free >= needed + MARGIN

    fun size(bytes: Long): String = when {
        bytes >= 1024L * 1024 * 1024 -> String.format(java.util.Locale.US, "%.1f GB", bytes / (1024.0 * 1024 * 1024))
        bytes >= 1024L * 1024 -> String.format(java.util.Locale.US, "%.0f MB", bytes / (1024.0 * 1024))
        else -> String.format(java.util.Locale.US, "%.0f KB", bytes / 1024.0)
    }

    fun note(free: Long, needed: Long): String =
        "Not enough free space: this file needs " + size(needed) + " more and the phone has " + size(free) + " free"
}
