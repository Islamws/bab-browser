package com.islamws.bab

import android.app.Activity
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.ImageView
import kotlin.math.abs

/**
 * The small player: when he leaves a tab whose video is playing, the tab's
 * page goes into a little window in a corner, moved and scaled so only the
 * video shows. The page itself is not changed (no styles put into it), so the
 * site sees nothing different and the video plays on, picture and sound.
 * A tap takes him back to the tab; it can be dragged anywhere, paused, or
 * closed.
 */
class MiniPlayer(
    private val activity: Activity,
    private val root: ViewGroup,
    private val onOpen: (WebView) -> Unit
) {

    /** Where the video sits in the page: its box, in the page's own units, and the page's width. */
    data class Box(val left: Float, val top: Float, val width: Float, val height: Float, val pageWidth: Float, val paused: Boolean)

    var web: WebView? = null
        private set

    private var frame: FrameLayout? = null
    private var holder: FrameLayout? = null
    private var playButton: ImageView? = null
    private var pageW = 0
    private var pageH = 0
    private var shownAt = 0L

    private val tick = object : Runnable {
        override fun run() {
            val page = web ?: return
            measure(page) { box -> if (box == null) hide() else place(box) }
            root.postDelayed(this, 1000L)
        }
    }

    /**
     * Takes [page] out of the tab area into the corner. Shown only once the
     * page says it has a video; a page that is only sound goes back to
     * playing out of sight, as before.
     */
    fun show(page: WebView, width: Int, height: Int) {
        hide()
        if (width <= 0 || height <= 0) return
        pageW = width
        pageH = height
        val outer = FrameLayout(activity)
        outer.elevation = dp(14).toFloat()
        outer.clipChildren = true
        outer.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, dp(14).toFloat())
            }
        }
        outer.clipToOutline = true
        outer.setBackgroundColor(Color.BLACK)
        outer.alpha = 0f

        val inner = FrameLayout(activity)
        (page.parent as? ViewGroup)?.removeView(page)
        inner.addView(page, FrameLayout.LayoutParams(width, height))
        outer.addView(inner, FrameLayout.LayoutParams(width, height))

        outer.addView(cover(), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val close = button(R.drawable.ic_close) { closeAndPause() }
        outer.addView(close, FrameLayout.LayoutParams(dp(30), dp(30), Gravity.TOP or Gravity.END).apply { setMargins(dp(5), dp(5), dp(5), dp(5)) })
        val play = button(R.drawable.ic_pause) { togglePlay() }
        outer.addView(play, FrameLayout.LayoutParams(dp(30), dp(30), Gravity.TOP or Gravity.START).apply { setMargins(dp(5), dp(5), dp(5), dp(5)) })

        val w = (root.width * 0.48f).toInt().coerceAtLeast(dp(160))
        root.addView(outer, FrameLayout.LayoutParams(w, (w * 9f / 16f).toInt()))
        outer.x = (root.width - w - dp(12)).toFloat()
        outer.y = (root.height - (w * 9f / 16f) - dp(130)).coerceAtLeast(dp(60).toFloat())

        web = page
        frame = outer
        holder = inner
        playButton = play
        shownAt = System.currentTimeMillis()
        root.removeCallbacks(tick)
        // The first look comes a moment later, once the page has drawn in its new place.
        root.postDelayed(tick, 120L)
    }

    /** Puts the page back as it was and takes the window away. The page keeps playing or not, as it was. */
    fun hide() {
        root.removeCallbacks(tick)
        val page = web
        web = null
        page?.let {
            (it.parent as? ViewGroup)?.removeView(it)
            it.scaleX = 1f
            it.scaleY = 1f
            it.translationX = 0f
            it.translationY = 0f
        }
        frame?.let { root.removeView(it) }
        frame = null
        holder = null
        playButton = null
    }

    /** Hidden while the screen is given to something else (picture in picture). */
    fun setHidden(hidden: Boolean) {
        frame?.visibility = if (hidden) View.GONE else View.VISIBLE
    }

    private fun closeAndPause() {
        web?.evaluateJavascript(PAUSE_JS, null)
        hide()
    }

    private fun togglePlay() {
        web?.evaluateJavascript(TOGGLE_JS) { result ->
            playButton?.setImageResource(if (result?.contains("paused") == true) R.drawable.ic_play else R.drawable.ic_pause)
        }
    }

    private fun measure(page: WebView, then: (Box?) -> Unit) {
        try {
            page.evaluateJavascript(FIND_JS) { result -> then(parse(result)) }
        } catch (e: Throwable) {
            then(null)
        }
    }

    /** Moves and scales the page so the video's box fills the window. */
    private fun place(box: Box) {
        val page = web ?: return
        val outer = frame ?: return
        if (box.pageWidth <= 0f || box.width <= 0f || box.height <= 0f) return
        val k = pageW / box.pageWidth
        val ratio = (box.height / box.width).coerceIn(0.4f, 1.8f)
        val w = outer.width.takeIf { it > 0 } ?: outer.layoutParams.width
        val h = (w * ratio).toInt()
        if (outer.layoutParams.height != h) {
            outer.layoutParams = outer.layoutParams.apply { height = h }
        }
        val s = w / (box.width * k)
        page.pivotX = 0f
        page.pivotY = 0f
        page.scaleX = s
        page.scaleY = s
        page.translationX = -box.left * k * s
        page.translationY = -box.top * k * s
        playButton?.setImageResource(if (box.paused) R.drawable.ic_play else R.drawable.ic_pause)
        if (outer.alpha < 1f) outer.animate().alpha(1f).setDuration(Motion.ms(180L)).start()
    }

    /** Takes every touch, so none reaches the page: a tap opens the tab, a drag moves the window. */
    private fun cover(): View {
        val view = View(activity)
        var downX = 0f
        var downY = 0f
        var startX = 0f
        var startY = 0f
        var moved = false
        val taps = GestureDetector(activity, object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                web?.let { page ->
                    hide()
                    onOpen(page)
                }
                return true
            }
        })
        view.setOnTouchListener { _, ev ->
            val outer = frame ?: return@setOnTouchListener false
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX
                    downY = ev.rawY
                    startX = outer.x
                    startY = outer.y
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downX
                    val dy = ev.rawY - downY
                    if (moved || abs(dx) > dp(8) || abs(dy) > dp(8)) {
                        moved = true
                        outer.x = (startX + dx).coerceIn(0f, (root.width - outer.width).toFloat())
                        outer.y = (startY + dy).coerceIn(0f, (root.height - outer.height).toFloat())
                    }
                }
                MotionEvent.ACTION_UP -> if (moved) snap(outer)
            }
            if (!moved) taps.onTouchEvent(ev)
            true
        }
        return view
    }

    /** Lets go against the nearer side, the way such windows do. */
    private fun snap(outer: View) {
        val left = dp(12).toFloat()
        val right = (root.width - outer.width - dp(12)).toFloat()
        val x = if (outer.x + outer.width / 2f < root.width / 2f) left else right
        outer.animate().x(x).setDuration(Motion.ms(260L)).setInterpolator(PillWarp.Spring(0.8f, 12f)).start()
    }

    private fun button(icon: Int, onClick: () -> Unit): ImageView {
        val b = ImageView(activity)
        b.setImageResource(icon)
        b.setColorFilter(Color.WHITE)
        b.setPadding(dp(6), dp(6), dp(6), dp(6))
        b.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0x88000000.toInt())
        }
        b.contentDescription = Lang.t(if (icon == R.drawable.ic_close) "Close" else "Play or pause")
        b.setOnClickListener { onClick() }
        return b
    }

    private fun dp(v: Int): Int = (v * activity.resources.displayMetrics.density).toInt()

    companion object {
        /** The biggest video on the page that has started, and where it is. */
        const val FIND_JS = """(function(){try{
var best=null,area=0;
document.querySelectorAll('video').forEach(function(v){
 var r=v.getBoundingClientRect(); var a=r.width*r.height;
 if(a>area&&r.width>40&&r.height>30&&(v.currentTime>0||!v.paused)){best=v;area=a;}
});
if(!best)return '';
var r=best.getBoundingClientRect();
return [r.left,r.top,r.width,r.height,window.innerWidth,best.paused?1:0].join(',');
}catch(e){return '';}})()"""

        const val PAUSE_JS = """(function(){document.querySelectorAll('video,audio').forEach(function(v){try{v.pause()}catch(e){}});})()"""

        const val TOGGLE_JS = """(function(){var best=null,area=0;
document.querySelectorAll('video').forEach(function(v){var r=v.getBoundingClientRect();var a=r.width*r.height;if(a>area){best=v;area=a;}});
if(!best)return '';if(best.paused){best.play();return 'playing';}best.pause();return 'paused';})()"""

        /** The answer of [FIND_JS], or null when there is no video. */
        fun parse(result: String?): Box? {
            val text = result?.trim()?.removeSurrounding("\"") ?: return null
            val bits = text.split(',').mapNotNull { it.trim().toFloatOrNull() }
            if (bits.size < 6) return null
            if (bits[2] <= 0f || bits[3] <= 0f || bits[4] <= 0f) return null
            return Box(bits[0], bits[1], bits[2], bits[3], bits[4], bits[5] > 0.5f)
        }
    }
}
