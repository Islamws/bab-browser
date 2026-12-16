package com.islamws.bab

import android.view.MotionEvent
import android.view.View

/**
 * Dragging a sheet down to close it.
 *
 * The list inside the sheet scrolls, and every card in it is clickable, so the
 * touch belongs to them before it belongs to the sheet: a drag that starts on a
 * card is a scroll, and the sheet above never hears about it. This sits on the
 * list and on each card, and stays out of the way until the list is at its top
 * and the finger is heading down. Only then does it take the gesture and move
 * the sheet with the finger. Let go past the mark, or throw it, and it closes;
 * let go early and it settles back.
 */
class SheetPull(
    private val sheet: () -> View?,
    private val listScroll: () -> Int,
    private val thresholdPx: Int,
    private val onDrag: (Float) -> Unit,
    private val onRelease: (close: Boolean) -> Unit
) : View.OnTouchListener {

    /** How fast a finger has to be going to count as a throw, in pixels a second. */
    private val flickSpeed = 900f

    /** The smallest movement that is a drag rather than a shaky tap. */
    private val slopPx = 12

    private var startY = 0f
    private var lastY = 0f
    private var lastAt = 0L
    private var speed = 0f
    private var pulling = false

    fun isPulling(): Boolean = pulling

    override fun onTouch(view: View, event: MotionEvent): Boolean {
        val target = sheet() ?: return false
        if (target.visibility != View.VISIBLE) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startY = event.rawY
                lastY = event.rawY
                lastAt = event.eventTime
                speed = 0f
                pulling = false
            }
            MotionEvent.ACTION_MOVE -> {
                val since = (event.eventTime - lastAt).coerceAtLeast(1L)
                speed = (event.rawY - lastY) * 1000f / since
                lastY = event.rawY
                lastAt = event.eventTime
                val down = event.rawY - startY
                if (!pulling) {
                    // Only from the top of the list, and only downward: scrolling
                    // up the list stays a scroll.
                    if (listScroll() > 0 || down <= slopPx) return false
                    pulling = true
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                }
                onDrag(down.coerceAtLeast(0f))
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (pulling) {
                    val down = event.rawY - startY
                    val thrown = speed > flickSpeed
                    pulling = false
                    onRelease(down < thresholdPx && !thrown)
                    return true
                }
            }
        }
        return false
    }
}
