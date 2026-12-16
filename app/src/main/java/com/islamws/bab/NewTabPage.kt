package com.islamws.bab

import android.content.Context
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The page a new tab opens on: the clock, the day, his shortcuts, and the search
 * bar. Holding anywhere on it opens the sheet that adds a site or turns the
 * clock on and off, so the hint at the bottom is something that works rather
 * than decoration. It sits over his own background, so his colour or picture
 * shows through and night mode keeps working.
 */
class NewTabPage(private val host: android.app.Activity) {

    private val root = FrameLayout(host)
    private val clock = TextView(host)
    private val day = TextView(host)
    private val date = TextView(host)
    private val shortcuts = LinearLayout(host)
    private val hint = TextView(host)
    private val ticker = Handler(Looper.getMainLooper())
    private val everySecond = object : Runnable {
        override fun run() {
            showTime()
            ticker.postDelayed(this, 1000)
        }
    }

    init {
        build()
    }

    private fun dp(value: Int): Int = (value * host.resources.displayMetrics.density).toInt()
    private fun colour(id: Int): Int = androidx.core.content.ContextCompat.getColor(host, id)

    private fun build() {
        root.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        val column = LinearLayout(host)
        column.orientation = LinearLayout.VERTICAL
        column.gravity = Gravity.CENTER_HORIZONTAL
        column.setPadding(dp(18), 0, dp(18), dp(10))

        column.addView(View(host), LinearLayout.LayoutParams(1, 0, 1.15f))

        clock.setTextColor(colour(R.color.accent))
        clock.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD))
        clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 84f)
        clock.gravity = Gravity.CENTER
        column.addView(clock)

        day.setTextColor(colour(R.color.accent))
        day.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        day.letterSpacing = 0.18f
        day.gravity = Gravity.CENTER
        day.setPadding(0, dp(10), 0, 0)
        column.addView(day)

        date.setTextColor(colour(R.color.text_secondary))
        date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        date.letterSpacing = 0.12f
        date.gravity = Gravity.CENTER
        date.setPadding(0, dp(4), 0, 0)
        column.addView(date)

        column.addView(View(host), LinearLayout.LayoutParams(1, 0, 1f))

        shortcuts.orientation = LinearLayout.HORIZONTAL
        shortcuts.gravity = Gravity.CENTER
        column.addView(shortcuts)

        hint.setTextColor(colour(R.color.text_secondary))
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        hint.gravity = Gravity.CENTER
        hint.text = "↓  Hold anywhere to add sites & widgets"
        hint.setPadding(0, dp(16), 0, dp(12))
        column.addView(hint)


        root.addView(column, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))
        root.setOnLongClickListener {
            openAddSheet()
            true
        }
    }

    private fun openAddSheet() {
        try {
            val activity = host as? MainActivity ?: return
            val sheet = Panel.sheet(host).title("Add to this page")
            sheet.rowIcon("Add a site", "It appears here as a shortcut", R.drawable.ic_globe) {
                val ask = Panel.sheet(host).title("Add a site")
                ask.input("Address, for example mycima.fly", "") { typed ->
                    if (typed.isNotBlank()) {
                        activity.addShortcut(Urls.normalize(typed, Prefs.engine))
                        refresh()
                    }
                }
                ask.show()
            }
            sheet.rowIcon(
                if (Prefs.showClock) "Hide the clock" else "Show the clock",
                "A widget on this page",
                R.drawable.ic_refresh
            ) {
                Prefs.showClock = !Prefs.showClock
                refresh()
            }
            sheet.rowIcon("Clock style", styleName(Prefs.clockStyle), R.drawable.ic_refresh) {
                val pick = Panel.sheet(host).title("Clock style")
                listOf(0, 1, 2, 3).forEach { style ->
                    pick.row(styleName(style), sub = if (Prefs.clockStyle == style) "Used" else null) {
                        Prefs.clockStyle = style
                        refresh()
                    }
                }
                pick.show()
            }
            sheet.rowIcon(
                "Clock size",
                Prefs.clockSize.toString(),
                R.drawable.ic_refresh
            ) {
                val size = Panel.sheet(host).title("Clock size")
                listOf(48, 64, 84, 104, 128).forEach { value ->
                    size.row(value.toString() + "  " + if (value <= 48) "small" else if (value >= 104) "large" else "", sub = if (Prefs.clockSize == value) "Used" else null) {
                        Prefs.clockSize = value
                        refresh()
                    }
                }
                size.show()
            }
            sheet.rowIcon(
                if (Prefs.clock24) "Use a 12 hour clock" else "Use a 24 hour clock",
                if (Prefs.clock24) "Now: 24 hour" else "Now: 12 hour",
                R.drawable.ic_refresh
            ) {
                Prefs.clock24 = !Prefs.clock24
                refresh()
            }
            sheet.rowIcon("Clear the shortcuts", "Removes them from this page", R.drawable.ic_delete) {
                activity.clearShortcuts()
                refresh()
            }
            sheet.show()
        } catch (e: Throwable) {
            CrashLog.record(host, "opening the add sheet", e)
        }
    }

    fun refresh() {
        try {
            showTime()
            clock.visibility = if (Prefs.showClock) View.VISIBLE else View.GONE
            day.visibility = clock.visibility
            date.visibility = clock.visibility
            shortcuts.removeAllViews()
            val sites = (host as? MainActivity)?.shortcuts().orEmpty()
            sites.take(8).forEach { entry ->
                shortcuts.addView(chip(entry))
            }
            hint.text = if (sites.isEmpty()) {
                "↓  Hold anywhere to add sites & widgets"
            } else {
                "↓  Hold anywhere to add more"
            }
        } catch (e: Throwable) {
            CrashLog.record(host, "refreshing the new tab page", e)
        }
    }

    private fun chip(entry: Entry): TextView {
        val view = TextView(host)
        view.text = Urls.host(entry.url).ifEmpty { "Site" }
        view.setTextColor(colour(R.color.text_primary))
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        view.gravity = Gravity.CENTER
        view.maxLines = 1
        view.setBackgroundResource(R.drawable.bg_chip)
        view.setPadding(dp(14), dp(8), dp(14), dp(8))
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        params.marginEnd = dp(8)
        view.layoutParams = params
        view.setOnClickListener { (host as? MainActivity)?.openUrl(entry.url) }
        return view
    }

    private fun showTime() {
        try {
            val now = Date()
            clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, Prefs.clockSize.toFloat())
            clock.setTypeface(face())
            val pattern = if (Prefs.clock24) "HH:mm" else "h:mm"
            val time = SimpleDateFormat(pattern, Locale.getDefault()).format(now)
            if (Prefs.clock24) {
                clock.text = time
            } else {
                // The AM or PM sits beside the time, small, so the numbers stay big.
                val suffix = " " + SimpleDateFormat("a", Locale.getDefault()).format(now)
                val spanned = android.text.SpannableString(time + suffix)
                spanned.setSpan(
                    android.text.style.RelativeSizeSpan(0.34f),
                    time.length,
                    spanned.length,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                clock.text = spanned
            }
            day.text = SimpleDateFormat("EEEE", Locale.getDefault()).format(now).uppercase(Locale.getDefault())
            date.text = SimpleDateFormat("MMMM d", Locale.getDefault()).format(now).uppercase(Locale.getDefault())
        } catch (e: Throwable) {
            // A clock that stops is better than a crash.
        }
    }

    /** The faces he can choose between, in the order the sheet lists them. */
    private fun face(): Typeface = when (Prefs.clockStyle) {
        1 -> Typeface.create("sans-serif-thin", Typeface.NORMAL)
        2 -> Typeface.create("monospace", Typeface.BOLD)
        3 -> Typeface.create("serif", Typeface.BOLD)
        else -> Typeface.create("sans-serif-medium", Typeface.BOLD)
    }

    private fun styleName(style: Int): String = when (style) {
        1 -> "Thin"
        2 -> "Mono"
        3 -> "Serif"
        else -> "Bold"
    }

    fun view(): View = root

    fun start() {
        refresh()
        ticker.removeCallbacks(everySecond)
        ticker.post(everySecond)
    }

    fun stop() {
        ticker.removeCallbacks(everySecond)
    }
}
