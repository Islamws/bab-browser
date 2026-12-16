package com.islamws.bab

import android.app.Application
import android.webkit.CookieManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The promise on a private tab is that a new one never sees an old one. This
 * checks the wipe really takes a cookie away and reports that it finished,
 * because a removal that is only fired and not waited for is not a promise.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class PrivateSessionTest {

    private fun app(): Application = ApplicationProvider.getApplicationContext()

    @Test
    fun aCookieIsGoneAfterTheWipe() {
        val cookies = CookieManager.getInstance()
        cookies.setCookie("https://test.example.com", "session=secret; path=/")
        assertTrue("the cookie was not set to begin with", cookies.getCookie("https://test.example.com").orEmpty().contains("secret"))

        PrivateSession.wipe(app())

        val left = cookies.getCookie("https://test.example.com").orEmpty()
        assertNull("a private session would have seen this cookie: " + left, left.ifEmpty { null })
        assertTrue("the wipe did not get an answer in time", PrivateSession.lastWipeFinished)
    }
}
