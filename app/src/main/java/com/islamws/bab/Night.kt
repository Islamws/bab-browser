package com.islamws.bab

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatDelegate

/**
 * Night mode is the pages first: on, Bab darkens what a site would have shown
 * light; off, the site keeps its own colours. Turning it changes every open tab
 * at once, so the switch does something he can see straight away instead of
 * waiting for the next page load.
 */
object Night {

    private val watchers = ArrayList<() -> Unit>()
    private var app: Context? = null

    fun init(ctx: Context) {
        app = ctx.applicationContext
    }

    fun isOn(): Boolean = Prefs.nightMode

    fun set(on: Boolean) {
        Prefs.nightMode = on
        // The delegate rebuilds the open screens, so it is asked for after the
        // switch that called us has finished its own work.
        Handler(Looper.getMainLooper()).post {
            try {
                AppCompatDelegate.setDefaultNightMode(
                    if (on) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
                )
            } catch (e: Throwable) {
                note("setting the app night mode", e)
            }
        }
        val listeners = ArrayList(watchers)
        listeners.forEach { listener ->
            try {
                listener()
            } catch (e: Throwable) {
                note("applying night mode", e)
            }
        }
    }

    /**
     * The status and navigation bar icons, dark on a light theme and light on a
     * dark one. Called by each of the app's own screens, so none of them keeps
     * the wrong icons.
     */
    fun applyBars(activity: android.app.Activity) {
        try {
            val light = !Prefs.nightMode
            androidx.core.view.WindowInsetsControllerCompat(activity.window, activity.window.decorView).apply {
                isAppearanceLightStatusBars = light
                isAppearanceLightNavigationBars = light
            }
        } catch (e: Throwable) {
            note("setting the bar icons", e)
        }
    }

    fun watch(listener: () -> Unit) {
        watchers.add(listener)
    }

    fun unwatch(listener: () -> Unit) {
        watchers.remove(listener)
    }

    private fun note(label: String, e: Throwable) {
        val context = app ?: return
        CrashLog.record(context, label, e)
    }
}
