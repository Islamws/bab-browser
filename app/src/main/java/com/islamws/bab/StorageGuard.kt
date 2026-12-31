package com.islamws.bab

import java.io.File

/**
 * A write that failed because of the phone, not the network: the storage is
 * full, gone or read-only. Such a download is stopped at once and what it has
 * is kept, instead of being asked again and again as if the line had dropped.
 * The idea is from AB Download Manager (Apache-2.0), written anew for Bab.
 */
object StorageGuard {

    class StorageException(cause: Throwable) : java.io.IOException(cause.message, cause)

    private val WORDS = listOf(
        "ENOSPC", "No space left", "EDQUOT", "EROFS", "Read-only file system",
        "EIO", "I/O error", "ENODEV", "No such device"
    )

    /** True when [error] or one of its causes is the storage, or the folder's volume is no longer there. */
    fun isStorage(error: Throwable?, folder: File? = null): Boolean {
        if (folder != null && gone(folder)) return true
        var e = error
        var depth = 0
        while (e != null && depth < 8) {
            if (e is StorageException) return true
            if (android.os.Build.VERSION.SDK_INT >= 21 && e is android.system.ErrnoException) {
                val n = e.errno
                if (n == android.system.OsConstants.ENOSPC || n == android.system.OsConstants.EDQUOT ||
                    n == android.system.OsConstants.EROFS || n == android.system.OsConstants.EIO ||
                    n == android.system.OsConstants.ENODEV
                ) return true
            }
            if (textSaysStorage(e.message)) return true
            e = e.cause
            depth++
        }
        return false
    }

    fun textSaysStorage(message: String?): Boolean {
        if (message.isNullOrEmpty()) return false
        return WORDS.any { message.contains(it, ignoreCase = true) }
    }

    private fun gone(folder: File): Boolean = try {
        val state = android.os.Environment.getExternalStorageState(folder)
        state != android.os.Environment.MEDIA_MOUNTED && state != android.os.Environment.MEDIA_UNKNOWN
    } catch (e: Throwable) {
        false
    }

    /** What the row says. */
    fun note(error: Throwable?, folder: File?): String {
        val full = (error?.let { causeText(it) } ?: "").let {
            it.contains("ENOSPC", true) || it.contains("No space", true) || it.contains("EDQUOT", true)
        } || (folder != null && try { folder.usableSpace in 0..(1024L * 1024L) } catch (e: Throwable) { false })
        return if (full) {
            "The phone's storage is full, so Bab stopped. What it had is kept: free some space and tap Retry"
        } else {
            "The storage could not be written, so Bab stopped. What it had is kept: tap Retry when it is back"
        }
    }

    private fun causeText(error: Throwable): String {
        val out = StringBuilder()
        var e: Throwable? = error
        var depth = 0
        while (e != null && depth < 8) {
            out.append(e.message ?: "").append(' ')
            e = e.cause
            depth++
        }
        return out.toString()
    }
}
