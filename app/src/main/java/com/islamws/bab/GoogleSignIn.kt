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
        "accounts.google.de",
        "accounts.google.fr",
        "accounts.google.com.tr",
        "accounts.google.ae",
        "accounts.google.sa",
        "myaccount.google.com",
        "gds.google.com",
        "oauthaccountmanager.googleapis.com"
    )

    /** Paths on the ordinary Google host that are the sign-in flow itself. */
    private val PATHS = listOf("/accounts", "/signin", "/ServiceLogin", "/v3/signin")

    /** Whether this address is Google's own sign-in, which Bab must not hold. */
    fun isSignIn(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host = Urls.host(url)
        if (host.isEmpty()) return false
        if (HOSTS.any { host == it || host.endsWith("." + it) }) return true
        val bare = host.removePrefix("www.")
        if (bare != "google.com" && !bare.startsWith("google.")) return false
        val path = url.substringAfter("://").substringAfter('/', "")
        return PATHS.any { path.startsWith(it.removePrefix("/")) }
    }

    /** The last decision, so "why did it not fire" is a fact and not a guess. */
    @Volatile
    private var lastDecision: String? = null

    fun note(url: String, handedOut: Boolean, why: String) {
        val host = Urls.host(url)
        lastDecision = if (handedOut) {
            "handed to the browser: " + host + " (" + why + ")"
        } else {
            "stayed in Bab: " + host + " (" + why + ")"
        }
    }

    fun last(): String? = lastDecision

    @Volatile
    private var lastFrameAt: Long = 0L

    /** One embedded-frame handoff a minute is plenty; a page can ask repeatedly. */
    fun framesAllowed(): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastFrameAt < 60_000L) return false
        lastFrameAt = now
        return true
    }

    /** One line for Settings. */
    fun line(): String? = lastDecision

    /** What Bab says before the browser opens, so the jump is not a surprise. */
    const val NOTICE = "Google does not allow sign-in inside an app's own view, " +
        "so this page opens in your browser. Come back here when it is done."

    /** A site that offers only "Sign in with Google" is signed in there, not here. */
    const val LIMIT = "A site that only offers \"Sign in with Google\" keeps that " +
        "sign-in in your browser, not in Bab."
}
