package com.islamws.bab

import android.webkit.CookieManager
import android.webkit.WebView
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * The WebView profiles behind spaces that keep their own sign-ins. A profile
 * has its own cookies, storage and cache, so a tab in "Work" can be signed in
 * to one account while Main is signed in to another.
 */
object SpaceProfiles {

    fun supported(): Boolean = try {
        WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
    } catch (e: Throwable) {
        false
    }

    /** Puts a new WebView in its space's profile; must come before it loads anything. */
    fun apply(web: WebView, profile: String?) {
        if (profile == null || !supported()) return
        try {
            ProfileStore.getInstance().getOrCreateProfile(profile)
            WebViewCompat.setProfile(web, profile)
        } catch (e: Throwable) {
            // The shared profile is still a working tab.
        }
    }

    /** The cookie jar a tab in this profile uses, for downloads that need its sign-in. */
    fun cookies(profile: String?): CookieManager {
        if (profile == null || !supported()) return CookieManager.getInstance()
        return try {
            ProfileStore.getInstance().getOrCreateProfile(profile).cookieManager
        } catch (e: Throwable) {
            CookieManager.getInstance()
        }
    }

    /** Forgets a removed space's sign-ins. Only once no tab uses it. */
    fun delete(profile: String?) {
        if (profile == null || !supported()) return
        try {
            ProfileStore.getInstance().deleteProfile(profile)
        } catch (e: Throwable) {
            // Still in use until the next start; it is harmless left behind.
        }
    }
}
