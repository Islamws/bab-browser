package com.islamws.bab

import android.content.ComponentName
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** "Send to app" hands over the address alone, to the one app he picked. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class SendAppTest {

    private val downloader = ComponentName("com.example.downloader", "com.example.downloader.ShareActivity")

    @Test
    fun theLinkGoesToThePickedApp() {
        val intent = SendApp.intentFor("https://m.youtube.com/watch?v=abc", downloader)
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("text/plain", intent.type)
        assertEquals("https://m.youtube.com/watch?v=abc", intent.getStringExtra(Intent.EXTRA_TEXT))
        assertEquals(downloader, intent.component)
    }

    @Test
    fun thePickIsKeptAndReadBack() {
        assertEquals(downloader, SendApp.decode(SendApp.encode(downloader)))
        assertNull(SendApp.decode(null))
        assertNull(SendApp.decode(""))
    }
}
