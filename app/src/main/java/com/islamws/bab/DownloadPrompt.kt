package com.islamws.bab

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The card that asks before a file is saved: the app's own rounded icon tile,
 * the name he will recognise on two lines, what it is and how big, then a quiet
 * Cancel and a filled Download of the same height across the bottom. Same
 * radius, same colours and same type as the rest of the app.
 */
object DownloadPrompt {

    fun ask(
        activity: Activity,
        name: String,
        subtitle: String,
        size: String,
        primaryLabel: String = "Download",
        warning: String? = null,
        onCopy: (() -> Unit)? = null,
        onPrimary: () -> Unit
    ): Dialog? {
        try {
            val dialog = Dialog(activity)
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
            val density = activity.resources.displayMetrics.density
            fun dp(value: Int) = (value * density).toInt()
            fun colour(id: Int) = androidx.core.content.ContextCompat.getColor(activity, id)

            val card = LinearLayout(activity)
            card.orientation = LinearLayout.VERTICAL
            card.setBackgroundResource(R.drawable.bg_panel)
            card.setPadding(dp(18), dp(18), dp(18), dp(16))

            val top = LinearLayout(activity)
            top.orientation = LinearLayout.HORIZONTAL
            top.gravity = Gravity.CENTER_VERTICAL

            val tile = LinearLayout(activity)
            tile.orientation = LinearLayout.VERTICAL
            tile.gravity = Gravity.CENTER
            tile.setBackgroundResource(R.drawable.bg_icon_tile)
            val icon = ImageView(activity)
            icon.setImageResource(R.drawable.ic_download)
            icon.setColorFilter(colour(R.color.accent))
            tile.addView(icon, LinearLayout.LayoutParams(dp(24), dp(24)))
            top.addView(tile, LinearLayout.LayoutParams(dp(52), dp(52)))

            val texts = LinearLayout(activity)
            texts.orientation = LinearLayout.VERTICAL
            texts.setPadding(dp(14), 0, 0, 0)

            val title = TextView(activity)
            title.text = name
            title.setTextColor(colour(R.color.text_primary))
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            title.setTypeface(title.typeface, Typeface.BOLD)
            title.maxLines = 2
            title.ellipsize = TextUtils.TruncateAt.END
            // The name reads left to right so its ending stays at the end.
            title.textDirection = android.view.View.TEXT_DIRECTION_LTR
            texts.addView(title)

            val under = TextView(activity)
            under.text = subtitle
            under.setTextColor(colour(R.color.text_secondary))
            under.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            under.maxLines = 1
            under.ellipsize = TextUtils.TruncateAt.END
            under.setPadding(0, dp(4), 0, 0)
            texts.addView(under)

            if (size.isNotBlank()) {
                val sizeView = TextView(activity)
                sizeView.text = size
                sizeView.setTextColor(colour(R.color.text_secondary))
                sizeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                sizeView.setPadding(0, dp(2), 0, 0)
                texts.addView(sizeView)
            }
            top.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            // Copying the link is one tap on an icon, the same way the app's
            // other rows carry one.
            if (onCopy != null) {
                val copyIcon = ImageView(activity)
                copyIcon.setImageResource(R.drawable.ic_copy)
                copyIcon.setColorFilter(colour(R.color.text_secondary))
                copyIcon.contentDescription = "Copy link"
                copyIcon.setPadding(dp(8), dp(8), dp(8), dp(8))
                copyIcon.setOnClickListener { onCopy() }
                val copyParams = LinearLayout.LayoutParams(dp(40), dp(40))
                copyParams.marginStart = dp(6)
                top.addView(copyIcon, copyParams)
            }
            card.addView(
                top,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )

            // A file that can run code says so, in words, before the buttons:
            // the one download he should never start without noticing.
            if (!warning.isNullOrBlank()) {
                val warningView = TextView(activity)
                warningView.text = warning
                warningView.setTextColor(colour(R.color.warning))
                warningView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                warningView.setTypeface(warningView.typeface, Typeface.BOLD)
                val warningParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                warningParams.topMargin = dp(14)
                card.addView(warningView, warningParams)
            }

            val buttons = LinearLayout(activity)
            buttons.orientation = LinearLayout.HORIZONTAL
            val buttonsParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            buttonsParams.topMargin = dp(18)

            val cancel = button(activity, "Cancel", R.drawable.bg_button_light, colour(R.color.text_primary), false)
            cancel.setOnClickListener { dialog.dismiss() }
            val download = button(activity, primaryLabel, R.drawable.bg_button_filled, colour(R.color.on_accent), true)
            download.setOnClickListener {
                dialog.dismiss()
                onPrimary()
            }
            val left = LinearLayout.LayoutParams(0, dp(48), 1f)
            left.marginEnd = dp(5)
            val right = LinearLayout.LayoutParams(0, dp(48), 1f)
            right.marginStart = dp(5)
            buttons.addView(cancel, left)
            buttons.addView(download, right)
            card.addView(buttons, buttonsParams)

            dialog.setContentView(card)
            dialog.window?.let { window ->
                window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                window.setGravity(Gravity.BOTTOM)
                (window.decorView as? ViewGroup)?.setPadding(dp(12), 0, dp(12), dp(18))
            }
            dialog.setCanceledOnTouchOutside(true)
            dialog.show()
            Lang.watch(dialog.window?.decorView)
            return dialog
        } catch (e: Throwable) {
            CrashLog.record(activity, "showing the download prompt", e)
            return null
        }
    }

    private fun button(activity: Activity, label: String, background: Int, textColour: Int, bold: Boolean): TextView {
        val view = TextView(activity)
        view.text = label
        view.gravity = Gravity.CENTER
        view.setTextColor(textColour)
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        if (bold) view.setTypeface(view.typeface, Typeface.BOLD)
        view.setBackgroundResource(background)
        return view
    }
}
