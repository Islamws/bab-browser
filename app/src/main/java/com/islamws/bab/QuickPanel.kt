package com.islamws.bab

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

/**
 * The pill opened up: a long press on the magnifier puts every shortcut in one
 * card, four to a row, in the order he asked for. The page keeps the screen;
 * this only comes when he reaches for it.
 */
object QuickPanel {

    const val BOOKMARK = "bookmark"
    const val PIN = "pin"
    const val DESKTOP = "desktop"
    const val READER = "reader"
    const val SETTINGS = "settings"
    const val SHIELD = "shield"
    const val NEW_TAB = "new_tab"
    const val SHARE = "share"
    const val COPY = "copy"
    const val FIND = "find"
    const val TRANSLATE = "translate"
    const val PDF = "pdf"
    const val RELOAD = "reload"
    const val PRIVATE = "private"
    const val BOOKMARKS = "bookmarks"
    const val HISTORY = "history"
    const val DOWNLOADS = "downloads"
    const val PASSWORDS = "passwords"
    const val EDIT = "edit"
    const val OPEN_APP = "open_app"
    const val EXTENSIONS = "extensions"

    /** The text size the slider starts and stops at, in percent. */
    const val TEXT_MIN = 50
    const val TEXT_MAX = 200

    /** What the panel shows about the page he is on. */
    class State(
        val host: String,
        val bookmarked: Boolean,
        val pinned: Boolean,
        val desktop: Boolean,
        val reader: Boolean,
        val textPercent: Int
    )

    /** One shortcut: what it says, its icon, and whether it is switched on. */
    class Item(val key: String, val label: String, val icon: Int, val on: Boolean)

    /** The shortcuts in his order. The text size control sits after the first four. */
    fun items(state: State): List<Item> = listOf(
        Item(BOOKMARK, "Bookmark", R.drawable.ic_star, state.bookmarked),
        Item(PIN, "Pin tab", R.drawable.ic_pin, state.pinned),
        Item(DESKTOP, "Desktop", R.drawable.ic_desktop, state.desktop),
        Item(READER, "Reader", R.drawable.ic_reader, state.reader),
        Item(SETTINGS, "Settings", R.drawable.ic_gear, false),
        Item(SHIELD, "Shield", R.drawable.ic_shield, false),
        Item(NEW_TAB, "New tab", R.drawable.ic_plus, false),
        Item(SHARE, "Share", R.drawable.ic_share, false),
        Item(COPY, "Copy link", R.drawable.ic_link, false),
        Item(FIND, "Find", R.drawable.ic_find, false),
        Item(TRANSLATE, "Translate", R.drawable.ic_translate, false),
        Item(PDF, "Save PDF", R.drawable.ic_pdf, false),
        Item(RELOAD, "Reload", R.drawable.ic_refresh, false),
        Item(PRIVATE, "Incognito", R.drawable.ic_incognito, false),
        Item(BOOKMARKS, "Bookmarks", R.drawable.ic_bookmarks, false),
        Item(HISTORY, "History", R.drawable.ic_history, false),
        Item(DOWNLOADS, "Downloads", R.drawable.ic_download, false),
        Item(PASSWORDS, "Passwords", R.drawable.ic_key, false),
        Item(EDIT, "Edit", R.drawable.ic_edit, false),
        Item(OPEN_APP, "Open in app", R.drawable.ic_external, false),
        Item(EXTENSIONS, "Extensions", R.drawable.ic_extension, false)
    )

    /** The slider runs in steps of ten percent between the two ends. */
    fun percentFor(progress: Int): Int = TEXT_MIN + progress.coerceAtLeast(0) * 10

    fun progressFor(percent: Int): Int = ((percent.coerceIn(TEXT_MIN, TEXT_MAX) - TEXT_MIN) / 10)

    fun steps(): Int = (TEXT_MAX - TEXT_MIN) / 10

    fun show(activity: Activity, state: State, onAction: (String) -> Unit, onText: (Int) -> Unit) {
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val card = LinearLayout(activity)
        card.orientation = LinearLayout.VERTICAL
        card.setBackgroundResource(R.drawable.bg_panel)
        card.setPadding(dp(activity, 12), dp(activity, 12), dp(activity, 12), dp(activity, 14))

        val header = TextView(activity)
        header.text = if (state.host.isEmpty()) "Bab" else state.host.uppercase()
        header.setTextColor(colour(activity, R.color.text_secondary))
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        header.letterSpacing = 0.08f
        header.maxLines = 1
        header.ellipsize = android.text.TextUtils.TruncateAt.END
        header.setPadding(dp(activity, 6), dp(activity, 2), dp(activity, 6), dp(activity, 10))
        card.addView(header)

        val scroll = ScrollView(activity)
        val grid = LinearLayout(activity)
        grid.orientation = LinearLayout.VERTICAL
        scroll.addView(grid)
        card.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val all = items(state)
        addGrid(activity, grid, all.take(4)) { key ->
            dialog.dismiss()
            onAction(key)
        }

        grid.addView(textSizeCard(activity, state.textPercent, onText))

        addGrid(activity, grid, all.drop(4)) { key ->
            dialog.dismiss()
            onAction(key)
        }

        val root = FrameLayout(activity)
        root.setPadding(dp(activity, 14), dp(activity, 6), dp(activity, 14), dp(activity, 14))
        root.addView(card)
        dialog.setContentView(root)
        dialog.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            w.setGravity(Gravity.BOTTOM)
        }
        dialog.setCanceledOnTouchOutside(true)
        dialog.show()

