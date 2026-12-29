package com.islamws.bab

/**
 * Where a finished file belongs inside Downloads/Bab.
 *
 * One rule, in one place, so a file can never land in two folders or in none.
 * The type the server gave wins; the name is the fallback; anything unrecognised
 * goes to Others, which is a place, not a failure. Only folders that something
 * can actually land in exist - no empty Subtitles or Torrents.
 */
object Folders {

    const val VIDEOS = "Videos"
    const val MUSIC = "Music"
    const val PHOTOS = "Photos"
    const val DOCUMENTS = "Documents"
    const val COMPRESSED = "Compressed"
    const val PROGRAMS = "Programs"
    const val OTHERS = "Others"

    /** Every category a file can be put in, in the order the card offers. */
    val all = listOf(VIDEOS, MUSIC, PHOTOS, DOCUMENTS, COMPRESSED, PROGRAMS, OTHERS)

    /** The category he picked, if it is one Bab knows; otherwise null (auto). */
    fun valid(category: String?): String? = category?.takeIf { all.contains(it) }

    private val video = listOf("mp4", "mkv", "webm", "mov", "avi", "3gp", "ts", "m4v", "flv", "wmv", "mpg", "mpeg")
    private val music = listOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav", "amr", "wma")
    private val photo = listOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "avif", "svg")
    private val document = listOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "epub", "mobi",
        "rtf", "odt", "ods", "json", "xml", "html", "htm", "srt", "vtt"
    )
    private val compressed = listOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "iso")
    private val programs = listOf("apk", "xapk", "apks", "exe", "msi", "dmg", "deb", "rpm")

    /** The folder name, never null, never empty. */
    fun folder(name: String?, mime: String?, url: String? = null): String {
        val type = mime?.lowercase().orEmpty()
        when {
            type.startsWith("video/") -> return VIDEOS
            type.startsWith("audio/") -> return MUSIC
            type.startsWith("image/") -> return PHOTOS
            type.contains("vnd.android.package-archive") -> return PROGRAMS
            type.contains("zip") || type.contains("rar") || type.contains("compressed") -> return COMPRESSED
            type.startsWith("text/") || type.contains("pdf") || type.contains("word") ||
                type.contains("excel") || type.contains("powerpoint") -> return DOCUMENTS
        }
        val ending = endingOf(name) ?: endingOf(url)
        return when {
            ending == null -> OTHERS
            video.contains(ending) -> VIDEOS
            music.contains(ending) -> MUSIC
            photo.contains(ending) -> PHOTOS
            document.contains(ending) -> DOCUMENTS
            compressed.contains(ending) -> COMPRESSED
            programs.contains(ending) -> PROGRAMS
            else -> OTHERS
        }
    }

    private fun endingOf(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val path = text.substringBefore('#').substringBefore('?')
        val last = path.substringAfterLast('/')
        if (!last.contains('.')) return null
        return last.substringAfterLast('.').lowercase().takeIf { it.isNotEmpty() }
    }

    /** Where a file went, in words, for the row and the notification. */
    fun where(name: String?, mime: String?, url: String? = null): String =
        PublicStorage.FOLDER + "/" + folder(name, mime, url)
}
