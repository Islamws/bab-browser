package com.islamws.bab

import android.app.Application
import android.webkit.WebView
import androidx.appcompat.app.AppCompatDelegate

class BrowserApp : Application() {

    override fun onCreate() {
        super.onCreate()
        // A private tab runs in its own process, and WebView must be told to use
        // a separate data directory before it starts up in that process, or the
        // private tab would share the browser's cookies and cache.
        if (isPrivateProcess()) {
            try {
                WebView.setDataDirectorySuffix("private")
            } catch (e: Throwable) {
                // Already started; nothing left to do but carry on.
            }
        }
        Prefs.init(this)
        CrashLog.install(this)
        Night.init(this)
        DownloadService.resumeAnythingPending(this)
        applyNight()
    }

    private fun isPrivateProcess(): Boolean {
        return try {
            val name = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                android.app.Application.getProcessName()
            } else {
                val manager = getSystemService(android.app.ActivityManager::class.java)
                manager?.runningAppProcesses?.firstOrNull { it.pid == android.os.Process.myPid() }?.processName
            }
            name != null && name.endsWith(":private")
        } catch (e: Throwable) {
            false
        }
    }

    fun applyNight() {
        AppCompatDelegate.setDefaultNightMode(
            if (Prefs.nightMode) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
    }
}
