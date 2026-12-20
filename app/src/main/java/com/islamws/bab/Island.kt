package com.islamws.bab

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.View

/** Which tabs sit either side of the one he is on, so the arcs know whether to show. */
object Neighbors {
    fun of(current: Int, size: Int): Pair<Int?, Int?> {
        if (current !in 0 until size) return null to null
        val before = if (current > 0) current - 1 else null
        val after = if (current < size - 1) current + 1 else null
        return before to after
    }
}

/** How far down the page he has read, from 0 to 1; 0 for a page that does not scroll. */
object ReadProgress {
    fun of(offset: Int, range: Int, extent: Int): Float {
        val room = range - extent
        if (room <= 0 || extent <= 0) return 0f
        return (offset.toFloat() / room).coerceIn(0f, 1f)
    }
}

/**
 * A colour for a tab, taken from its site's icon: the average of the pixels
 * that are neither see-through nor close to white or black, which is where an
 * icon keeps its brand colour. Null when the icon has none.
 */
object TabTint {
    fun average(pixels: IntArray): Int? {
        var r = 0L
        var g = 0L
        var b = 0L
        var n = 0L
        for (p in pixels) {
            val a = (p ushr 24) and 0xFF
            if (a < 128) continue
            val pr = (p shr 16) and 0xFF
            val pg = (p shr 8) and 0xFF
            val pb = p and 0xFF
            val hi = maxOf(pr, pg, pb)
            val lo = minOf(pr, pg, pb)
            if (hi < 40 || lo > 215) continue
            r += pr; g += pg; b += pb; n++
        }
        if (n == 0L) return null
        return (0xFF shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
    }

    fun of(icon: android.graphics.Bitmap?): Int? {
        if (icon == null) return null
        return try {
            val small = android.graphics.Bitmap.createScaledBitmap(icon, 16, 16, true)
            val pixels = IntArray(16 * 16)
            small.getPixels(pixels, 0, 16, 0, 0, 16, 16)
            if (small !== icon) small.recycle()
            average(pixels)
        } catch (e: Throwable) {
            null
        }
    }
}

/**
 * The "(" or ")" beside the pill that says there is a tab that way, in that
 * tab's colour. Tapping it goes there.
 */
class ArcView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    /** Which way the arc bulges: true for "(" on the left of the pill. */
    var left: Boolean = true
        set(value) { field = value; invalidate() }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 3f * context.resources.displayMetrics.density
    }
    private val oval = RectF()

    fun setColor(color: Int) {
        paint.color = color
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val inset = paint.strokeWidth
        val w = width.toFloat()
        val h = height.toFloat()
        if (left) {
            oval.set(inset, inset, w * 3f, h - inset)
            canvas.drawArc(oval, 145f, 70f, false, paint)
        } else {
            oval.set(-w * 2f, inset, w - inset, h - inset)
            canvas.drawArc(oval, -35f, 70f, false, paint)
        }
    }
}

/** A thin line along the bottom of the pill that grows as he reads down the page. */
class ReadLine(private val density: Float) : Drawable() {

    var fraction: Float = 0f
        set(value) {
            val clamped = value.coerceIn(0f, 1f)
            if (clamped != field) {
                field = clamped
                invalidateSelf()
            }
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 2.5f * density
    }

    fun setColor(color: Int) {
        paint.color = color
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        if (fraction <= 0f) return
        val b = bounds
        // Kept to the straight part of the pill, clear of its round ends.
        val start = b.left + 22f * density
        val end = b.right - 22f * density
        if (end <= start) return
        val y = b.bottom - 3.5f * density
        canvas.drawLine(start, y, start + (end - start) * fraction, y, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** How far the downloads that are running have got, for the ring on the pill. */
object DownloadRing {
    /** Nothing running: null. Running with no sizes known: -1. Otherwise 0 to 1. */
    fun fraction(running: List<Pair<Long, Long>>): Float? {
        if (running.isEmpty()) return null
        val sized = running.filter { it.second > 0 }
        if (sized.isEmpty()) return -1f
        val total = sized.sumOf { it.second }
        val done = sized.sumOf { it.first.coerceIn(0, it.second) }
        return (done.toFloat() / total).coerceIn(0f, 1f)
    }
}

/**
 * A ring around the download arrow on the pill while files are coming in. A
 * full ring that sweeps round when the sizes are not known yet.
 */
class RingDrawable(private val density: Float) : Drawable() {

    /** See DownloadRing.fraction. */
    var fraction: Float? = null
        set(value) {
            if (value != field) {
                field = value
                invalidateSelf()
            }
        }

    /** Where the sweep is, for a ring with no size behind it. */
    var spin: Float = 0f
        set(value) {
            field = value
            if (fraction == -1f) invalidateSelf()
        }

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
    }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 2.2f * density
    }
    private val oval = RectF()

    fun setColors(trackColor: Int, arcColor: Int) {
        track.color = trackColor
        arc.color = arcColor
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val f = fraction ?: return
        val b = bounds
        val r = 12.5f * density
        val cx = b.exactCenterX()
        val cy = b.exactCenterY()
        oval.set(cx - r, cy - r, cx + r, cy + r)
        canvas.drawOval(oval, track)
        if (f < 0f) {
            canvas.drawArc(oval, spin - 90f, 90f, false, arc)
        } else {
            canvas.drawArc(oval, -90f, 360f * f, false, arc)
        }
    }

    override fun setAlpha(alpha: Int) {
        arc.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        arc.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
