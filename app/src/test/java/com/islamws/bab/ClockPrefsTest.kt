package com.islamws.bab

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The clock on the new-tab page is his to set: how big, which face, and a 12
 * hour day by default. These are the values the page reads back.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class ClockPrefsTest {

    private fun app(): Application = ApplicationProvider.getApplicationContext()

    @Test
    fun theClockIsTwelveHourUnlessHeSaysOtherwise() {
        Prefs.init(app())
        Prefs.clock24 = false
        assertFalse(Prefs.clock24)
        Prefs.clock24 = true
        assertTrue(Prefs.clock24)
        Prefs.clock24 = false
    }

    @Test
    fun theSizeIsKeptInsideSomethingHeCanStillRead() {
        Prefs.init(app())
        Prefs.clockSize = 20
        assertEquals(44, Prefs.clockSize)
        // The ceiling is high enough for a clock that fills the page; the clock
        // shrinks itself to fit rather than running off the edge.
        Prefs.clockSize = 400
        assertEquals(240, Prefs.clockSize)
        Prefs.clockSize = 104
        assertEquals(104, Prefs.clockSize)
        Prefs.clockSize = 84
    }

    @Test
    fun thereAreFourFacesAndNoOthers() {
        Prefs.init(app())
        Prefs.clockStyle = 2
        assertEquals(2, Prefs.clockStyle)
        Prefs.clockStyle = 9
        assertEquals(3, Prefs.clockStyle)
        Prefs.clockStyle = -4
        assertEquals(0, Prefs.clockStyle)
    }
}
