package com.islamws.bab

/**
 * What a scanned code holds and what Bab does with it: an address opens in a
 * new tab; anything else (a Wi-Fi code, a phone number, plain text) is shown
 * so he can copy it or search for it.
 */
object QrResult {

    enum class Kind { ADDRESS, TEXT }

    fun kindOf(text: String): Kind {
        val t = text.trim()
        if (t.isEmpty()) return Kind.TEXT
        if (t.startsWith("http://", true) || t.startsWith("https://", true)) return Kind.ADDRESS
        // A bare "example.com/page" is an address too; "WIFI:" and "tel:" are not.
        if (t.contains(':') && !t.substringBefore('/').contains('.')) return Kind.TEXT
        return if (Urls.looksLikeUrl(t)) Kind.ADDRESS else Kind.TEXT
    }

    fun addressFor(text: String): String {
        val t = text.trim()
        return if (t.startsWith("http://", true) || t.startsWith("https://", true)) t else "https://$t"
    }
}
