package com.islamws.bab

/**
 * The two identities Bab can wear. The desktop one is a real Chrome on Windows
 * string, not the Android one with a word removed, because sites check for the
 * platform before they check anything else.
 */
object UserAgents {

    fun chromeVersion(mobileUa: String): String =
        Regex("Chrome/[0-9.]+").find(mobileUa)?.value ?: "Chrome/120.0.0.0"

    fun desktop(mobileUa: String): String =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            chromeVersion(mobileUa) + " Safari/537.36"

    fun isDesktop(ua: String): Boolean =
        ua.contains("Windows NT") || ua.contains("Macintosh") || ua.contains("X11; Linux")
}
