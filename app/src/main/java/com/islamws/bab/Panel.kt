package com.islamws.bab

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * A rounded panel that slides up from the bottom. Everything the browser can
 * do lives in one of these, so the page itself stays empty.
 */
object Panel {

    fun sheet(activity: Activity): Sheet = Sheet(activity)

    class Sheet(private val activity: Activity) {

        private val dialog = Dialog(activity)
        private val list = LinearLayout(activity)
        private val panel = LinearLayout(activity)

        init {
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
            panel.orientation = LinearLayout.VERTICAL
            panel.setBackgroundResource(R.drawable.bg_panel)
            panel.setPadding(dp(6), dp(10), dp(6), dp(14))
            list.orientation = LinearLayout.VERTICAL
            val scroll = ScrollView(activity)
            scroll.isFillViewport = false
            scroll.addView(list)
            panel.addView(
                scroll,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            dialog.setContentView(panel)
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

        /**
         * No see-through for this one. A long text like a stack trace read over
         * the screen behind it needs a card that is actually solid.
         */
        fun solid(): Sheet {
            panel.setBackgroundResource(R.drawable.bg_panel_solid)
            return this
        }

        /** The page colour behind it, for a sheet made of rounded cards. */
        fun grouped(): Sheet {
            panel.setBackgroundResource(R.drawable.bg_sheet_grouped)
            panel.setPadding(0, dp(14), 0, dp(14))
            return this
        }

        /** A large title, for a sheet made of rounded cards. */
        fun bigTitle(text: String): Sheet {
            val tv = TextView(activity)
            tv.text = text
            tv.setTextColor(colour(R.color.text_primary))
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            tv.setTypeface(tv.typeface, android.graphics.Typeface.BOLD)
            tv.setPadding(dp(24), dp(6), dp(24), dp(4))
            list.addView(tv)
            return this
        }

        /** A title with one icon on its right, for the thing most people want. */
        fun titleWithIcon(text: String, iconRes: Int, onClick: () -> Unit): Sheet {
            val row = LinearLayout(activity)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(16), dp(10), dp(10), dp(6))
            val label = TextView(activity)
            label.text = text
            label.setTextColor(colour(R.color.text_secondary))
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            row.addView(label, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val icon = android.widget.ImageView(activity)
            icon.setImageResource(iconRes)
            icon.setColorFilter(colour(R.color.text_secondary))
            icon.setPadding(dp(8), dp(8), dp(8), dp(8))
            icon.contentDescription = "Copy"
            icon.setOnClickListener { onClick() }
            row.addView(icon, LinearLayout.LayoutParams(dp(40), dp(40)))
            list.addView(row)
            return this
        }

        /** A row built by the screen itself, for a preview or anything else. */
        fun add(view: View): Sheet {
            list.addView(view)
            return this
        }

        fun title(text: String): Sheet {
            val tv = TextView(activity)
            tv.text = text
            tv.setTextColor(colour(R.color.text_secondary))
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            tv.setPadding(dp(16), dp(10), dp(16), dp(6))
            list.addView(tv)
            return this
        }

        /** A row that stays open after the tap, for things like Paste. */
        fun action(label: String, onClick: () -> Unit): Sheet = addRow(label, null, null, false, onClick)

        fun row(label: String, sub: String? = null, trailing: String? = null, onClick: (() -> Unit)? = null): Sheet =
            addRow(label, sub, trailing, true, onClick, null)

        /** A row with one of the app's own icons in front. */
        fun rowIcon(label: String, sub: String?, iconRes: Int, onClick: (() -> Unit)? = null): Sheet =
            addRow(label, sub, null, true, onClick, null, iconRes)

        /** A row with a picture in front, used for site icons. */
        fun rowWithIcon(
            label: String,
            sub: String?,
            icon: android.graphics.Bitmap?,
            onClick: (() -> Unit)? = null
        ): Sheet = addRow(label, sub, null, true, onClick, icon)

        private fun addRow(
            label: String,
            sub: String?,
            trailing: String?,
            dismissFirst: Boolean,
            onClick: (() -> Unit)?,
            icon: android.graphics.Bitmap? = null,
            iconRes: Int = 0
        ): Sheet {
            val row = LinearLayout(activity)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(16), dp(11), dp(16), dp(11))
            val tv = TypedValue()
            activity.theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
            row.setBackgroundResource(tv.resourceId)

            if (iconRes != 0) {
                val picture = android.widget.ImageView(activity)
                picture.setImageResource(iconRes)
                androidx.core.widget.ImageViewCompat.setImageTintList(
                    picture,
                    android.content.res.ColorStateList.valueOf(colour(R.color.text_secondary))
                )
                val side = dp(20)
                val params = LinearLayout.LayoutParams(side, side)
                params.marginEnd = dp(14)
                row.addView(picture, params)
            }

            if (icon != null) {
                val picture = android.widget.ImageView(activity)
                picture.setImageBitmap(icon)
                picture.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                val side = dp(22)
                val params = LinearLayout.LayoutParams(side, side)
                params.marginEnd = dp(12)
                row.addView(picture, params)
            }

            val texts = LinearLayout(activity)
            texts.orientation = LinearLayout.VERTICAL
            val main = TextView(activity)
            main.text = label
            main.setTextColor(colour(R.color.text_primary))
            main.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            texts.addView(main)
            if (sub != null) {
                val second = TextView(activity)
                second.text = sub
                second.setTextColor(colour(R.color.text_secondary))
                second.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                second.maxLines = 1
                second.ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
                texts.addView(second)
            }
            row.addView(
                texts,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            if (trailing != null) {
                val tail = TextView(activity)
                tail.text = trailing
                tail.setTextColor(colour(R.color.accent))
                tail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                tail.setPadding(dp(10), 0, 0, 0)
                row.addView(tail)
            }
            if (onClick != null) {
                row.setOnClickListener {
                    if (dismissFirst) dismiss()
                    onClick()
                }
            } else {
                row.isClickable = false
            }
            list.addView(row)
            return this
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
            edit.setPadding(dp(16), dp(12), dp(16), dp(12))
            list.addView(
                edit,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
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
            list.addView(child)
            return this
        }

        fun show(): Sheet {
            // The keyboard can be drawn over the window rather than shrinking it
            // on phones that go edge to edge, so the sheet also keeps clear of
            // the inset itself. Whatever padding the sheet was given is kept.
            val left = panel.paddingLeft
            val top = panel.paddingTop
            val right = panel.paddingRight
            val bottom = panel.paddingBottom
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(panel) { view, insets ->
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
