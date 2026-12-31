package com.islamws.bab

import android.app.Activity
import android.app.Dialog
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * A floating menu that slides up from the bottom. Everything the browser can
 * do lives in one of these, so the page itself stays empty.
 *
 * Rows gather by themselves into a rounded card; a title, tiles, buttons, a
 * field or [Sheet.gap] ends the card, and the next row starts a new one.
 */
object Panel {

    /** A shortcut at the top of a menu: an icon over one or two words. */
    class Tile(val label: String, val icon: Int, val spoken: String = label, val onClick: () -> Unit)

    /** Whether a row's mark means "this is the one in use", drawn as a tick. */
    fun marksChosen(text: String?): Boolean = text == "Used" || text == "✓"

    fun sheet(activity: Activity): Sheet = Sheet(activity)

    class Sheet(private val activity: Activity) {

        private val dialog = Dialog(activity)
        private val list = LinearLayout(activity)
        private val panel = LinearLayout(activity)
        private val root = FrameLayout(activity)
        private val handle = View(activity)

        /** The card the next row goes in, or null when it starts a new one. */
        private var card: LinearLayout? = null

        init {
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
            panel.orientation = LinearLayout.VERTICAL
            panel.setBackgroundResource(R.drawable.bg_menu)
            panel.setPadding(dp(14), dp(10), dp(14), dp(14))
            // Taps between the cards belong to the menu, not to what closes it.
            panel.isClickable = true
            handle.setBackgroundResource(R.drawable.bg_menu_handle)
            val bar = LinearLayout.LayoutParams(dp(38), dp(4))
            bar.gravity = Gravity.CENTER_HORIZONTAL
            bar.bottomMargin = dp(4)
            panel.addView(handle, bar)
            list.orientation = LinearLayout.VERTICAL
            val scroll = ScrollView(activity)
            scroll.isFillViewport = false
            scroll.isVerticalScrollBarEnabled = false
            scroll.addView(list)
            panel.addView(
                scroll,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            root.setPadding(dp(10), dp(10), dp(10), dp(12))
            root.addView(
                panel,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            // The edge around the menu is part of its window, so a tap there
            // has to close it by hand to feel like a tap outside.
            root.setOnClickListener { dialog.cancel() }
            dialog.setContentView(root)
            dialog.window?.let { w ->
                w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                w.setGravity(Gravity.BOTTOM)
                // A sheet with a field in it must sit above the keyboard rather
                // than behind it: the window gives way and the sheet is pushed
                // up with it, and the drag that closes the sheet still works.
                w.setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                        WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED
                )
            }
            dialog.setCanceledOnTouchOutside(true)
        }

        fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density).toInt()

        /** The page colour behind it, edge to edge, for a sheet made of rounded cards. */
        fun grouped(): Sheet {
            panel.setBackgroundResource(R.drawable.bg_sheet_grouped)
            panel.setPadding(0, dp(14), 0, dp(14))
            root.setPadding(0, 0, 0, 0)
            handle.visibility = View.GONE
            return this
        }

        /** A large title, for a sheet made of rounded cards. */
        fun bigTitle(text: String): Sheet {
            gap()
            val tv = TextView(activity)
            tv.text = text
            tv.setTextColor(colour(R.color.text_primary))
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            tv.setTypeface(tv.typeface, Typeface.BOLD)
            tv.setPadding(dp(24), dp(6), dp(24), dp(4))
            list.addView(tv)
            return this
        }

        /** Ends the card, so the next row starts another one. */
        fun gap(): Sheet {
            card = null
            return this
        }

        private fun titleView(text: String): TextView {
            val tv = TextView(activity)
            tv.text = text
            tv.setTextColor(colour(R.color.text_primary))
            // A question or a file's name can be long; a word or two is a heading.
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (text.length > 30) 16f else 20f)
            tv.setTypeface(tv.typeface, Typeface.BOLD)
            return tv
        }

        fun title(text: String): Sheet {
            gap()
            val tv = titleView(text)
            tv.setPadding(dp(6), dp(10), dp(6), dp(2))
            list.addView(tv)
            return this
        }

        /** A title with one icon on its right, for the thing most people want. */
        fun titleWithIcon(text: String, iconRes: Int, onClick: () -> Unit): Sheet {
            gap()
            val row = LinearLayout(activity)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(6), dp(6), 0, 0)
            row.addView(titleView(text), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val icon = ImageView(activity)
            icon.setImageResource(iconRes)
            icon.setColorFilter(colour(R.color.accent))
            icon.setPadding(dp(10), dp(10), dp(10), dp(10))
            icon.contentDescription = Lang.t("Copy")
            icon.setOnClickListener { onClick() }
            row.addView(icon, LinearLayout.LayoutParams(dp(44), dp(44)))
            list.addView(row)
            return this
        }

