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

/** The shield's record by day and by site, and when the lists fetch themselves. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class AdStatsTest {

    private fun app(): Application = ApplicationProvider.getApplicationContext()
    private val hour = 60L * 60 * 1000
    private val day = 24 * hour

    @Test
    fun daysAddUpAndOnlyTheLastThirtyStay() {
        val saved = mapOf("20261226" to 5, "20261101" to 9, "junk" to 3)
        val merged = AdStats.mergeDays(saved, mapOf(20261226 to 2, 20261225 to 4), 20261226)
        assertEquals(mapOf("20261226" to 7, "20261225" to 4), merged)
        assertEquals(7, AdStats.lastDays(merged, 20261226, 1))
        assertEquals(11, AdStats.lastDays(merged, 20261226, 7))
    }

    @Test
    fun daysCrossMonthsAndYears() {
        assertEquals(20261231, AdStats.shift(20270101, -1))
        assertEquals(20260301, AdStats.shift(20260228, 1))
    }

    @Test
    fun theRecordReadsBackWhatItWrote() {
        val counts = linkedMapOf("ads.example" to 12, "t.example" to 3)
        assertEquals(counts, AdStats.parseCounts(AdStats.formatCounts(counts)))
        assertEquals(emptyMap<String, Int>(), AdStats.parseCounts(""))
    }

    @Test
    fun theBusiestSitesComeFirstAndTheListStaysShort() {
        val many = (1..150).associate { "s$it.example" to it }
        val merged = AdStats.mergeSites(many, mapOf("s1.example" to 1000))
        assertEquals(AdStats.SITES_KEPT, merged.size)
        assertEquals("s1.example", merged.keys.first())
    }

    @Test
    fun aStoppedRequestReachesTodayAndTheSite() {
        Prefs.init(app())
        AdStats.clear()
        Ads.noteBlocked("ads.example")
        Ads.noteBlocked("ads.example")
        val today = AdStats.dayKey()
        assertEquals(2, AdStats.lastDays(AdStats.days(), today, 1))
        AdStats.flush()
        assertTrue(Prefs.adsByDay.contains("$today:2"))
        assertEquals(2, AdStats.sites()["ads.example"])
    }

    @Test
    fun theDataLineIsAnEstimate() {
        assertEquals("about 0 KB", AdStats.savedText(0))
        assertTrue(AdStats.savedText(100_000).endsWith("GB"))
    }

    @Test
    fun theListsKeepTheWeekUntilHeChoosesOtherwise() {
        Prefs.init(app())
        assertEquals(7, Prefs.adsUpdateDays)
        assertFalse(Prefs.adsUpdateWifiOnly)
        assertTrue(Prefs.adsExtraLists.isEmpty())
        assertEquals(Ads.sources, Ads.activeSources())
        assertEquals(Ads.sources.size + 1, Ads.activeSources(setOf("Cookie notices")).size)
    }

    @Test
    fun whenTheListsFetchThemselves() {
        val now = 100 * day
        fun due(updated: Long, tried: Long = 0, every: Int = 7, have: Boolean = true,
                on: Boolean = true, wifiOnly: Boolean = false, wifi: Boolean = true) =
            Ads.dueForUpdate(now, updated, tried, every, have, on, wifiOnly, wifi)
        assertTrue("a week old", due(now - 8 * day))
        assertFalse("fresh", due(now - 2 * day))
        assertTrue("every day", due(now - 2 * day, every = 1))
        assertFalse("by hand only", due(now - 80 * day, every = 0))
        assertTrue("no lists yet, even by hand only", due(0, every = 0, have = false))
        assertFalse("blocking off", due(now - 8 * day, on = false))
        assertFalse("tried an hour ago", due(now - 8 * day, tried = now - hour))
        assertTrue("tried yesterday", due(now - 8 * day, tried = now - day))
        assertFalse("Wi-Fi only, on mobile data", due(now - 8 * day, wifiOnly = true, wifi = false))
    }
}
