package com.islamws.bab

import android.app.Application
import android.content.ContentValues
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The desktop choice holds across a site's hosts, old choices included. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class DesktopChoiceTest {

    @Test
    fun aChoiceHoldsWhereverTheSiteSendsHim() {
        val db = Db.get(ApplicationProvider.getApplicationContext<Application>())
        // A choice from before, kept for the exact mobile host.
        val cv = ContentValues()
        cv.put("host", "m.example.com")
        cv.put("desktop", 1)
        db.writableDatabase.insert("sites", null, cv)

        assertTrue(db.isDesktop("www.example.com"))
        assertTrue(db.isDesktop("m.example.com"))
        assertTrue(db.isDesktop("example.com"))

        db.setDesktop("www.youtube.com", true)
        assertTrue(db.isDesktop("m.youtube.com"))
        assertTrue(db.isDesktop("consent.youtube.com"))
        db.setDesktop("m.youtube.com", false)
        assertFalse(db.isDesktop("www.youtube.com"))
    }
}
