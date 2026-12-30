package com.islamws.bab

import android.animation.ValueAnimator
import android.app.Activity
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.ImageView
import kotlin.math.abs

/**
 * The small player: when he leaves a tab whose video is playing, that tab's
 * page stays exactly where it is in the page area, on top, but cut down to
 * the video's box and shrunk into a corner. It is never taken out of the
 * window, so the site never sees the page go to the background and the video
 * plays on, picture and sound. Nothing is put into the page. A tap takes him
 * back to the tab; it can be dragged, paused or closed.
 */
class MiniPlayer(
    private val activity: Activity,
    private val area: FrameLayout,
    private val onOpen: (WebView) -> Unit
) {

    /** Where the video sits in the page: its box, in the page's own units, and the page's width. */
    data class Box(val left: Float, val top: Float, val width: Float, val height: Float, val pageWidth: Float, val paused: Boolean)

    var web: BabWebView? = null
        private set

    private var cover: FrameLayout? = null
    private var playButton: ImageView? = null
    private var hidden = false

    /** The window's corner and size, inside the page area's padding. */
    private var fx = -1f
    private var fy = -1f
    private var fw = 0
    private var fh = 0
    private var last: Box? = null
    private var cutLeft = 0f
    private var cutTop = 0f
    private var cutScale = 1f

    private val tick = object : Runnable {
        override fun run() {
            val page = web ?: return
            if (page.parent !== area) {
                hide()
                return
            }
            measure(page) { box -> if (box == null) hide() else place(box) }
            area.postDelayed(this, 1000L)
        }
    }

    /** True for the views that belong to the small player, which the page area keeps. */
    fun owns(view: View): Boolean = view === web || view === cover

    /**
     * [page] is in the page area and he is moving to another tab. It stays
     * there, out of sight and out of the way of touches, while it is asked
     * whether a video is playing; if not, it is taken out as tabs always were.
     */
    fun offer(page: BabWebView) {
        hide()
        if (page.parent !== area) return
        web = page
        page.passTouches = true
        page.alpha = 0f
        measure(page) { box ->
            if (web !== page) return@measure
            if (box == null || box.paused) {
                hide()
                return@measure
            }
            if (cover == null) cover = makeCover()
            place(box)
            area.removeCallbacks(tick)
            area.postDelayed(tick, 1000L)
        }
    }

    /** The page is his tab again: back to its full size, left where it is. */
    fun release() {
        area.removeCallbacks(tick)
        val page = web ?: return
        web = null
        reset(page)
        cover?.let { area.removeView(it) }
        cover = null
        playButton = null
        last = null
    }

    /** Takes the window away and the page out of the page area, as a tab he left. */
    fun hide() {
        val page = web
        release()
        page?.let { if (it.parent === area) area.removeView(it) }
    }

    /** Out of sight while the screen is given to something else (picture in picture). */
    fun setHidden(hide: Boolean) {
        hidden = hide
        val a = if (hide) 0f else 1f
        if (last != null) web?.alpha = a
        cover?.alpha = a
    }

    private fun reset(page: BabWebView) {
        page.passTouches = false
        page.clipBounds = null
        page.scaleX = 1f
        page.scaleY = 1f
        page.translationX = 0f
        page.translationY = 0f
        page.alpha = 1f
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

    private fun contentW() = area.width - area.paddingLeft - area.paddingRight
    private fun contentH() = area.height - area.paddingTop - area.paddingBottom

    /** Cuts the page down to the video's box and puts that box where the window is. */
    private fun place(box: Box) {
        val page = web ?: return
        val shell = cover ?: return
        if (box.pageWidth <= 0f || page.width <= 0) return
        last = box
        val k = page.width / box.pageWidth
        val l = box.left * k
        val t = box.top * k
        val w = box.width * k
        val h = box.height * k
        fw = (contentW() * 0.48f).toInt().coerceAtLeast(dp(160))
        fh = (fw * (h / w).coerceIn(0.4f, 1.8f)).toInt()
        if (fx < 0f || fy < 0f) {
            fx = (contentW() - fw - dp(12)).toFloat()
            fy = (contentH() - fh - dp(130)).toFloat().coerceAtLeast(dp(12).toFloat())
        }
        fx = fx.coerceIn(0f, (contentW() - fw).toFloat().coerceAtLeast(0f))
        fy = fy.coerceIn(0f, (contentH() - fh).toFloat().coerceAtLeast(0f))
        val s = fw / w
        page.clipBounds = Rect(l.toInt(), t.toInt(), (l + w).toInt(), (t + h).toInt())
        page.pivotX = 0f
        page.pivotY = 0f
        page.scaleX = s
        page.scaleY = s
        cutLeft = l
        cutTop = t
        cutScale = s
        if (shell.parent == null) area.addView(shell, FrameLayout.LayoutParams(fw, fh))
        else if (shell.layoutParams.width != fw || shell.layoutParams.height != fh) {
            shell.layoutParams = shell.layoutParams.apply { width = fw; height = fh }
        }
        move()
        playButton?.setImageResource(if (box.paused) R.drawable.ic_play else R.drawable.ic_pause)
        if (!hidden && page.alpha < 1f) {
            page.animate().alpha(1f).setDuration(Motion.ms(180L)).start()
            shell.alpha = 1f
        }
    }

    /** The page and its cover follow the window's corner. */
    private fun move() {
        val page = web ?: return
        val shell = cover ?: return
        page.translationX = fx - cutLeft * cutScale
        page.translationY = fy - cutTop * cutScale
        shell.translationX = fx
        shell.translationY = fy
    }

    private fun makeCover(): FrameLayout {
        val shell = FrameLayout(activity)
        shell.background = GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
            setStroke(dp(1), 0x40FFFFFF)
        }
        val touch = View(activity)
        var downX = 0f
        var downY = 0f
        var startX = 0f
        var startY = 0f
        var moved = false
        val taps = GestureDetector(activity, object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                web?.let { page ->
                    release()
                    onOpen(page)
                }
                return true
            }
        })
        touch.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX
                    downY = ev.rawY
                    startX = fx
                    startY = fy
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downX
                    val dy = ev.rawY - downY
                    if (moved || abs(dx) > dp(8) || abs(dy) > dp(8)) {
                        moved = true
                        fx = (startX + dx).coerceIn(0f, (contentW() - fw).toFloat().coerceAtLeast(0f))
                        fy = (startY + dy).coerceIn(0f, (contentH() - fh).toFloat().coerceAtLeast(0f))
                        move()
                    }
                }
                MotionEvent.ACTION_UP -> if (moved) snap()
            }
            if (!moved) taps.onTouchEvent(ev)
            true
        }
        shell.addView(touch, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        shell.addView(button(R.drawable.ic_close) { closeAndPause() },
            FrameLayout.LayoutParams(dp(30), dp(30), Gravity.TOP or Gravity.END).apply { setMargins(dp(5), dp(5), dp(5), dp(5)) })
        val play = button(R.drawable.ic_pause) { togglePlay() }
        shell.addView(play, FrameLayout.LayoutParams(dp(30), dp(30), Gravity.TOP or Gravity.START).apply { setMargins(dp(5), dp(5), dp(5), dp(5)) })
        playButton = play
        shell.alpha = 0f
        return shell
    }

    /** Lets go against the nearer side, the way such windows do. */
    private fun snap() {
        val left = dp(12).toFloat()
        val right = (contentW() - fw - dp(12)).toFloat()
        val target = if (fx + fw / 2f < contentW() / 2f) left else right
        val from = fx
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = Motion.ms(260L)
            interpolator = PillWarp.Spring(0.8f, 12f)
            addUpdateListener {
                fx = from + (target - from) * (it.animatedValue as Float)
                move()
            }
            start()
        }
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
