package com.islamws.bab

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat

/**
 * The shapes a tab can take. One choice, used by the chip on the pill and by
 * the tabs list, so the two can never disagree about how a tab looks.
 */
object TabStyles {

    const val CHIP = 0
    const val SQUARE = 1
    const val PILL = 2
    const val CARD = 3
    const val ICON = 4

    val names = listOf(
        "Rounded chip",
        "Square",
        "Pill",
        "Card with the site",
        "Icon only"
    )

    fun name(style: Int): String = names.getOrElse(clamp(style)) { names[0] }

    fun clamp(style: Int): Int = if (style in names.indices) style else CHIP

    /** How round the shape is, in dp. */
    fun radiusDp(style: Int): Int = when (clamp(style)) {
        SQUARE -> 6
        CHIP -> 20
        PILL -> 24
        CARD -> 14
        else -> 24
    }

    /** Whether the shape carries a hairline, which is what makes a pill a pill. */
    fun hasStroke(style: Int): Boolean = clamp(style) == PILL || clamp(style) == CARD

    /** A tab drawn in the chosen shape, for the chip and for the previews. */
    fun background(context: Context, style: Int): GradientDrawable {
        val shape = GradientDrawable()
        shape.shape = GradientDrawable.RECTANGLE
        shape.cornerRadius = dp(context, radiusDp(style)).toFloat()
        shape.setColor(withAlpha(ContextCompat.getColor(context, R.color.accent), 0x33))
        if (hasStroke(style)) {
            shape.setStroke(
                dp(context, 1).coerceAtLeast(1),
                withAlpha(ContextCompat.getColor(context, R.color.text_primary), 0x33)
            )
        }
        return shape
    }

    /** A small stand-in for a tab, used in the picker so a choice can be seen. */
    fun preview(context: Context, style: Int, label: String): LinearLayout {
        val holder = LinearLayout(context)
        holder.gravity = Gravity.CENTER_VERTICAL
        holder.orientation = LinearLayout.HORIZONTAL
        val text = TextView(context)
        text.text = label
        text.setTextColor(ContextCompat.getColor(context, R.color.text_primary))
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        text.maxLines = 1
        text.ellipsize = android.text.TextUtils.TruncateAt.END
        when (clamp(style)) {
            SQUARE -> {
                holder.setBackground(background(context, SQUARE))
                holder.setPadding(dp(context, 8), dp(context, 4), dp(context, 8), dp(context, 4))
                holder.addView(text)
            }
            PILL -> {
                holder.setBackground(background(context, PILL))
                holder.setPadding(dp(context, 12), dp(context, 4), dp(context, 12), dp(context, 4))
                holder.addView(text)
            }
            CARD -> {
                holder.setBackground(background(context, CARD))
                holder.setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5))
                holder.orientation = LinearLayout.VERTICAL
                holder.addView(text)
            }
            ICON -> {
                holder.setBackground(background(context, ICON))
                holder.gravity = Gravity.CENTER
                val dot = TextView(context)
                dot.text = label.take(1)
                dot.setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                dot.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                holder.addView(
                    dot,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                )
            }
            else -> {
                holder.setBackground(background(context, CHIP))
                holder.setPadding(dp(context, 10), dp(context, 4), dp(context, 10), dp(context, 4))
                holder.addView(text)
            }
        }
        return holder
    }

    fun dp(context: Context, value: Int): Int = (value * context.resources.displayMetrics.density).toInt()

    private fun withAlpha(colour: Int, alpha: Int): Int =
        Color.argb(alpha, Color.red(colour), Color.green(colour), Color.blue(colour))
}
