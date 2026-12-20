package com.islamws.bab

/**
 * What a page in desktop mode actually got, as one line for the navigation
 * record: the width it is laid out at, whether the name it was sent is a
 * desktop one, and whether the width went in at the start of the page.
 */
object DesktopCheck {

    /** Reports "width|ua" from inside the page. */
    const val JS = "(function(){return String(Math.round(window.innerWidth)) + '|' + " +
        "(/Windows NT|Macintosh|X11; Linux/.test(navigator.userAgent) ? 'pc' : 'phone');})()"

    fun describe(result: String?, early: Boolean, sentDesktop: Boolean): String {
        val parts = (result ?: "").split('|')
        val width = parts.getOrNull(0)?.toIntOrNull()
        val pageName = parts.getOrNull(1)
        val widthText = if (width == null) "width unknown" else "laid out $width wide"
        val verdict = when {
            width == null -> ""
            width >= 900 -> " (desktop)"
            else -> " (phone)"
        }
        val name = when {
            !sentDesktop -> "phone name sent"
            pageName == "phone" -> "desktop name sent, page sees a phone"
            else -> "desktop name"
        }
        val start = if (early) "width at start" else "width added after load"
        return "$widthText$verdict · $name · $start"
    }
}
