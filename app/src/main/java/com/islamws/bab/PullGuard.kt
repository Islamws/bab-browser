package com.islamws.bab

/** When a pull reloads the page (see BabWebView), apart from Android so it can be tested. */
object PullGuard {
    fun ready(scrollY: Int, pulledPastTop: Boolean, innerScrolled: Boolean): Boolean =
        scrollY <= 0 && pulledPastTop && !innerScrolled
}
