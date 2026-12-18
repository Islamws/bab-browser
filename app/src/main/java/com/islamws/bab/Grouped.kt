package com.islamws.bab

import android.content.Context
import android.content.res.ColorStateList
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView

/**
 * Settings laid out in rounded cards: each row has its icon in a small tile,
 * its name, and on the right either its current value with an arrow or a pill
 * switch. Rows in a card are parted by a thin line that starts after the icon.
 * Settings and the Add link sheet are both built from these.
 */
object Grouped {

    /** The tag on a row's second line, so a screen can change it later. */
    const val SUB = "grouped-sub"

    /** One rounded card; rows added to it get their dividers by themselves. */
    class Card(private val context: Context, private val dividers: Boolean = true) {

        val view: LinearLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_group_card)
            clipToOutline = true
        }

        private var rows = 0

        fun add(child: View): Card {
            if (rows > 0 && dividers) {
                val line = View(context)
                line.setBackgroundColor(context.getColor(R.color.stroke_glass))
                val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
                params.marginStart = dp(context, 72)
                view.addView(line, params)
            }
            view.addView(
                child,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            rows++
            return this
        }

        /** The card's place in a column: inset from the edges, a gap under it. */
        fun params(): LinearLayout.LayoutParams {
            val params = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            params.setMargins(dp(context, 16), dp(context, 6), dp(context, 16), dp(context, 10))
            return params
        }
    }

    /** A small label over a card. */
    fun label(context: Context, text: String): TextView {
        val heading = TextView(context)
        heading.text = text
        heading.setTextColor(context.getColor(R.color.text_secondary))
        heading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        heading.setPadding(dp(context, 32), dp(context, 14), dp(context, 32), dp(context, 2))
        return heading
    }

    /**
     * A row: icon tile, name (with a quieter line under it when given), and on
     * the right the current value and an arrow when it opens something.
     */
    fun row(
        context: Context,
        icon: Int,
        title: String,
        sub: String? = null,
        value: String? = null,
        arrow: Boolean = true,
        onClick: (() -> Unit)? = null
    ): LinearLayout {
        val row = LinearLayout(context)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.minimumHeight = dp(context, 64)
        row.setPadding(dp(context, 16), dp(context, 10), dp(context, 16), dp(context, 10))
        if (onClick != null) {
            val touch = TypedValue()
            context.theme.resolveAttribute(android.R.attr.selectableItemBackground, touch, true)
            row.setBackgroundResource(touch.resourceId)
            row.setOnClickListener { onClick() }
        }

        row.addView(tile(context, icon))

        val texts = LinearLayout(context)
        texts.orientation = LinearLayout.VERTICAL
        texts.setPadding(dp(context, 16), 0, dp(context, 8), 0)
        val main = TextView(context)
        main.text = title
        main.setTextColor(context.getColor(R.color.text_primary))
        main.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        texts.addView(main)
        if (!sub.isNullOrBlank()) {
            val second = TextView(context)
            second.text = sub
            second.setTextColor(context.getColor(R.color.text_secondary))
            second.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            second.maxLines = 2
            second.ellipsize = TextUtils.TruncateAt.END
            second.tag = SUB
            texts.addView(second)
        }
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        if (!value.isNullOrBlank()) {
            val shown = TextView(context)
            shown.text = value
            shown.setTextColor(context.getColor(R.color.text_secondary))
            shown.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            shown.maxLines = 1
            shown.ellipsize = TextUtils.TruncateAt.END
            shown.gravity = Gravity.END
            shown.maxWidth = (context.resources.displayMetrics.widthPixels * 0.38f).toInt()
            row.addView(shown)
        }
        if (onClick != null && arrow) {
            val chevron = ImageView(context)
            chevron.setImageResource(R.drawable.ic_chevron)
            chevron.imageTintList = ColorStateList.valueOf(context.getColor(R.color.text_secondary))
            val params = LinearLayout.LayoutParams(dp(context, 20), dp(context, 20))
            params.marginStart = dp(context, 6)
            row.addView(chevron, params)
        }
        return row
    }

    /** A row with a pill switch on the right; tapping anywhere on it flips it. */
    fun switchRow(
        context: Context,
        icon: Int,
        title: String,
        sub: String?,
        checked: Boolean,
        onChange: (Boolean) -> Unit
    ): LinearLayout {
        val toggle = toggle(context, checked, onChange)
        val row = row(context, icon, title, sub, arrow = false) { toggle.isChecked = !toggle.isChecked }
        row.addView(toggle)
        return row
    }

    /** The pill switch itself. */
    fun toggle(context: Context, checked: Boolean, onChange: (Boolean) -> Unit): Switch {
        val toggle = Switch(context)
        toggle.thumbDrawable = context.getDrawable(R.drawable.toggle_thumb)
        toggle.trackDrawable = context.getDrawable(R.drawable.toggle_track)
        toggle.thumbTintList = null
        toggle.trackTintList = null
        toggle.showText = false
        toggle.isChecked = checked
        toggle.setOnCheckedChangeListener { _, isOn -> onChange(isOn) }
        return toggle
    }

    /** The rounded square an icon sits in. */
    fun tile(context: Context, icon: Int): View {
        val box = android.widget.FrameLayout(context)
        box.setBackgroundResource(R.drawable.bg_group_tile)
        val image = ImageView(context)
        image.setImageResource(icon)
        image.imageTintList = ColorStateList.valueOf(context.getColor(R.color.text_primary))
        val inner = android.widget.FrameLayout.LayoutParams(dp(context, 22), dp(context, 22))
        inner.gravity = Gravity.CENTER
        box.addView(image, inner)
        box.layoutParams = LinearLayout.LayoutParams(dp(context, 42), dp(context, 42))
        return box
    }

    /** The screen's big name, in the accent running from soft to full. */
    fun bigTitle(context: Context, title: TextView) {
        title.post {
            val width = title.paint.measureText(title.text.toString())
            if (width <= 0f) return@post
            title.paint.shader = android.graphics.LinearGradient(
                0f, 0f, width, 0f,
                context.getColor(R.color.accent_dim), context.getColor(R.color.accent),
                android.graphics.Shader.TileMode.CLAMP
            )
            title.invalidate()
        }
    }

    fun dp(context: Context, value: Int): Int = (value * context.resources.displayMetrics.density).toInt()
}
