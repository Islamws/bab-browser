package com.islamws.bab

import android.content.Context

/**
 * Keeps the phone from sleeping while a download is moving, when he asked for
 * it: with the screen off Android may let the processor sleep and the
 * download crawls or stops. One hold per running download; the last one to
 * end lets go. The idea is from AB Download Manager (Apache-2.0), written anew.
 */
object Awake {

    private var count = 0
    private var cpu: android.os.PowerManager.WakeLock? = null
    private var wifi: android.net.wifi.WifiManager.WifiLock? = null

    /** A safety: no hold outlives this, whatever happens to the download. */
    private const val MOST_MS = 6L * 60 * 60 * 1000

    @Synchronized
    fun hold(context: Context) {
        if (!Prefs.keepAwake) return
        count++
        if (count > 1) return
        try {
            val power = context.applicationContext.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
            cpu = power.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "bab:download").apply {
                setReferenceCounted(false)
                acquire(MOST_MS)
            }
        } catch (e: Throwable) {
            CrashLog.record(context, "keeping the phone awake", e)
        }
        try {
            val manager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager
            @Suppress("DEPRECATION")
            wifi = manager.createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF, "bab:download").apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (e: Throwable) {
            // Not on Wi-Fi, or the phone refuses it: the processor hold is enough.
        }
    }

    @Synchronized
    fun release() {
        if (count <= 0) return
        count--
        if (count > 0) return
        letGo()
    }

    /** Everything goes, whatever the count: the service is ending. */
    @Synchronized
    fun letGo() {
        count = 0
        try {
            cpu?.let { if (it.isHeld) it.release() }
        } catch (e: Throwable) {
            // Already let go.
        }
        try {
            wifi?.let { if (it.isHeld) it.release() }
        } catch (e: Throwable) {
            // Already let go.
        }
        cpu = null
        wifi = null
    }
}