        // On a short phone the card gives way to scrolling instead of running off the top.
        val tallest = (activity.resources.displayMetrics.heightPixels * 0.72f).toInt()
        scroll.post {
            if (scroll.height > tallest) {
                scroll.layoutParams = scroll.layoutParams.also { it.height = tallest }
                scroll.requestLayout()
            }
        }
    }

    /** Rows of four, each a rounded tile with its name under it. */
    private fun addGrid(activity: Activity, parent: LinearLayout, items: List<Item>, onTap: (String) -> Unit) {
        var index = 0
        while (index < items.size) {
            val row = LinearLayout(activity)
            row.orientation = LinearLayout.HORIZONTAL
            row.setPadding(0, dp(activity, 4), 0, dp(activity, 4))
            for (slot in 0 until 4) {
                val item = items.getOrNull(index + slot)
                if (item == null) {
                    val gap = View(activity)
                    row.addView(gap, LinearLayout.LayoutParams(0, 1, 1f))
                } else {
                    row.addView(tile(activity, item) { onTap(item.key) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                }
            }
            parent.addView(row)
            index += 4
        }
    }

    private fun tile(activity: Activity, item: Item, onTap: () -> Unit): LinearLayout {
        val cell = LinearLayout(activity)
        cell.orientation = LinearLayout.VERTICAL
        cell.gravity = Gravity.CENTER_HORIZONTAL
        cell.isClickable = true
        cell.contentDescription = item.label
        cell.setOnClickListener { onTap() }

        val box = FrameLayout(activity)
        box.setBackgroundResource(if (item.on) R.drawable.bg_icon_tile_on else R.drawable.bg_icon_tile)
        val picture = ImageView(activity)
        picture.setImageResource(item.icon)
        picture.setColorFilter(colour(activity, if (item.on) R.color.on_accent else R.color.text_primary))
        val side = dp(activity, 22)
        box.addView(picture, FrameLayout.LayoutParams(side, side, Gravity.CENTER))
        val boxSide = dp(activity, 48)
        cell.addView(box, LinearLayout.LayoutParams(boxSide, boxSide))

        val label = TextView(activity)
        label.text = item.label
        label.setTextColor(colour(activity, R.color.text_secondary))
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        label.maxLines = 1
        label.ellipsize = android.text.TextUtils.TruncateAt.END
        label.gravity = Gravity.CENTER_HORIZONTAL
        label.setPadding(0, dp(activity, 6), 0, 0)
        cell.addView(label, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return cell
    }

    /** The text size: a small A, the number, a large A, and the slider under them. */
    private fun textSizeCard(activity: Activity, percent: Int, onText: (Int) -> Unit): LinearLayout {
        val card = LinearLayout(activity)
        card.orientation = LinearLayout.VERTICAL
        card.setBackgroundResource(R.drawable.bg_icon_tile)
        card.setPadding(dp(activity, 14), dp(activity, 8), dp(activity, 14), dp(activity, 4))
        val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        params.topMargin = dp(activity, 8)
        params.bottomMargin = dp(activity, 4)
        card.layoutParams = params

        val line = LinearLayout(activity)
        line.orientation = LinearLayout.HORIZONTAL
        line.gravity = Gravity.CENTER_VERTICAL

        val small = TextView(activity)
        small.text = "A"
        small.setTextColor(colour(activity, R.color.text_secondary))
        small.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        line.addView(small)

        val reading = TextView(activity)
        reading.text = "Text " + percent + "%"
        reading.setTextColor(colour(activity, R.color.text_primary))
        reading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        reading.gravity = Gravity.CENTER
        line.addView(reading, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val large = TextView(activity)
        large.text = "A"
        large.setTextColor(colour(activity, R.color.text_secondary))
        large.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        line.addView(large)
        card.addView(line)

        val slider = SeekBar(activity)
        slider.max = steps()
        slider.progress = progressFor(percent)
        slider.progressTintList = ColorStateList.valueOf(colour(activity, R.color.accent))
        slider.thumbTintList = ColorStateList.valueOf(colour(activity, R.color.accent))
        slider.progressBackgroundTintList = ColorStateList.valueOf(colour(activity, R.color.stroke_glass))
        slider.setPadding(0, dp(activity, 4), 0, dp(activity, 4))
        slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                val value = percentFor(progress)
                reading.text = "Text " + value + "%"
                if (fromUser) onText(value)
            }

            override fun onStartTrackingTouch(bar: SeekBar?) = Unit

            override fun onStopTrackingTouch(bar: SeekBar?) = Unit
        })
        card.addView(slider, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return card
    }

    private fun dp(activity: Activity, value: Int): Int =
        (value * activity.resources.displayMetrics.density).toInt()

    private fun colour(activity: Activity, id: Int): Int =
        androidx.core.content.ContextCompat.getColor(activity, id)
}
