package com.islamws.bab

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiTest {

    @Test
    fun theSettingHoldsADownloadOnMobileData() {
        assertTrue(Wifi.holds(wifiOnly = true, onWifi = false))
    }

    @Test
    fun wiFiLetsItGo() {
        assertFalse(Wifi.holds(wifiOnly = true, onWifi = true))
    }

    @Test
    fun theSettingOffNeverHolds() {
        assertFalse(Wifi.holds(wifiOnly = false, onWifi = false))
        assertFalse(Wifi.holds(wifiOnly = false, onWifi = true))
    }

    @Test
    fun theRowSaysWhatItWaitsFor() {
        assertTrue(Wifi.WAITING.contains("Wi-Fi"))
    }
}
