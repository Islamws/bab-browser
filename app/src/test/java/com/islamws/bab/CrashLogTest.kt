package com.islamws.bab

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * A crash entry says which build wrote it and when, in words, and an entry from
 * an older build says so. Clearing it really empties the record: the card has
 * nothing left to show, and nothing puts the old entry back.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class CrashLogTest {

    private fun app(): Application = ApplicationProvider.getApplicationContext()

    private fun crashFile(): File = File(app().filesDir, "last-crash.txt")

    private fun writeOldFormat(millis: Long) {
        crashFile().writeText(
            "Thread: main\n" +
                "When: " + millis + "\n" +
                "java.lang.RuntimeException: Binary XML file line #2: You must supply a layout_height attribute\n"
        )
    }

    @Test
    fun aCaughtErrorCarriesTheBuildTheTimeAndTheReason() {
        CrashLog.clear(app())
        CrashLog.record(app(), "showing the downloads list", RuntimeException("Binary XML file line #2"))
        val report = CrashLog.report(app())
        assertNotNull(report)
        report!!
        assertTrue("the entry must name the build that wrote it", report.fromThisBuild())
        assertEquals(BuildConfig.VERSION_CODE, report.versionCode)
        assertEquals(BuildConfig.VERSION_NAME, report.versionName)
        assertTrue("the time must be a real moment", report.millis > 0)
        assertFalse("the time must not be the raw number", report.readable() == "an unknown time")
        assertTrue(report.text.contains("When: " + report.millis))
        assertTrue(report.text.contains("At: "))
        assertTrue(CrashLog.firstLine(report).contains("Binary XML file line #2"))
    }

    @Test
    fun anEntryFromAnOlderBuildIsMarkedAsOne() {
        writeOldFormat(1765889000000L)
        val report = CrashLog.report(app())
        assertNotNull(report)
        report!!
        assertFalse("an entry with no build line cannot pass for this build", report.fromThisBuild())
        assertEquals(1765889000000L, report.millis)
        assertEquals("an older build", report.buildLabel())
        assertTrue(CrashLog.firstLine(report).contains("RuntimeException"))
    }

    @Test
    fun clearingEmptiesTheRecordAndNothingBringsItBack() {
        writeOldFormat(1765889000000L)
        assertNotNull(CrashLog.report(app()))
        assertTrue(CrashLog.clear(app()))
        assertNull("the card must have nothing to show after a clear", CrashLog.report(app()))
        assertNull(CrashLog.last(app()))
        assertFalse(crashFile().exists() && crashFile().length() > 0)

        // Clearing twice is harmless, and a real new crash is still recorded.
        assertTrue(CrashLog.clear(app()))
        assertNull(CrashLog.report(app()))
        CrashLog.record(app(), "opening a tab", IllegalStateException("boom"))
        val fresh = CrashLog.report(app())
        assertNotNull(fresh)
        assertTrue(fresh!!.fromThisBuild())
        CrashLog.clear(app())
    }

    @Test
    fun aFileWithNoTimeInItStillReadsAsAnEntry() {
        crashFile().writeText("java.lang.RuntimeException: something old\n")
        val report = CrashLog.report(app())
        assertNotNull(report)
        assertEquals(0L, report!!.millis)
        assertEquals("an unknown time", report.readable())
        assertFalse(report.fromThisBuild())
        CrashLog.clear(app())
    }
}
