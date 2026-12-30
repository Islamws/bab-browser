package com.islamws.bab

import android.content.Context
import android.view.MotionEvent
import android.webkit.WebView

/**
 * A tab's WebView that knows when he is pulling past the top of the page.
 * The page itself says so: the WebView over-scrolls only when the page's own
 * scrolling has run out at the top. A map, a canvas or a list that scrolls
 * inside the page swallows the pull and never reports it, so pulling there
 * does not reload the page by mistake.
 */
class BabWebView(context: Context) : WebView(context) {

    /** True from the moment this touch pulled past the top until the finger lifts. */
    var pulledPastTop: Boolean = false
        private set

    /**
     * True when this touch began inside something on the page that is
     * scrolled down (a drawer, a list, a frame): the page says so on
     * touchstart. A pull there scrolls that back up and never reloads.
     */
    var innerScrolled: Boolean = false

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) pulledPastTop = false
        // innerScrolled is reset only in dispatchTouchEvent, before the page sees the touch.
        return super.onTouchEvent(event)
    }

    /**
     * True while this page is the small player's: it is drawn shrunk in a
     * corner over the tab he is using, and every touch goes to that tab (the
     * small player's own cover takes the ones on the window).
     */
    var passTouches: Boolean = false

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (passTouches) return false
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            pulledPastTop = false
            innerScrolled = false
        }
        return super.dispatchTouchEvent(event)
    }

    override fun onOverScrolled(scrollX: Int, scrollY: Int, clampedX: Boolean, clampedY: Boolean) {
        if (clampedY && scrollY <= 0) pulledPastTop = true
        super.onOverScrolled(scrollX, scrollY, clampedX, clampedY)
    }

    /** Whether a pull here should reload: at the very top, and the page let the pull through. */
    fun readyToReload(): Boolean = PullGuard.ready(scrollY, pulledPastTop, innerScrolled)

    /** How far down the page he has read, for the line on the pill. */
    fun readFraction(): Float = ReadProgress.of(
        computeVerticalScrollOffset(), computeVerticalScrollRange(), computeVerticalScrollExtent()
    )
}
