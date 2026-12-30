package com.islamws.bab

import android.app.Activity
import android.content.res.ColorStateList
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * Everything about the bar on one page: a small bar at the top that changes
 * the moment a choice does, and every choice under it, none hidden a level
 * down.
 */
class BarCustomizeActivity : Activity() {

    private lateinit var container: LinearLayout
    private lateinit var previewBar: LinearLayout
    private lateinit var previewNote: TextView
    private var card: Grouped.Card? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        setContentView(R.layout.activity_settings)
        container = findViewById(R.id.settingsList)
        findViewById<ImageView>(R.id.back)?.setOnClickListener { finish() }
        findViewById<TextView>(R.id.screenTitle)?.let {
            it.text = "Customize bar"
            it.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            Grouped.bigTitle(this, it)
        }
        findViewById<BackdropView>(R.id.backdrop)?.refresh()
        Night.applyBars(this)
        addPreview()
        build()
        refreshPreview(null)
    }

    // ---- The preview ----------------------------------------------------------

    /** The bar in small, pinned over the list so it stays in sight while he scrolls. */
    private fun addPreview() {
        val scroll = container.parent?.parent as? View ?: return
        val column = scroll.parent as? LinearLayout ?: return
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER_HORIZONTAL
        box.setPadding(dp(12), dp(14), dp(12), dp(8))
        box.background = android.graphics.drawable.GradientDrawable().apply {
            setColor(0x10000000)
            cornerRadius = dp(22).toFloat()
        }
        previewBar = LinearLayout(this)
        previewBar.orientation = LinearLayout.HORIZONTAL
        previewBar.gravity = Gravity.CENTER_VERTICAL
        box.addView(previewBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(50)))
        previewNote = TextView(this)
        previewNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        previewNote.setTextColor(getColor(R.color.text_secondary))
        previewNote.gravity = Gravity.CENTER
        previewNote.setPadding(0, dp(8), 0, 0)
        box.addView(previewNote)
        val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        params.setMargins(dp(16), dp(2), dp(16), dp(8))
        column.addView(box, column.indexOfChild(scroll), params)
    }

    /** Draws the bar as the choices now stand; [note] says what just changed. */
    private fun refreshPreview(note: String?) {
        val bar = previewBar
        bar.removeAllViews()
        val pill = LinearLayout(this)
        pill.orientation = LinearLayout.HORIZONTAL
        pill.gravity = Gravity.CENTER_VERTICAL
        pill.setBackgroundResource(R.drawable.bg_pill)
        pill.setPadding(dp(2), 0, dp(6), 0)
        pill.addView(icon(R.drawable.ic_back, "Back"), LinearLayout.LayoutParams(dp(36), dp(40)))
        val title = TextView(this)
        title.text = if (Prefs.barShowsTitle) "Bab, your own browser" else "example.com"
        title.setTextColor(getColor(R.color.text_primary))
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        title.maxLines = 1
        title.ellipsize = android.text.TextUtils.TruncateAt.END
        val keys = BarActions.decode(Prefs.barButtons, BarActions.MAX_BUTTONS)
        title.maxWidth = dp(BarActions.titleRoom(keys.size) - 40)
        title.setPadding(dp(2), 0, dp(6), 0)
        title.setOnClickListener { simulate("Opens the address") }
        pill.addView(title)
        keys.forEach { key ->
            val choice = BarActions.find(key) ?: return@forEach
            val button = icon(choice.icon, choice.label)
            button.setOnClickListener { simulate(choice.label) }
            pill.addView(button, LinearLayout.LayoutParams(dp(32), dp(40)))
        }
        val count = TextView(this)
        count.text = "3"
        count.gravity = Gravity.CENTER
        count.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        count.setTextColor(getColor(R.color.text_primary))
        count.setBackgroundResource(R.drawable.bg_chip)
        count.setOnClickListener { simulate("Tabs") }
        pill.addView(count, LinearLayout.LayoutParams(dp(30), dp(24)).apply { marginStart = dp(2) })
        bar.addView(pill, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(46)))
        val plus = icon(R.drawable.ic_plus, "New tab")
        plus.setBackgroundResource(R.drawable.bg_pill_round)
        plus.setPadding(dp(12), dp(12), dp(12), dp(12))
        plus.setOnClickListener { simulate("New tab") }
        bar.addView(plus, LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginStart = dp(5) })

        previewNote.text = note ?: "Try the preview  ·  taps are only shown, not done"
        if (note != null && !Prefs.reduceMotion) {
            // A little hop, so the eye goes to what changed.
            bar.scaleX = 0.92f
            bar.scaleY = 0.92f
            bar.animate().scaleX(1f).scaleY(1f).setInterpolator(PillWarp.Spring(0.4f, 15f)).setDuration(480).start()
        }
    }

    private fun icon(res: Int, label: String): ImageView {
        val image = ImageView(this)
        image.setImageResource(res)
        image.imageTintList = ColorStateList.valueOf(getColor(R.color.text_primary))
        image.setPadding(dp(8), dp(10), dp(8), dp(10))
        image.contentDescription = label
        return image
    }

    private fun simulate(what: String) {
        previewNote.text = what + "  ·  only shown here"
    }

    // ---- The choices ----------------------------------------------------------

    private fun build() {
        container.removeAllViews()
        card = null
        val buttons = BarActions.decode(Prefs.barButtons, BarActions.MAX_BUTTONS)

        section("Presets")
        BarActions.PRESETS.forEach { (name, keys) ->
            val used = keys == buttons
            row(
                if (used) R.drawable.ic_check else R.drawable.ic_grid,
                name,
                if (keys.isEmpty()) "No extra buttons" else keys.joinToString(" · ") { BarActions.label(it) },
                if (used) "Used" else null
            ) {
                Prefs.barButtons = BarActions.encode(keys)
                changed("$name applied")
            }
        }

        section("Buttons  ·  up to " + BarActions.MAX_BUTTONS + ", in the order you tick them")
        BarActions.CHOICES.forEach { choice ->
            val at = buttons.indexOf(choice.key)
            row(choice.icon, choice.label, null, if (at >= 0) "✓ " + (at + 1) else null) {
                val next = BarActions.toggle(buttons, choice.key, BarActions.MAX_BUTTONS)
                if (next == buttons && at < 0) {
                    toast("Up to " + BarActions.MAX_BUTTONS + ". Take one away first.")
                } else {
                    Prefs.barButtons = BarActions.encode(next)
                    changed(choice.label + if (at >= 0) " taken off" else " added")
                }
            }
        }

        section("Gestures")
        row(R.drawable.ic_forward, "Swipe up on the bar", null, BarActions.label(Prefs.swipeUpAction.ifEmpty { null })) {
            chooseSwipe(up = true)
        }
        row(R.drawable.ic_later, "Swipe down on the bar", null, BarActions.label(Prefs.swipeDownAction.ifEmpty { null })) {
            chooseSwipe(up = false)
        }
        switchRow(R.drawable.ic_plus, "Pull the bar up for a new tab", "The bar bends under your finger; let go on the + above it", Prefs.pullForNewTab) {
            Prefs.pullForNewTab = it
            changed(if (it) "Pull for a new tab on" else "Pull for a new tab off")
        }

        section("Appearance")
        switchRow(R.drawable.ic_reader, "Page title on the bar", "Instead of the site's name", Prefs.barShowsTitle) {
            Prefs.barShowsTitle = it
            changed(if (it) "The bar shows the page title" else "The bar shows the site")
        }

        section("Tabs screen")
        row(R.drawable.ic_bookmarks, "Tabs screen shortcuts", shortcutsLine(), null) { pickShortcuts() }

        section("Motion")
        switchRow(R.drawable.ic_moon, "Reduce motion", "Bab's animations end at once, and the bar does not buzz", Prefs.reduceMotion) {
            Prefs.reduceMotion = it
            changed(if (it) "Reduce motion on" else "Reduce motion off")
        }

        section("")
        row(R.drawable.ic_refresh, "Restore defaults", "The bar as it was, gestures off", null) {
            Prefs.barButtons = ""
            Prefs.swipeUpAction = ""
            Prefs.swipeDownAction = ""
            Prefs.barShowsTitle = false
            Prefs.tabShortcuts = ""
            Prefs.pullForNewTab = true
            Prefs.reduceMotion = false
            changed("Defaults restored")
        }
    }

    /** A choice was made: the list and the bar both show it at once. */
    private fun changed(note: String) {
        build()
        refreshPreview(note)
    }

    private fun shortcutsLine(): String {
        val keys = BarActions.decode(Prefs.tabShortcuts, BarActions.MAX_SHORTCUTS)
        return if (keys.isEmpty()) "None" else keys.joinToString(", ") { BarActions.label(it) }
    }

    private fun chooseSwipe(up: Boolean) {
        val sheet = Panel.sheet(this).title(if (up) "Swipe up on the bar" else "Swipe down on the bar")
        val now = if (up) Prefs.swipeUpAction else Prefs.swipeDownAction
        sheet.row("Off", sub = "As it was", trailing = if (now.isEmpty()) "Used" else null) {
            if (up) Prefs.swipeUpAction = "" else Prefs.swipeDownAction = ""
            sheet.dismiss()
            changed((if (up) "Swipe up" else "Swipe down") + " off")
        }
        BarActions.CHOICES.forEach { choice ->
            sheet.row(choice.label, trailing = if (now == choice.key) "Used" else null) {
                if (up) Prefs.swipeUpAction = choice.key else Prefs.swipeDownAction = choice.key
                sheet.dismiss()
                changed((if (up) "Swipe up: " else "Swipe down: ") + choice.label)
            }
        }
        sheet.show()
    }

    private fun pickShortcuts() {
        val most = BarActions.MAX_SHORTCUTS
        val sheet = Panel.sheet(this).title("Tabs screen shortcuts")
        val now = BarActions.decode(Prefs.tabShortcuts, most)
        sheet.row("Clear", sub = "None") {
            Prefs.tabShortcuts = ""
            sheet.dismiss()
            changed("Tabs screen shortcuts cleared")
        }
        BarActions.CHOICES.forEach { choice ->
            val at = now.indexOf(choice.key)
            sheet.row(choice.label, trailing = if (at >= 0) "✓ " + (at + 1) else null) {
                val next = BarActions.toggle(now, choice.key, most)
                if (next == now && at < 0) toast("Up to $most. Take one away first.")
                Prefs.tabShortcuts = BarActions.encode(next)
                sheet.dismiss()
                changed("Tabs screen shortcuts: " + shortcutsLine())
                pickShortcuts()
            }
        }
        sheet.show()
    }

    // ---- Rows -------------------------------------------------------------------

    private fun section(title: String) {
        if (title.isNotEmpty()) container.addView(Grouped.label(this, title))
        val next = Grouped.Card(this)
        container.addView(next.view, next.params())
        card = next
    }

    private fun currentCard(): Grouped.Card = card ?: Grouped.Card(this).also { made ->
        container.addView(made.view, made.params())
        card = made
    }

    private fun row(icon: Int, title: String, sub: String?, value: String?, onClick: () -> Unit) {
        currentCard().add(Grouped.row(this, icon, title, sub = sub, value = value, onClick = onClick))
    }

    private fun switchRow(icon: Int, title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        currentCard().add(Grouped.switchRow(this, icon, title, sub, checked, onChange))
    }

    private fun toast(text: String) = Toast.makeText(this, Lang.t(text), Toast.LENGTH_SHORT).show()

    private fun dp(value: Int): Int = Grouped.dp(this, value)
}
