package com.islamws.bab

/**
 * Google will not let an account be signed into inside an embedded view. That is
 * a security control, not an obstacle: the answer is to hand the sign-in to a
 * real browser and come back, never to disguise the WebView as something it is
 * not.
 */
object GoogleSignIn {

    private val HOSTS = listOf(
        "accounts.google.com",
        "accounts.youtube.com",
        "accounts.google.co.uk",
        "myaccount.google.com",
        "gds.google.com"
    )

    /** Whether this address is Google's own sign-in, which Bab must not hold. */
    fun isSignIn(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host = Urls.host(url)
        if (host.isEmpty()) return false
        return HOSTS.any { host == it || host.endsWith("." + it) }
    }

    /** What Bab says before the browser opens, so the jump is not a surprise. */
    const val NOTICE = "Google does not allow sign-in inside an app's own view, " +
        "so this page opens in your browser. Come back here when it is done."

    /** A site that offers only "Sign in with Google" is signed in there, not here. */
    const val LIMIT = "A site that only offers \"Sign in with Google\" keeps that " +
        "sign-in in your browser, not in Bab."
}
