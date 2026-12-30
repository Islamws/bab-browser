package com.islamws.bab

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * A short tour of the bar at the bottom: the screen dims, the button it is
 * about glows with a ring that breathes, and a card says what a tap, a hold
 * and a swipe on it do. Shown once per version of the tour; Settings plays it
 * again.
 */
object GestureTour {

    /** Raised when the tour says something new, so it shows once more. */
    const val VERSION = 1

    class Step(val target: View?, val title: String, val text: String)

    fun show(activity: Activity, root: ViewGroup, steps: List<Step>, done: () -> Unit) {
        val usable = steps.filter { it.target == null || (it.target.isShown && it.target.width > 0) }
        if (usable.isEmpty()) {
            done()
            return
        }
        val layer = Spotlight(activity)
        root.addView(layer, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        layer.elevation = 100f
        var index = 0
        fun finish() {
            layer.animate().alpha(0f).setDuration(Motion.ms(180)).withEndAction {
                root.removeView(layer)
                done()
            }.start()
        }
        fun go(i: Int) {
            if (i >= usable.size) {
                finish()
                return
            }
            index = i
            layer.showStep(usable[i], i, usable.size, onNext = { go(index + 1) }, onSkip = { finish() })
        }
        layer.alpha = 0f
        layer.animate().alpha(1f).setDuration(Motion.ms(220)).start()
        layer.post { go(0) }
    }

    private class Spotlight(context: Context) : FrameLayout(context) {
        private val dim = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xC0000000.toInt() }
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = 0xFFB8A9FF.toInt()
        }
        private val hole = RectF()
        private var hasHole = false
        private var pulse = 0f
        private val card: LinearLayout
        private val title: TextView
        private val body: TextView
        private val counter: TextView
        private val next: TextView
        private val skip: TextView
        private val breathe = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1300
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            addUpdateListener {
                pulse = it.animatedValue as Float
                invalidate()
            }
        }

        init {
            setWillNotDraw(false)
            isClickable = true
            ring.strokeWidth = dp(3f)
            card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20f).toInt(), dp(18f).toInt(), dp(20f).toInt(), dp(14f).toInt())
                background = GradientDrawable().apply {
                    cornerRadius = dp(22f)
                    setColor(0xF2201C2E.toInt())
                    setStroke(dp(1f).toInt(), 0x55B8A9FF)
                }
                elevation = dp(8f)
            }
            counter = text(11f, 0xFFB8A9FF.toInt(), true)
            title = text(19f, Color.WHITE, true)
            body = text(14.5f, 0xFFDAD6E6.toInt(), false).apply { setLineSpacing(dp(3f), 1f) }
            card.addView(counter)
            card.addView(title, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4f).toInt() })
            card.addView(body, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8f).toInt() })
            val buttons = LinearLayout(context).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }
            skip = text(14f, 0xFFB0AABF.toInt(), true).apply {
                text = "Skip"
                setPadding(dp(14f).toInt(), dp(10f).toInt(), dp(14f).toInt(), dp(10f).toInt())
            }
            next = text(14f, Color.WHITE, true).apply {
                setPadding(dp(20f).toInt(), dp(10f).toInt(), dp(20f).toInt(), dp(10f).toInt())
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(0xFF7C6CFF.toInt(), 0xFFB06CFF.toInt())
                ).apply { cornerRadius = dp(20f) }
            }
            buttons.addView(skip)
            buttons.addView(next)
            card.addView(buttons, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14f).toInt() })
            addView(card, LayoutParams(-1, -2).apply {
                leftMargin = dp(18f).toInt()
                rightMargin = dp(18f).toInt()
            })
            breathe.start()
        }

        private fun text(size: Float, colour: Int, bold: Boolean) = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            setTextColor(colour)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

        fun showStep(step: Step, i: Int, count: Int, onNext: () -> Unit, onSkip: () -> Unit) {
            counter.text = "GESTURE GUIDE  ·  " + (i + 1) + " / " + count
            title.text = step.title
            body.text = step.text
            next.text = if (i == count - 1) "Done" else "Next"
            next.setOnClickListener { onNext() }
            skip.visibility = if (i == count - 1) View.GONE else View.VISIBLE
            skip.setOnClickListener { onSkip() }
            val target = step.target
            hasHole = target != null
            val params = card.layoutParams as LayoutParams
            if (target != null) {
                val mine = IntArray(2)
                val theirs = IntArray(2)
                getLocationInWindow(mine)
                target.getLocationInWindow(theirs)
                val pad = dp(8f)
                hole.set(
                    theirs[0] - mine[0] - pad,
                    theirs[1] - mine[1] - pad,
                    theirs[0] - mine[0] + target.width + pad,
                    theirs[1] - mine[1] + target.height + pad
                )
                // The card sits on the other half of the screen from the button.
                if (hole.centerY() > height / 2f) {
                    params.gravity = Gravity.TOP
                    params.topMargin = dp(90f).toInt()
                    params.bottomMargin = 0
                } else {
                    params.gravity = Gravity.BOTTOM
                    params.bottomMargin = dp(140f).toInt()
                    params.topMargin = 0
                }
            } else {
                params.gravity = Gravity.CENTER_VERTICAL
            }
            card.layoutParams = params
            card.alpha = 0f
            card.translationY = dp(14f)
            card.animate().alpha(1f).translationY(0f).setDuration(Motion.ms(240)).start()
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            if (!hasHole) {
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dim)
                return
            }
            val r = hole.height() / 2f
            val path = Path()
            path.fillType = Path.FillType.EVEN_ODD
            path.addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
            path.addRoundRect(hole, r, r, Path.Direction.CW)
            canvas.drawPath(path, dim)
            val grow = dp(4f) + pulse * dp(6f)
            ring.alpha = (255 * (1f - pulse * 0.6f)).toInt()
            val outer = RectF(hole.left - grow, hole.top - grow, hole.right + grow, hole.bottom + grow)
            canvas.drawRoundRect(outer, r + grow, r + grow, ring)
        }

        override fun onDetachedFromWindow() {
            breathe.cancel()
            super.onDetachedFromWindow()
        }

        private fun dp(v: Float): Float = v * resources.displayMetrics.density
    }
}
