package com.islamws.bab

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/**
 * The top of the downloads list while something is moving: the whole speed as
 * a big number, one line under it, and a prism that white light enters and
 * leaves as one coloured beam for each running download, which ends as its
 * progress bar. After Prism's phone app (MIT), drawn anew for Bab.
 */
class DownloadHero @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    class Beam(val id: Long, val name: String, val fraction: Float, val detail: String, val color: Int)

    private var beams: List<Beam> = emptyList()
    private var speed = ""
    private var line = ""
    var onBeam: ((Long) -> Unit)? = null

    private val d = resources.displayMetrics.density
    private fun dp(v: Float) = v * d
    private val rowHeight = dp(46f)
    private val top = dp(78f)

    private val big = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(34f); isFakeBoldText = true; color = context.getColor(R.color.text_primary)
    }
    private val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(13f); color = context.getColor(R.color.text_secondary)
    }
    private val name = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(14f); color = context.getColor(R.color.text_primary)
    }
    private val detail = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(11.5f); color = context.getColor(R.color.text_secondary)
    }
    private val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = dp(1.5f); strokeJoin = Paint.Join.ROUND
    }
    private val ray = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    private val prism = Path()
    private val rect = RectF()
    private var phase = 0f
    private var lastFrame = 0L

    fun show(beams: List<Beam>, speed: String, line: String) {
        val grew = beams.size != this.beams.size
        this.beams = beams
        this.speed = speed
        this.line = line
        if (grew) requestLayout()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = top + rowHeight * beams.size.coerceAtLeast(1) + dp(10f)
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), h.toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val start = dp(20f)
        // The number and its line, on the reading side.
        big.textAlign = if (rtl) Paint.Align.RIGHT else Paint.Align.LEFT
        small.textAlign = big.textAlign
        val x0 = if (rtl) w - start else start
        canvas.drawText(speed, x0, dp(40f), big)
        canvas.drawText(line, x0, dp(62f), small)
        if (beams.isEmpty()) return

        canvas.save()
        if (rtl) canvas.scale(-1f, 1f, w / 2, 0f)
        val middle = top + rowHeight * beams.size / 2f
        // The prism: a triangle of glass, white light entering its left face.
        val px = dp(58f)
        val side = dp(42f)
        val hgt = side * 0.866f
        prism.reset()
        prism.moveTo(px, middle - hgt / 2)
        prism.lineTo(px + side / 2, middle + hgt / 2)
        prism.lineTo(px - side / 2, middle + hgt / 2)
        prism.close()
        ray.strokeWidth = dp(2.5f)
        ray.shader = LinearGradient(start - dp(8f), middle, px - dp(10f), middle, 0x00FFFFFF, 0xF0FFFFFF.toInt(), Shader.TileMode.CLAMP)
        canvas.drawLine(start - dp(8f), middle + dp(4f), px - dp(10f), middle, ray)
        ray.shader = null

        // One beam a download, fanning from the right face to its bar.
        val from = px + dp(10f)
        val barStart = dp(112f)
        val barEnd = w - dp(20f)
        beams.forEachIndexed { i, b ->
            val y = top + rowHeight * i + rowHeight / 2f
            val barY = y + dp(9f)
            ray.strokeWidth = dp(3f)
            ray.shader = LinearGradient(from, middle, barStart, barY, b.color and 0x66FFFFFF, b.color, Shader.TileMode.CLAMP)
            canvas.drawLine(from, middle, barStart - dp(4f), barY, ray)
            ray.shader = null
            // A little light running along the beam, while motion is allowed.
            if (!Prefs.reduceMotionSafe()) {
                val t = (phase + i * 0.17f) % 1f
                val lx = from + (barStart - from) * t
                val ly = middle + (barY - middle) * t
                bar.color = 0xCCFFFFFF.toInt()
                canvas.drawCircle(lx, ly, dp(2.2f), bar)
            }
            // The bar: a track, and the part done in the beam's colour.
            rect.set(barStart, barY - dp(2.5f), barEnd, barY + dp(2.5f))
            bar.color = 0x33888888
            canvas.drawRoundRect(rect, dp(3f), dp(3f), bar)
            if (b.fraction >= 0f) {
                rect.right = barStart + (barEnd - barStart) * b.fraction.coerceIn(0f, 1f)
                bar.color = b.color
                canvas.drawRoundRect(rect, dp(3f), dp(3f), bar)
            } else {
                val run = (barEnd - barStart) * 0.3f
                val s = barStart + (barEnd - barStart - run) * ((phase * 1.5f) % 1f)
                rect.set(s, barY - dp(2.5f), s + run, barY + dp(2.5f))
                bar.color = b.color
                canvas.drawRoundRect(rect, dp(3f), dp(3f), bar)
            }
        }
        glass.shader = LinearGradient(px - side / 2, middle - hgt / 2, px + side / 2, middle + hgt / 2,
            0x55FFFFFF, 0x227B66F5, Shader.TileMode.CLAMP)
        canvas.drawPath(prism, glass)
        edge.color = 0xCCFFFFFF.toInt()
        canvas.drawPath(prism, edge)
        canvas.restore()

        // The texts over the bars, never mirrored.
        beams.forEachIndexed { i, b ->
            val y = top + rowHeight * i + rowHeight / 2f
            val left = if (rtl) dp(20f) else dp(112f)
            val right = if (rtl) w - dp(112f) else w - dp(20f)
            val shownDetail = b.detail
            detail.textAlign = if (rtl) Paint.Align.LEFT else Paint.Align.RIGHT
            val dw = detail.measureText(shownDetail)
            canvas.drawText(shownDetail, if (rtl) left else right, y - dp(2f), detail)
            val room = (right - left - dw - dp(10f)).coerceAtLeast(dp(40f))
            val title = TextUtils.ellipsize(b.name, name, room, TextUtils.TruncateAt.MIDDLE).toString()
            name.textAlign = if (rtl) Paint.Align.RIGHT else Paint.Align.LEFT
            canvas.drawText(title, if (rtl) right else left, y - dp(2f), name)
        }

        if (!Prefs.reduceMotionSafe() && isShown) {
            val now = System.currentTimeMillis()
            if (lastFrame != 0L) phase = (phase + (now - lastFrame) / 1600f) % 1f
            lastFrame = now
            postInvalidateDelayed(33)
        } else {
            lastFrame = 0L
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            val i = ((event.y - top) / rowHeight).toInt()
            if (event.y >= top && i in beams.indices) {
                onBeam?.invoke(beams[i].id)
                performClick()
            }
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()
}
