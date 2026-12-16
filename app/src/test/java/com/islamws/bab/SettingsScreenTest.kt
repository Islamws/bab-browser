package com.islamws.bab

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Settings is where the only diagnostics on his phone live, so it is opened
 * here for real: with nothing recorded and with a recorded failure, so the row
 * that shows it cannot be missing again. Night mode is checked to be saved and
 * read back, because it looked dead on his phone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class SettingsScreenTest {

    private fun app(): Application = ApplicationProvider.getApplicationContext()

    /** Every text on the settings screen, so a missing row can be caught here. */
    private fun texts(activity: SettingsActivity): List<String> {
        val found = ArrayList<String>()
        fun walk(view: android.view.View) {
            if (view is TextView) found.add(view.text?.toString().orEmpty())
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) walk(view.getChildAt(i))
            }
        }
        walk(activity.findViewById<LinearLayout>(R.id.settingsList))
        return found
    }

    @Test
    fun opensWithNothingRecorded() {
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).create().start().resume().get()
        assertNotNull(activity)
        val rows = texts(activity)
        assertTrue("the Last crash row is missing: " + rows, rows.contains("Last crash"))
        assertTrue("the empty state is missing: " + rows, rows.contains("No errors recorded"))
        activity.finish()
    }

    @Test
    fun opensWithARecordedFailure() {
        CrashLog.record(app(), "opening the downloads list", IllegalStateException("a test failure"))
        assertTrue(CrashLog.last(app())!!.contains("a test failure"))
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).create().start().resume().get()
        assertNotNull(activity)
        val rows = texts(activity)
        assertTrue("the reason is not on the screen: " + rows, rows.any { it.contains("a test failure") })
        activity.finish()
        CrashLog.clear(app())
    }

    @Test
    fun nightModeIsSavedAndReadBack() {
        Night.init(app())
        Prefs.init(app())
        Night.set(false)
        assertFalse(Prefs.nightMode)
        Night.set(true)
        assertTrue(Prefs.nightMode)
        assertTrue(Night.isOn())
    }

    @Test
    fun turningNightModeOffTwiceStaysOff() {
        Night.init(app())
        Prefs.init(app())
        Night.set(false)
        Night.set(false)
        assertFalse(Prefs.nightMode)
        Night.set(true)
    }
}
