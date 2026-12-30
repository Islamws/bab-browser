package com.islamws.bab

import android.animation.TimeInterpolator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The bar as a piece of rubber: pulled up, it bends where the finger holds it
 * and the rest follows; let go, it springs back and wobbles still.
 */
object PillWarp {

    /**
     * A damped spring from 0 to 1 over t in 0..1. [damping] below 1 overshoots
     * and settles: 0.35 wobbles like jelly, 0.75 just lands softly.
     */
    fun spring(t: Float, damping: Float, stiffness: Float): Float {
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        val z = damping.coerceIn(0.05f, 0.99f)
        val w = stiffness
        val wd = w * sqrt(1f - z * z)
        val decay = exp(-z * w * t)
        return 1f - decay * (cos(wd * t) + (z * w / wd) * sin(wd * t))
    }

    class Spring(private val damping: Float, private val stiffness: Float) : TimeInterpolator {
        override fun getInterpolation(input: Float): Float = spring(input, damping, stiffness)
    }

    /** How high the bar rises for a pull: freely at first, then ever harder, never past [most]. */
    fun lift(pull: Float, most: Float): Float {
        if (pull <= 0f || most <= 0f) return 0f
        return most * (1f - exp(-pull / most))
    }

    /** How much of the lift a point [x] gets, with the finger at [focus]: a bell, 1 under the finger. */
    fun bump(x: Float, focus: Float, spread: Float): Float {
        if (spread <= 0f) return if (x == focus) 1f else 0f
        val d = (x - focus) / spread
        return exp(-0.5f * d * d)
    }

    /** Whether the finger is on the + bubble. */
    fun onBubble(x: Float, y: Float, cx: Float, cy: Float, radius: Float): Boolean {
        val dx = x - cx
        val dy = y - cy
        return dx * dx + dy * dy <= radius * radius
    }

    /**
     * Draws a picture of the bar through a mesh, bent by [lift] around [focusX].
     * The picture sits [pad] in from the sides and the top so the bend has room.
     */
    class WarpView(context: Context, private val picture: Bitmap, private val pad: Int) : View(context) {

        private val cols = 28
        private val rows = 5
        private val mesh = FloatArray((cols + 1) * (rows + 1) * 2)

        /** How far up the point under the finger is drawn, in px. */
        var lift = 0f
            set(value) {
                field = value
                invalidate()
            }

        /** Where along the bar the finger is, in this view's px. */
        var focusX = 0f
            set(value) {
                field = value
                invalidate()
            }

        override fun onDraw(canvas: Canvas) {
            val w = picture.width.toFloat()
            val h = picture.height.toFloat()
            val spread = w * 0.38f
            var i = 0
            for (r in 0..rows) {
                val v = r / rows.toFloat()
                // The top edge is pulled furthest, the bottom a little less,
                // so the bar stretches as it bends instead of only moving.
                val give = 1f - 0.28f * v
                for (c in 0..cols) {
                    val x = w * c / cols
                    val y = h * v
                    val share = bump(x + pad, focusX, spread)
                    val up = lift * share * give
                    // The sides lean in toward the finger a touch.
                    val lean = (focusX - (x + pad)) * 0.06f * share * (lift / (h + 1f)).coerceAtMost(1f)
                    mesh[i++] = x + pad + lean
                    mesh[i++] = y + pad - up
                }
            }
            canvas.drawBitmapMesh(picture, cols, rows, mesh, 0, null, 0, null)
        }
    }
}
