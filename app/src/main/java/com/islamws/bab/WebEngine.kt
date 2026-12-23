package com.islamws.bab

import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature

/**
 * Two things every WebView in Bab should agree on, wherever it lives — a
 * tab, a private tab, a web app, a link preview.
 */
object WebEngine {

    /**
     * Passkeys: a site that offers "sign in with a passkey" asks the
     * browser, and until now Bab had no answer, so the site fell back or
     * refused. Where the engine supports it, Bab answers as a browser,
     * which lets Android's credential manager offer his passkeys for the
     * site's own origin. Where it does not, nothing changes.
     */
    fun enablePasskeys(web: WebView) {
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_AUTHENTICATION)) {
                WebSettingsCompat.setWebAuthenticationSupport(
                    web.settings,
                    WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_FOR_BROWSER
                )
            }
        } catch (e: Throwable) {
            // An engine that refuses passkeys still browses.
        }
    }

    /**
     * The engine process behind a page died — out of memory, or the page
     * took it down. Left unanswered, Android kills the whole app for it.
     * The dead view is taken off the screen and destroyed here; bringing
     * the page back is the caller's, because only the caller knows what
     * the view was showing. True always: Bab handled it.
     */
    fun rendererGone(view: WebView, detail: RenderProcessGoneDetail?): Boolean {
        try {
            (view.parent as? ViewGroup)?.removeView(view)
            view.stopLoading()
            view.destroy()
        } catch (e: Throwable) {
            // Already gone is gone enough.
        }
        return true
    }
}
