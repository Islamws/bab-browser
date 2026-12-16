package com.islamws.bab

/**
 * A link shared into Bab from another app. The text can be anything: a link on
 * its own, a link inside a sentence, or a share sheet's blurb in Arabic with the
 * link at the end. The first address in it is the one he meant.
 */
object SharedLink {

    private val address = Regex("https?://[^\\s<>\"']+", RegexOption.IGNORE_CASE)

    /** The first web address in the shared text, or null when there is none. */
    fun from(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val found = address.find(text)?.value ?: return null
        // Share sheets often glue punctuation onto the end of the link.
        val trimmed = found.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}', '>', '"', '\'')
        return trimmed.takeIf { it.length > "https://".length }
    }
}
