package com.islamws.bab

import android.app.Application
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The way he uses it: the sheet is open, and he drags down starting on a card
 * inside the scrolling list, or on the header above it. The touch belongs to the
 * card or to the list before it belongs to the sheet, so this checks the real
 * dispatch: a touch on a card must reach the pull, move the sheet with the
 * finger, and close it when he lets go past the mark.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class SheetPullTest {

    private class Built(val sheet: FrameLayout, val scroll: ScrollView, val card: View, val header: View)

    private fun build(scrollY: Int = 0): Built {
        val app: Application = ApplicationProvider.getApplicationContext()
        val sheet = FrameLayout(app)
        sheet.layoutParams = ViewGroup.LayoutParams(1000, 2000)
        val column = LinearLayout(app)
        column.orientation = LinearLayout.VERTICAL
        val header = View(app)
        header.layoutParams = LinearLayout.LayoutParams(1000, 100)
        column.addView(header)
        val scroll = ScrollView(app)
        val cards = LinearLayout(app)
        cards.orientation = LinearLayout.VERTICAL
        val card = View(app)
        card.layoutParams = LinearLayout.LayoutParams(1000, 300)
        card.isClickable = true
        cards.addView(card)
        repeat(10) {
            val filler = View(app)
            filler.layoutParams = LinearLayout.LayoutParams(1000, 300)
            cards.addView(filler)
        }
        scroll.addView(cards)
        column.addView(scroll)
        sheet.addView(column)
        // Laid out for real so the sheet has a height and the list can scroll.
        sheet.measure(
            View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY)
        )
        sheet.layout(0, 0, 1000, 2000)
        scroll.scrollTo(0, scrollY)
        return Built(sheet, scroll, card, header)
    }

    private fun pull(built: Built, closed: MutableList<Boolean>, moved: MutableList<Float>): SheetPull {
        val pull = SheetPull(
            sheet = { built.sheet },
            listScroll = { built.scroll.scrollY },
            thresholdPx = 160,
            onDrag = { down -> moved.add(down) },
            onRelease = { close -> closed.add(close) }
        )
        // The pull sits on the list and on the card, exactly as it does on the phone.
        built.scroll.setOnTouchListener(pull)
        built.card.setOnTouchListener(pull)
        return pull
    }

    private fun touch(action: Int, y: Float, at: Long): MotionEvent {
        val event = MotionEvent.obtain(0L, at, action, 10f, y, 0)
        return event
    }

    @Test
    fun aDragDownStartingOnACardMovesTheSheetAndClosesIt() {
        val built = build()
        val closed = ArrayList<Boolean>()
        val moved = ArrayList<Float>()
        pull(built, closed, moved)

        // He puts a finger on a card and pulls down 40, then 260 pixels.
        built.card.dispatchTouchEvent(touch(MotionEvent.ACTION_DOWN, 100f, 0L))
        built.card.dispatchTouchEvent(touch(MotionEvent.ACTION_MOVE, 140f, 100L))
        built.card.dispatchTouchEvent(touch(MotionEvent.ACTION_MOVE, 360f, 200L))
        built.card.dispatchTouchEvent(touch(MotionEvent.ACTION_UP, 360f, 240L))

        assertTrue("the sheet must follow the finger, it moved " + moved, moved.isNotEmpty())
        assertEquals(260f, moved.last(), 1f)
        assertEquals(listOf(false), closed)
    }

    @Test
    fun lettingGoEarlySettlesItBack() {
        val built = build()
        val closed = ArrayList<Boolean>()
        val moved = ArrayList<Float>()
        pull(built, closed, moved)

        built.card.dispatchTouchEvent(touch(MotionEvent.ACTION_DOWN, 100f, 0L))
        built.card.dispatchTouchEvent(touch(MotionEvent.ACTION_MOVE, 160f, 400L))
        built.card.dispatchTouchEvent(touch(MotionEvent.ACTION_UP, 160f, 900L))

        assertEquals(listOf(true), closed)
    }

    @Test
    fun aQuickThrowClosesItEvenWithoutMuchDistance() {
        val built = build()
        val closed = ArrayList<Boolean>()
        val moved = ArrayList<Float>()
        pull(built, closed, moved)

        built.card.dispatchTouchEvent(touch(MotionEvent.ACTION_DOWN, 100f, 0L))
        // 60 pixels in 20 milliseconds is 3000 pixels a second.
        built.card.dispatchTouchEvent(touch(MotionEvent.ACTION_MOVE, 160f, 20L))
        built.card.dispatchTouchEvent(touch(MotionEvent.ACTION_UP, 160f, 25L))

        assertEquals(listOf(false), closed)
    }

    @Test
    fun aDragDownStartingOnTheHeaderWorksToo() {
        val built = build()
        val closed = ArrayList<Boolean>()
        val moved = ArrayList<Float>()
        val pull = pull(built, closed, moved)
        built.header.setOnTouchListener(pull)

        built.header.dispatchTouchEvent(touch(MotionEvent.ACTION_DOWN, 50f, 0L))
        built.header.dispatchTouchEvent(touch(MotionEvent.ACTION_MOVE, 300f, 200L))
        built.header.dispatchTouchEvent(touch(MotionEvent.ACTION_UP, 300f, 260L))

        assertEquals(250f, moved.last(), 1f)
        assertEquals(listOf(false), closed)
    }

    @Test
    fun aListThatCanStillScrollKeepsItsOwnGesture() {
        val built = build(scrollY = 400)
        val closed = ArrayList<Boolean>()
        val moved = ArrayList<Float>()
        pull(built, closed, moved)

        built.card.dispatchTouchEvent(touch(MotionEvent.ACTION_DOWN, 100f, 0L))
        built.card.dispatchTouchEvent(touch(MotionEvent.ACTION_MOVE, 400f, 100L))
        built.card.dispatchTouchEvent(touch(MotionEvent.ACTION_UP, 400f, 140L))

        assertTrue("the sheet must not move while the list is scrolled", moved.isEmpty())
        assertTrue(closed.isEmpty())
    }

    @Test
    fun aTapOnACardIsNotADrag() {
        val built = build()
        val closed = ArrayList<Boolean>()
        val moved = ArrayList<Float>()
        pull(built, closed, moved)

        built.card.dispatchTouchEvent(touch(MotionEvent.ACTION_DOWN, 100f, 0L))
        built.card.dispatchTouchEvent(touch(MotionEvent.ACTION_UP, 103f, 60L))

        assertTrue(moved.isEmpty())
        assertTrue(closed.isEmpty())
    }

    @Test
    fun aHiddenSheetIgnoresEverything() {
        val built = build()
        built.sheet.visibility = View.GONE
        val closed = ArrayList<Boolean>()
        val moved = ArrayList<Float>()
        pull(built, closed, moved)

        built.card.dispatchTouchEvent(touch(MotionEvent.ACTION_DOWN, 100f, 0L))
        built.card.dispatchTouchEvent(touch(MotionEvent.ACTION_MOVE, 400f, 100L))
        assertTrue(moved.isEmpty())
        assertFalse(closed.isNotEmpty())
    }
}
