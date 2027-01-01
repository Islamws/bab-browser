package com.islamws.bab

import java.util.Locale

/**
 * What a download row says under its name. Kept apart from the screen so it can
 * be checked without a phone: a running row has to show how far along it is, how
 * much has arrived, how many connections it settled on and what it is doing.
 */
object JobText {

    fun size(value: Long): String {
        if (value <= 0) return "0"
        val kb = value / 1024.0
        return if (kb < 1024) String.format(Locale.US, "%.0f KB", kb)
        else String.format(Locale.US, "%.1f MB", kb / 1024.0)
    }

    /** Why a download stays on one connection, said on its card after "1 connection". */
    object OneWhy {
        const val NO_PIECES = "the server won't send it in pieces"
        const val REFUSED = "the server refused more"
        const val REMEMBERED = "this server refused more before"
        const val SETTING = "as set in Settings"
    }

    fun state(job: Job, connections: Int, ahead: Int = 0, whyOne: String? = null): String {
        val parts = ArrayList<String>()
        when (job.status) {
            Jobs.RUNNING -> {
                if (job.total > 0) {
                    parts.add((job.done * 100 / job.total).toString() + "%")
                    parts.add(size(job.done) + " of " + size(job.total))
                } else {
                    parts.add(size(job.done))
                }
                parts.add(
                    when {
                        // Nothing yet: it is still asking, not downloading.
                        job.done <= 0L -> "connecting"
                        connections <= 0 -> "downloading"
                        connections == 1 && whyOne != null -> "1 connection: $whyOne"
                        connections == 1 -> "1 connection"
                        else -> "$connections connections"
                    }
                )
            }
            Jobs.QUEUED -> {
                parts.add(
                    when {
                        job.error == Wifi.WAITING -> Wifi.WAITING
                        ahead <= 0 -> "Waiting for the next free slot"
                        ahead == 1 -> "Waiting in the queue · one ahead of it"
                        else -> "Waiting in the queue · " + ahead + " ahead of it"
                    }
                )
                if (job.total > 0) parts.add(size(job.total))
            }
            Jobs.PAUSED -> {
                parts.add("Paused")
                if (job.total > 0) parts.add(size(job.done) + " of " + size(job.total)) else parts.add(size(job.done))
            }
            Jobs.DONE -> {
                parts.add("Saved")
                val whole = if (job.total > 0) job.total else job.done
                if (whole > 0) parts.add(size(whole))
                // Where it actually is, so a file is never "lost" in a folder he
                // did not expect.
                parts.add(Folders.folder(job.name, job.mime, job.url))
                if (!job.error.isNullOrBlank()) parts.add(job.error)
            }
            Jobs.FAILED -> {
                parts.add(job.error?.takeIf { it.isNotBlank() } ?: "Failed")
                if (job.done > 0) parts.add(size(job.done))
            }
        }
        parts.add(Urls.host(job.url))
        return parts.filter { it.isNotEmpty() }.joinToString("   ·   ")
    }

    /** One word for what the row is doing, for the right-hand column. */
    fun stateWord(job: Job): String = when (job.status) {
        Jobs.RUNNING -> "Downloading"
        Jobs.QUEUED -> "Queued"
        Jobs.PAUSED -> "Paused"
        Jobs.DONE -> "Finished"
        else -> "Error"
    }

    /** How long it has been going, or how long ago it was saved. */
    fun timeText(job: Job, now: Long = System.currentTimeMillis()): String {
        val span = (now - job.created).coerceAtLeast(0)
        return when (job.status) {
            Jobs.RUNNING, Jobs.PAUSED -> clock(span)
            Jobs.QUEUED -> "waiting"
            else -> age(span)
        }
    }

    private fun clock(millis: Long): String {
        val seconds = millis / 1000
        val minutes = seconds / 60
        val hours = minutes / 60
        return when {
            hours > 0 -> String.format(Locale.US, "%d:%02d:%02d", hours, minutes % 60, seconds % 60)
            minutes > 0 -> String.format(Locale.US, "%d:%02d", minutes, seconds % 60)
            else -> "0:" + String.format(Locale.US, "%02d", seconds)
        }
    }

    private fun age(millis: Long): String {
        val hours = millis / 3_600_000
        return when {
            hours < 1 -> "just now"
            hours < 24 -> hours.toString() + "h ago"
            else -> (hours / 24).toString() + "d ago"
        }
    }

    /** The little picture that says what kind of file a row is. */
    fun iconFor(job: Job): Int {
        val mime = job.mime?.lowercase().orEmpty()
        val ext = job.name.substringAfterLast('.', "").lowercase()
        return when {
            mime.startsWith("video/") ||
                ext in setOf("mp4", "mkv", "webm", "avi", "mov", "m4v", "ts", "flv") -> R.drawable.ic_video
            mime.startsWith("audio/") ||
                ext in setOf("mp3", "m4a", "aac", "ogg", "opus", "wav", "flac") -> R.drawable.ic_audio
            mime.startsWith("image/") ||
                ext in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic") -> R.drawable.ic_image
            ext in setOf("zip", "rar", "7z", "tar", "gz", "apk") -> R.drawable.ic_archive
            ext in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt") -> R.drawable.ic_doc
            else -> R.drawable.ic_file
        }
    }

    /** The kind of file, in the words the list groups them by. */
    fun category(job: Job): String {
        val name = Urls.readableName(job.name).lowercase()
        val ext = if (name.contains('.')) name.substringAfterLast('.') else ""
        val mime = (job.mime ?: "").lowercase()
        return when {
            mime.startsWith("video/") || ext in setOf("mp4", "mkv", "webm", "avi", "mov", "m4v", "ts", "flv") -> "Video"
            mime.startsWith("audio/") || ext in setOf("mp3", "m4a", "aac", "ogg", "opus", "wav", "flac") -> "Audio"
            mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic") -> "Pictures"
            ext in setOf("zip", "rar", "7z", "tar", "gz") -> "Archives"
            ext == "apk" -> "Apps"
            mime.startsWith("text/") || ext in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "srt") -> "Documents"
            else -> "Other"
        }
    }

    /**
     * Why a stream is left alone. DRM is named as DRM so he knows at once there
     * is nothing to wait for; anything else is said plainly, without jargon.
     */
    fun closedStream(block: StreamPlaylist.Block): String =
        if (block == StreamPlaylist.Block.DRM) {
            "This stream is DRM protected, so Bab leaves it alone"
        } else {
            "This stream is encrypted, so Bab leaves it alone"
        }

    /** The same, for a sound track Bab could not open while the picture was fine. */
    fun closedSound(block: StreamPlaylist.Block): String =
        if (block == StreamPlaylist.Block.DRM) {
            "the sound track is DRM protected"
        } else {
            "the sound track is encrypted"
        }

    /** Where the file is, in words he can act on. */
    fun location(job: Job, where: String = "Downloads/Bab"): String {
        val target = job.target
        return when {
            target == null -> "Not saved yet"
            target.startsWith("content://") -> where + "/" + Urls.readableName(job.name)
            target.contains("/Android/data/") -> "Bab's own folder, other apps cannot see it: " + target
            else -> target
        }
    }
}
