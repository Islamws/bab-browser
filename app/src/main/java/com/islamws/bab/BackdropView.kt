package com.islamws.bab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import java.io.File

/**
 * The picture or colour behind everything, the same idea as the media app's
 * background: his colour or photo, dimmed so text stays readable.
 */
class BackdropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var bitmap: Bitmap? = null
    private var colour: Int = 0xFF1A1030.toInt()
    private var dim: Float = 0.45f
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val scrim = Paint()
    private val src = Rect()
    private val dst = Rect()

    init {
        refresh()
    }

    fun refresh() {
        colour = Prefs.bgColor
        dim = Prefs.bgDim.coerceIn(0f, 0.9f)
        val path = Prefs.bgImage
        bitmap = if (Prefs.bgKind == Prefs.BG_PICTURE && path != null) load(path) else null
        invalidate()
    }

    private fun load(path: String): Bitmap? {
        return try {
            val f = File(path)
            if (!f.exists()) return null
            val opts = BitmapFactory.Options()
            opts.inJustDecodeBounds = true
            BitmapFactory.decodeFile(path, opts)
            var sample = 1
            val longest = maxOf(opts.outWidth, opts.outHeight)
            while (longest / sample > 1600) sample *= 2
            val real = BitmapFactory.Options()
            real.inSampleSize = sample
            BitmapFactory.decodeFile(path, real)
        } catch (e: Exception) {
            null
        }
    }

    /** True when the phone and the app are in the dark theme. */
    private fun darkTheme(): Boolean {
        val mode = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
        return mode == android.content.res.Configuration.UI_MODE_NIGHT_YES
    }

    override fun onDraw(canvas: Canvas) {
        val bmp = bitmap
        if (bmp != null) {
            val vw = width.toFloat()
            val vh = height.toFloat()
            val bw = bmp.width.toFloat()
            val bh = bmp.height.toFloat()
            if (bw > 0 && bh > 0 && vw > 0 && vh > 0) {
                val scale = maxOf(vw / bw, vh / bh)
                val w = bw * scale
                val h = bh * scale
                val left = (vw - w) / 2f
                val top = (vh - h) / 2f
                src.set(0, 0, bmp.width, bmp.height)
                dst.set(left.toInt(), top.toInt(), (left + w).toInt(), (top + h).toInt())
                canvas.drawBitmap(bmp, src, dst, paint)
            }
        } else {
            canvas.drawColor(colour)
        }
        // Dark theme dims his picture with black; the light theme washes it
        // towards white, so dark text on it still reads.
        if (darkTheme()) {
            scrim.color = Color.argb((dim * 255).toInt(), 0, 0, 0)
        } else {
            val wash = (dim + 0.38f).coerceIn(0f, 0.92f)
            scrim.color = Color.argb((wash * 255).toInt(), 255, 255, 255)
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrim)
    }
}