        /** What the menu is about: a site's picture or an icon, a name, a line under it. */
        fun header(name: String, sub: String?, picture: Bitmap? = null, iconRes: Int = 0): Sheet {
            gap()
            val row = LinearLayout(activity)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(4), dp(8), dp(4), dp(2))
            val badge = FrameLayout(activity)
            badge.setBackgroundResource(R.drawable.bg_menu_card)
            badge.clipToOutline = true
            val image = ImageView(activity)
            if (picture != null) {
                image.setImageBitmap(picture)
                image.scaleType = ImageView.ScaleType.FIT_CENTER
            } else if (iconRes != 0) {
                image.setImageResource(iconRes)
                image.setColorFilter(colour(R.color.accent))
            }
            val side = dp(if (picture != null) 28 else 24)
            badge.addView(image, FrameLayout.LayoutParams(side, side, Gravity.CENTER))
            val box = LinearLayout.LayoutParams(dp(46), dp(46))
            box.marginEnd = dp(12)
            row.addView(badge, box)
            val texts = LinearLayout(activity)
            texts.orientation = LinearLayout.VERTICAL
            val main = TextView(activity)
            main.text = name
            main.setTextColor(colour(R.color.text_primary))
            main.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            main.setTypeface(main.typeface, Typeface.BOLD)
            main.maxLines = 2
            main.ellipsize = TextUtils.TruncateAt.END
            texts.addView(main)
            if (!sub.isNullOrEmpty()) {
                val second = subView(sub)
                second.maxLines = 4
                second.ellipsize = TextUtils.TruncateAt.END
                texts.addView(second)
            }
            row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            list.addView(row)
            return this
        }

        /** Up to four shortcuts side by side; the first is the main one, filled. */
        fun tiles(items: List<Tile>): Sheet {
            gap()
            val row = LinearLayout(activity)
            row.orientation = LinearLayout.HORIZONTAL
            items.forEachIndexed { index, item ->
                val main = index == 0
                val ink = colour(if (main) R.color.on_accent else R.color.text_primary)
                val tile = LinearLayout(activity)
                tile.orientation = LinearLayout.VERTICAL
                tile.gravity = Gravity.CENTER
                tile.minimumHeight = dp(82)
                tile.setPadding(dp(4), dp(10), dp(4), dp(10))
                tile.setBackgroundResource(if (main) R.drawable.bg_menu_main else R.drawable.bg_menu_card)
                tile.clipToOutline = true
                tile.foreground = ripple()
                val picture = ImageView(activity)
                picture.setImageResource(item.icon)
                picture.setColorFilter(ink)
                tile.addView(picture, LinearLayout.LayoutParams(dp(24), dp(24)))
                val label = TextView(activity)
                label.text = item.label
                label.setTextColor(ink)
                label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                label.gravity = Gravity.CENTER
                label.maxLines = 2
                label.setPadding(0, dp(6), 0, 0)
                tile.addView(label)
                tile.contentDescription = Lang.t(item.spoken)
                tile.setOnClickListener {
                    dismiss()
                    item.onClick()
                }
                val params = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                if (index > 0) params.marginStart = dp(8)
                row.addView(tile, params)
            }
            list.addView(row, spaced())
            return this
        }

        /** The two answers to a question, side by side; [yes] is the filled one. */
        fun buttons(no: String, yes: String, onYes: () -> Unit): Sheet {
            gap()
            val row = LinearLayout(activity)
            row.orientation = LinearLayout.HORIZONTAL
            fun button(text: String, main: Boolean, act: () -> Unit): TextView {
                val b = TextView(activity)
                b.text = text
                b.gravity = Gravity.CENTER
                b.minHeight = dp(54)
                b.setPadding(dp(8), dp(8), dp(8), dp(8))
                b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                b.setTypeface(b.typeface, Typeface.BOLD)
                b.setTextColor(colour(if (main) R.color.on_accent else R.color.text_primary))
                b.setBackgroundResource(if (main) R.drawable.bg_menu_main else R.drawable.bg_menu_card)
                b.clipToOutline = true
                b.foreground = ripple()
                b.setOnClickListener {
                    dismiss()
                    act()
                }
                return b
            }
            row.addView(button(no, false) {}, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            val params = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            params.marginStart = dp(8)
            row.addView(button(yes, true, onYes), params)
            list.addView(row, spaced())
            return this
        }

        /** A row built by the screen itself, for a preview or anything else. */
        fun add(view: View): Sheet = view(view)

        /** A row that stays open after the tap, for things like Paste. */
        fun action(label: String, onClick: () -> Unit): Sheet = addRow(label, null, null, false, onClick)

        fun row(label: String, sub: String? = null, trailing: String? = null, onClick: (() -> Unit)? = null): Sheet =
            addRow(label, sub, trailing, true, onClick, null)

        /** A row with one of the app's own icons in front; [danger] for what cannot be undone. */
        fun rowIcon(
            label: String,
            sub: String?,
            iconRes: Int,
            danger: Boolean = false,
            onClick: (() -> Unit)? = null
        ): Sheet = addRow(label, sub, null, true, onClick, iconRes, danger)

        private fun addRow(
            label: String,
            sub: String?,
            trailing: String?,
            dismissFirst: Boolean,
            onClick: (() -> Unit)?,
            iconRes: Int = 0,
            danger: Boolean = false
        ): Sheet {
            // Some lists say "Used" under the name and some beside it; both are
            // the same tick here.
            val chosen = marksChosen(trailing) || marksChosen(sub)
            val under = if (marksChosen(sub)) null else sub
            val aside = if (marksChosen(trailing)) null else trailing

            val row = LinearLayout(activity)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.minimumHeight = dp(52)
            row.setPadding(dp(16), dp(9), dp(16), dp(9))
            if (onClick != null) row.background = ripple()

            if (iconRes != 0) {
                val picture = ImageView(activity)
                picture.setImageResource(iconRes)
                picture.setColorFilter(colour(if (danger) R.color.warning else R.color.accent))
                val side = dp(21)
                val params = LinearLayout.LayoutParams(side, side)
                params.marginEnd = dp(14)
                row.addView(picture, params)
            }

            val texts = LinearLayout(activity)
            texts.orientation = LinearLayout.VERTICAL
            val main = TextView(activity)
            main.text = label
            main.setTextColor(colour(if (danger) R.color.warning else R.color.text_primary))
            main.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            texts.addView(main)
            if (under != null) {
                val second = subView(under)
                second.maxLines = 1
                second.ellipsize = TextUtils.TruncateAt.MIDDLE
                texts.addView(second)
            }
            row.addView(
                texts,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            if (aside != null) {
                val tail = TextView(activity)
                tail.text = aside
                tail.setTextColor(colour(R.color.accent))
                tail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                tail.setPadding(dp(10), 0, dp(10), 0)
                row.addView(tail)
            }
            if (chosen) {
                val tick = ImageView(activity)
                val round = GradientDrawable()
                round.shape = GradientDrawable.OVAL
                round.setColor(colour(R.color.accent))
                tick.background = round
                tick.setImageResource(R.drawable.ic_check)
                tick.setColorFilter(colour(R.color.on_accent))
                tick.setPadding(dp(5), dp(5), dp(5), dp(5))
                tick.contentDescription = Lang.t("Used")
                val params = LinearLayout.LayoutParams(dp(26), dp(26))
                params.marginStart = dp(10)
                row.addView(tick, params)
            }
            if (onClick != null) {
                row.setOnClickListener {
                    if (dismissFirst) dismiss()
                    onClick()
                }
            } else {
                row.isClickable = false
            }
            place(row)
            return this
        }

        /** Puts a row in the card being filled, with a line above all but the first. */
        private fun place(row: View) {
            val into = card ?: LinearLayout(activity).also { fresh ->
                fresh.orientation = LinearLayout.VERTICAL
                fresh.setBackgroundResource(R.drawable.bg_menu_card)
                fresh.clipToOutline = true
                list.addView(fresh, spaced())
                card = fresh
            }
            if (into.childCount > 0) {
                val line = View(activity)
                line.setBackgroundColor(colour(R.color.menu_line))
                into.addView(line, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
            }
            into.addView(row)
        }

        private fun spaced(): LinearLayout.LayoutParams {
            val params = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            params.topMargin = dp(12)
            return params
        }

        private fun subView(text: String): TextView {
            val tv = TextView(activity)
            tv.text = text
            tv.setTextColor(colour(R.color.text_secondary))
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            return tv
        }

        private fun ripple(): Drawable? {
            val value = TypedValue()
            activity.theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true)
            return if (value.resourceId == 0) null else activity.getDrawable(value.resourceId)
        }

        fun input(hint: String, value: String, onDone: (String) -> Unit): EditText {
            val edit = EditText(activity)
            edit.hint = hint
            edit.setText(value)
            edit.setTextColor(colour(R.color.text_primary))
            edit.setHintTextColor(colour(R.color.text_secondary))
            edit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            edit.setSingleLine(true)
            edit.setSelectAllOnFocus(true)
            edit.minHeight = dp(52)
            edit.setBackgroundResource(R.drawable.bg_menu_card)
            edit.setPadding(dp(16), dp(12), dp(16), dp(12))
            gap()
            list.addView(edit, spaced())
            edit.setOnEditorActionListener { _, actionId, _ ->
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_GO ||
                    actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE ||
                    actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
                ) {
                    dismiss()
                    onDone(edit.text.toString())
                    true
                } else {
                    false
                }
            }
            return edit
        }

        fun view(child: View): Sheet {
            gap()
            list.addView(child)
            return this
        }

        fun show(): Sheet {
            // The keyboard can be drawn over the window rather than shrinking it
            // on phones that go edge to edge, so the sheet also keeps clear of
            // the inset itself. Whatever padding the sheet was given is kept.
            val left = root.paddingLeft
            val top = root.paddingTop
            val right = root.paddingRight
            val bottom = root.paddingBottom
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
                val keys = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime()).bottom
                view.setPadding(left, top, right, bottom + keys)
                insets
            }
            dialog.show()
            Lang.watch(dialog.window?.decorView)
            return this
        }

        /** Runs once the sheet has gone, however it was closed. */
        fun onClosed(action: () -> Unit): Sheet {
            dialog.setOnDismissListener { action() }
            return this
        }

        fun dismiss() {
            if (dialog.isShowing) dialog.dismiss()
        }

        private fun colour(id: Int): Int = androidx.core.content.ContextCompat.getColor(activity, id)
    }
}
