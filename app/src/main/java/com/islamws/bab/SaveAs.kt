package com.islamws.bab

/**
 * The name he typed in the Add link sheet, made into one file name.
 *
 * The extension is a field of its own, so a dot typed into it - or left over
 * from a paste - never turns into a double dot on disk, and an empty name falls
 * back to the one the address suggests rather than becoming ".mp4".
 */
object SaveAs {

    fun name(stem: String?, extension: String?): String? {
        val clean = stem?.trim().orEmpty()
        if (clean.isEmpty()) return null
        val tail = extension?.trim().orEmpty().trimStart('.')
        return if (tail.isEmpty()) clean else clean + "." + tail
    }
}
