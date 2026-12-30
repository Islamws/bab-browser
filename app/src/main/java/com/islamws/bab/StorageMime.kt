package com.islamws.bab

/**
 * The type a saved file is handed to Android under. Android adds its own
 * ending when the type and the name disagree, so a README.md a server calls
 * text/plain landed as README.md.txt, and an .apk sent as a zip as .apk.zip.
 * When they disagree, the name wins: its own type, or a plain "bytes" type
 * Android adds nothing to. When they agree, nothing changes.
 */
object StorageMime {

    const val BYTES = "application/octet-stream"

    fun pick(
        name: String,
        server: String,
        mimeForEnding: (String) -> String?,
        endingForMime: (String) -> String?
    ): String {
        val dot = name.lastIndexOf('.')
        if (dot <= 0) return server
        val ending = name.substring(dot + 1).lowercase()
        if (ending.isEmpty() || ending.length > 10 || !ending.all { it.isLetterOrDigit() }) return server
        val base = server.substringBefore(';').trim().lowercase()
        if (base.isEmpty() || base == BYTES) return server
        if (endingForMime(base) == ending) return server
        val known = mimeForEnding(ending)?.lowercase()
        if (known == base) return server
        return known ?: BYTES
    }

    /** With Android's own table of endings and types. */
    fun forPhone(name: String, server: String): String = try {
        val map = android.webkit.MimeTypeMap.getSingleton()
        pick(name, server, { map.getMimeTypeFromExtension(it) }, { map.getExtensionFromMimeType(it) })
    } catch (e: Throwable) {
        server
    }
}
