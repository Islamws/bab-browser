package com.islamws.bab

import android.view.View
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The downloads screen is the one place he could not open at all, so it is
 * opened here for real on an Android 11 runtime, on an empty list and with
 * every kind of job in it. This runs on the build machine, not his phone, but
 * it does inflate the screen and draw the rows, which is where it died.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class DownloadsScreenTest {

    /** Draws the screen for real: the rows are only built during a layout pass. */
    private fun draw(activity: DownloadsActivity) {
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, 1080, 1920)
    }

    @Test
    fun opensOnAnEmptyList() {
        val activity = Robolectric.buildActivity(DownloadsActivity::class.java).create().start().resume().get()
        assertNotNull(activity)
        draw(activity)
        activity.finish()
    }

    @Test
    fun opensWithAFinishedJob() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val db = Db.get(app)
        val id = db.addJob("https://example.com/file.zip", "file.zip", "application/zip", 1024L)
        db.setJobProgress(id, 1024L, 1024L)
        db.setJobTarget(id, "/tmp/file.zip")
        db.setJobStatus(id, Jobs.DONE)
        val activity = Robolectric.buildActivity(DownloadsActivity::class.java).create().start().resume().get()
        assertNotNull(activity)
        draw(activity)
        activity.finish()
    }

    @Test
    fun opensWithAJobLeftRunningFromAKill() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val db = Db.get(app)
        val id = db.addJob("https://example.com/big.iso", "big.iso", null, 9_000_000L)
        db.setJobProgress(id, 3_000_000L, 9_000_000L)
        db.setJobStatus(id, Jobs.RUNNING)
        val activity = Robolectric.buildActivity(DownloadsActivity::class.java).create().start().resume().get()
        assertNotNull(activity)
        draw(activity)
        activity.finish()
    }
}
