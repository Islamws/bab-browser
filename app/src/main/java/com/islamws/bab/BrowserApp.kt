package com.islamws.bab

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate

class BrowserApp : Application() {

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        CrashLog.install(this)
        Night.init(this)
        DownloadService.resumeAnythingPending(this)
        applyNight()
    }

    fun applyNight() {
        AppCompatDelegate.setDefaultNightMode(
            if (Prefs.nightMode) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
    }
}
