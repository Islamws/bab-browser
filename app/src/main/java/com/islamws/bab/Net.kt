package com.islamws.bab

import android.content.Context
import android.os.Build
import java.net.HttpURLConnection
import java.net.URL

/**
 * Where every request for a file goes out: the download itself, the probe
 * that asks for its size, the stream pieces and the page asked for a fresh
 * link.
 *
 * On Android 14 and later that is the Chromium network stack built into the
 * system (HttpEngine): the same engine as Chrome and as the WebView the page
 * was loaded in, with HTTP/2 and QUIC. So a file is fetched the way a full
 * browser fetches it, and costs nothing in the size of the app. Older phones,
 * or a phone where the engine will not start, use Android's own connection,
 * as before. He can switch back to that in Settings.
 */
object Net {

    @Volatile
    private var app: Context? = null

    @Volatile
    private var engine: Any? = null

    @Volatile
    private var failed = false

    fun init(context: Context) {
        app = context.applicationContext
    }

    /** True when the Chromium stack can be used on this phone. */
    fun chromiumAvailable(): Boolean = Build.VERSION.SDK_INT >= 34 && !failed && app != null

    /** True when requests are going out through the Chromium stack now. */
    fun usingChromium(): Boolean = chromiumAvailable() && Prefs.chromiumNet

    /** In words, for the download card. */
    fun label(): String = if (usingChromium()) "Chromium network" else "Android network"

    @Synchronized
    private fun chromium(): android.net.http.HttpEngine? {
        if (Build.VERSION.SDK_INT < 34) return null
        (engine as? android.net.http.HttpEngine)?.let { return it }
        if (failed) return null
        val context = app ?: return null
        return try {
            val built = android.net.http.HttpEngine.Builder(context)
                .setEnableHttp2(true)
                .setEnableQuic(true)
                .build()
            engine = built
            built
        } catch (e: Throwable) {
            failed = true
            CrashLog.record(context, "starting the Chromium network stack", e)
            null
        }
    }

    /**
     * A connection to [address], already encoded for the wire. The caller sets
     * the method, headers and timeouts and reads it like any HttpURLConnection.
     */
    fun open(address: String): HttpURLConnection {
        val url = URL(address)
        if (Build.VERSION.SDK_INT >= 34 && app != null && Prefs.chromiumNet) {
            val stack = chromium()
            if (stack != null) {
                try {
                    val connection = stack.openConnection(url) as HttpURLConnection
                    // The bytes exactly as the server keeps them: a range and a
                    // length only mean anything when nothing is decompressed on
                    // the way. This is what Chrome asks with for media and files.
                    connection.setRequestProperty("Accept-Encoding", ShortAnswer.ENCODING)
                    return connection
                } catch (e: Throwable) {
                    app?.let { CrashLog.record(it, "opening a Chromium connection", e) }
                }
            }
        }
        return url.openConnection() as HttpURLConnection
    }
}
