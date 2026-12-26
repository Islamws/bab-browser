package com.islamws.bab

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** HTTPS-Only asks before plain http, and is off until he turns it on. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class HttpsAskTest {
    @Test
    fun offUntilHeTurnsItOn() {
        Prefs.init(ApplicationProvider.getApplicationContext<Application>())
        assertFalse(Prefs.httpsAsk)
        assertTrue("HTTPS-First stays on as before", Prefs.httpsFirst)
    }

    @Test
    fun theFallBackAsksWhenItIsOn() {
        val src = java.io.File("src/main/java/com/islamws/bab/MainActivity.kt").readText()
        val fallBack = src.substring(src.indexOf("private fun fallBackToHttp"))
        val ask = fallBack.indexOf("if (Prefs.httpsAsk)")
        val remember = fallBack.indexOf("Prefs.addHttpOnly(host)")
        assertTrue("it asks before remembering the site as http", ask in 0 until remember)
    }
}
