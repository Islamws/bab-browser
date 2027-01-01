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
        Lang.init(this)
        Lang.applyAppLocale()
        // Every screen of Bab's is kept in Arabic when he chose it.
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: android.app.Activity, b: android.os.Bundle?) = Unit
            override fun onActivityStarted(a: android.app.Activity) = Unit
            override fun onActivityResumed(a: android.app.Activity) {
                try {
                    Lang.watch(a.window?.decorView)
                } catch (e: Throwable) {
                }
            }
            override fun onActivityPaused(a: android.app.Activity) = Unit
            override fun onActivityStopped(a: android.app.Activity) = Unit
            override fun onActivitySaveInstanceState(a: android.app.Activity, b: android.os.Bundle) = Unit
            override fun onActivityDestroyed(a: android.app.Activity) = Unit
        })
        if (Prefs.adsRustEngine && !isPrivateProcess()) RustAds.refresh(this)
        Spaces.init(this)
        SiteText.init(this)
        SitePerms.init(this)
        Net.init(this)
        // A download question from an older build must not greet him at launch.
        Prefs.clearStoredPrompt(this)
        CrashLog.install(this)
        Night.init(this)
        // After a crash, downloads wait for him to open the list: a job that
        // crashes the service would otherwise restart it for ever.
        if (!Prefs.crashedLastRun) DownloadService.resumeAnythingPending(this)
        applyNight()
        moveOldDownloads()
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

    /**
     * Files downloaded by an older build landed in the app's own folder, where
     * nothing else could see them. On the way in they are moved to the phone's
     * Downloads folder and the rows are pointed at the new place.
     */
    private fun moveOldDownloads() {
        Thread {
            try {
                // Nothing to report on screen: the rows themselves now point at
                // the new place, which is where he will look.
                val db = Db.get(this)
                PublicStorage.migrate(this, db)
                PublicStorage.repairNames(this, db)
            } catch (e: Throwable) {
                CrashLog.record(this, "moving old downloads", e)
            }
        }.start()
    }

    fun applyNight() {
        AppCompatDelegate.setDefaultNightMode(
            if (Prefs.nightMode) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
    }
}
