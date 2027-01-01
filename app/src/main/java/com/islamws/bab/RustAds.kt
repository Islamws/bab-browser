package com.islamws.bab

import java.io.File

/**
 * adblock-rust, the blocking engine Brave makes (MPL-2.0,
 * https://github.com/brave/adblock-rust), built into Bab as a native library
 * from native/babads. Used only when he turns it on in Settings; until then,
 * and whenever the library or the lists are missing, Bab's own engine in
 * [Ads] decides as it always has.
 *
 * It reads the lists whole - the rules Bab's own parser leaves out
 * included - from [Ads.networkFile], written at every fetch.
 */
object RustAds {

    private val loaded: Boolean by lazy {
        try {
            System.loadLibrary("babads")
            true
        } catch (e: Throwable) {
            false
        }
    }

    /** True when this phone has the library (the two common phone chips do). */
    fun available(): Boolean = loaded

    @JvmStatic private external fun nativeLoad(rules: String): Long
    @JvmStatic private external fun nativeBlocks(engine: Long, url: String, page: String, kind: String): Boolean
    @JvmStatic private external fun nativeFree(engine: Long)

    @Volatile
    private var handle = 0L

    /** True once an engine is built and in use. */
    fun ready(): Boolean = handle != 0L

    /**
     * Builds the engine from the lists on disk, off the caller's thread, and
     * puts it in place of [Ads]' own once it is ready; or takes it away when
     * he turned it off. An engine it replaces is let go a minute later, so a
     * tab still asking it is never left holding nothing.
     */
    fun refresh(ctx: android.content.Context) {
        val app = ctx.applicationContext
        Thread {
            try {
                val file = Ads.networkFile(app)
                val want = Prefs.adsRustEngine && available() && file.exists()
                val fresh = if (want) build(file) else 0L
                val old = handle
                handle = fresh
                Ads.native = if (fresh != 0L) { url, page, kind -> nativeBlocks(fresh, url, page, kind) } else null
                if (old != 0L) {
                    Thread.sleep(60_000)
                    nativeFree(old)
                }
            } catch (e: Throwable) {
                CrashLog.record(app, "starting the Rust ad engine", e)
            }
        }.apply { isDaemon = true; name = "bab-rust-ads" }.start()
    }

    private fun build(file: File): Long = try {
        nativeLoad(file.readText())
    } catch (e: Throwable) {
        0L
    }
}
