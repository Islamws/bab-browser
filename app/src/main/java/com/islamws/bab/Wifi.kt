package com.islamws.bab

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * Whether a download may start now, when he has asked for Wi-Fi only.
 *
 * The answer comes from the phone's own report of the connection it is on, not
 * from a guess about the address or the speed. A download held by this is not
 * broken: it waits, says so, and starts by itself the moment Wi-Fi is back.
 */
object Wifi {

    const val WAITING = "Waiting for Wi-Fi"

    /** The rule, on its own, so it can be checked without a phone. */
    fun holds(wifiOnly: Boolean, onWifi: Boolean): Boolean = wifiOnly && !onWifi

    /** True when the phone is on a Wi-Fi network right now. */
    fun onWifi(context: Context): Boolean {
        return try {
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return true
            val network = manager.activeNetwork ?: return false
            val caps = manager.getNetworkCapabilities(network) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } catch (e: Throwable) {
            // If the phone will not say, a download is not held on a guess.
            true
        }
    }
}
