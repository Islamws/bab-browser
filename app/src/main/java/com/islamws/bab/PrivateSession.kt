package com.islamws.bab

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * What a private tab leaves behind, and how it is taken away.
 *
 * Android does not promise that an activity is destroyed before its process is
 * killed, so clearing only when a private tab closes is a promise the platform
 * does not keep. This wipes at the START of every private session as well, so
 * even after a kill nothing from an earlier private session can be read by the
 * next one. Both wipes wait for the cookie store to answer before saying they
 * are done, instead of firing a removal and hoping.
 */
object PrivateSession {

    private const val WAIT_SECONDS = 3L

    /** True when the last wipe got an answer from the cookie store in time. */
    @Volatile
    var lastWipeFinished = false

    fun wipe(context: Context, web: WebView? = null) {
        var finished = true
        try {
            val latch = CountDownLatch(1)
            CookieManager.getInstance().removeAllCookies { latch.countDown() }
            if (!latch.await(WAIT_SECONDS, TimeUnit.SECONDS)) finished = false
            CookieManager.getInstance().flush()
        } catch (e: Throwable) {
            finished = false
            CrashLog.record(context, "clearing private cookies", e)
        }
        try {
            WebStorage.getInstance().deleteAllData()
        } catch (e: Throwable) {
            finished = false
            CrashLog.record(context, "clearing private site storage", e)
        }
        try {
            WebViewDatabase.getInstance(context).clearFormData()
            WebViewDatabase.getInstance(context).clearHttpAuthUsernamePassword()
        } catch (e: Throwable) {
            finished = false
            CrashLog.record(context, "clearing private form data", e)
        }
        try {
            web?.clearCache(true)
            web?.clearHistory()
            web?.clearFormData()
        } catch (e: Throwable) {
            finished = false
            CrashLog.record(context, "clearing the private cache", e)
        }
        lastWipeFinished = finished
    }
}
