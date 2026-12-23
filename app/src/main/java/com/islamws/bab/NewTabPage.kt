package com.islamws.bab

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The page a new tab opens on, in the shape he chose: his own background, the
 * clock as a gradient with the day under it, a grid of sites four to a row, and
 * the search bar at the bottom.
 *
 * Everything about it is his to change and everything he changes is kept: the
 * tiles in the order he dragged them, their names and colours, how many fit in
 * a row, the clock's size and where it sits. The arranging controls only appear
 * when he taps the clock, so the page is empty of chrome the rest of the time.
 *
 * Two tiles are Bab's own rather than a site: Downloads opens the download list,
 * and Mediora opens his other app. A third, Files, opens the phone's file app.
 */
/** A tile: an address, the name under it, and a colour of his own if he set one. */
typealias Tile = Tiles.Tile

class NewTabPage(private val host: Activity) {

    companion object {
        const val DOWNLOADS = "bab://downloads"
        const val FILES = "bab://files"
        const val MEDIORA = "app://mediora"

        /** What Mediora may be installed as; the first that answers is his app. */
        private val MEDIORA_PACKAGES get() = MedioraHandoff.PACKAGES

        /** The clock's gradient, left to right, as the design draws it. */
        private val CLOCK_COLOURS = intArrayOf(0xFFF2762F.toInt(), 0xFFD6417A.toInt(), 0xFF6D2FBF.toInt())

        /**
         * The sizes the slider steps through. The top of the range is a clock
         * that fills the width of the page; the one under it is where it starts,
         * which is nearer the mockup than the old default was.
         */
        val SIZES = intArrayOf(56, 72, 96, 128, 168, 210)

        /** Where the slider starts on a fresh page: the fourth step, not the first. */
        const val DEFAULT_SIZE = 128
    }

    private val root = FrameLayout(host)
    private val scroll = ScrollView(host)
    private val column = LinearLayout(host)
    private val clock = GradientClock(host)
    private val date = TextView(host)
    /** The day's name under a stacked clock, in the clock's own colours. */
    private val weekday = GradientClock(host)
    /** The day and the date: one over the other, or side by side. */
    private val dateRow = LinearLayout(host)
    private val arrange = LinearLayout(host)
    private val selection = LinearLayout(host)
    private val grid = LinearLayout(host)
    private val hint = TextView(host)
    private val ticker = Handler(Looper.getMainLooper())

    private var arranging = false
    private var selected = -1
    private var dragging = false

    /** Sites whose icon is already being fetched, so one fetch is one fetch. */
    private val fetching = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /** The tiles as they were when he held one, so a drag works on a copy. */
    private var held: MutableList<Tile> = ArrayList()

    private val everySecond = object : Runnable {
        override fun run() {
            showTime()
            ticker.postDelayed(this, 1000)
        }
    }

    init {
        Prefs.twelveHoursOnce()
        build()
    }

    private fun dp(value: Int): Int = (value * host.resources.displayMetrics.density).toInt()
    private fun dpf(value: Float): Float = value * host.resources.displayMetrics.density
    private fun colour(id: Int): Int = androidx.core.content.ContextCompat.getColor(host, id)

    /**
     * Whether the page behind the words is light. His photo may be light or
     * dark, so the words are chosen rather than fixed; the dimming the backdrop
     * already applies counts, because it is what the words actually sit on.
     */
    private fun onLight(): Boolean {
        val base = if (Prefs.bgKind == Prefs.BG_PICTURE) photoLuminance() else luminance(Prefs.bgColor)
        val dim = Prefs.bgDim.coerceIn(0f, 0.9f)
        // The backdrop dims his picture with black in the dark theme and washes
        // it towards white in the light one, so the words have to be chosen from
        // what is actually drawn under them, not from the colour he picked.
        val drawn = if (darkTheme()) {
            base * (1f - dim)
        } else {
            val wash = (dim + 0.38f).coerceIn(0f, 0.92f)
            base * (1f - wash) + wash
        }
        return drawn > 0.5f
    }

    private fun darkTheme(): Boolean {
        val mode = host.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK
        return mode == android.content.res.Configuration.UI_MODE_NIGHT_YES
    }

    /**
     * A soft scrim behind a line of words, so it reads over a photo that is busy
     * or halfway between light and dark rather than only over a flat colour.
     */
    private fun scrimForText(): GradientDrawable {
        val fill = if (onLight()) 0x59FFFFFF else 0x66000000
        return rounded(fill, dpf(12f))
    }

    private fun luminance(value: Int): Float {
        val r = Color.red(value) / 255f
        val g = Color.green(value) / 255f
        val b = Color.blue(value) / 255f
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    /** The photo's own brightness, read from a small copy rather than the full picture. */
    private fun photoLuminance(): Float {
        val path = Prefs.bgImage ?: return luminance(Prefs.bgColor)
        return try {
            val file = File(path)
            if (!file.exists()) return luminance(Prefs.bgColor)
            val opts = BitmapFactory.Options()
            opts.inSampleSize = 16
            val small = BitmapFactory.decodeFile(path, opts) ?: return luminance(Prefs.bgColor)
            var total = 0.0
            var count = 0
            val stepX = (small.width / 12).coerceAtLeast(1)
            val stepY = (small.height / 12).coerceAtLeast(1)
            var y = 0
            while (y < small.height) {
                var x = 0
                while (x < small.width) {
                    total += luminance(small.getPixel(x, y))
                    count++
                    x += stepX
                }
                y += stepY
            }
            small.recycle()
            if (count == 0) luminance(Prefs.bgColor) else (total / count).toFloat()
        } catch (e: Throwable) {
            luminance(Prefs.bgColor)
        }
    }

    private fun textPrimary(): Int = if (onLight()) 0xE6000000.toInt() else 0xF5FFFFFF.toInt()
    private fun textSecondary(): Int = if (onLight()) 0x99000000.toInt() else 0xCCFFFFFF.toInt()

    private fun build() {
        root.setBackgroundColor(Color.TRANSPARENT)
        scroll.isFillViewport = true
        scroll.overScrollMode = View.OVER_SCROLL_NEVER
        scroll.setVerticalScrollBarEnabled(false)

        column.orientation = LinearLayout.VERTICAL
        column.gravity = Gravity.CENTER_HORIZONTAL
        column.setPadding(dp(35), 0, dp(35), dp(24))

        column.addView(View(host), LinearLayout.LayoutParams(1, dp(96)))

        clock.gravity = Gravity.CENTER
        clock.isClickable = true
        clock.includeFontPadding = false
        clock.setOnClickListener { toggleArrange() }
        // A hold goes straight to everything the clock can do.
        clock.setOnLongClickListener {
            openClockSettings()
            true
        }
        column.addView(clock, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        weekday.gravity = Gravity.CENTER
        weekday.includeFontPadding = false
        weekday.setOnClickListener { toggleArrange() }
        dateRow.gravity = Gravity.CENTER
        dateRow.addView(weekday, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        date.letterSpacing = 0.18f
        date.gravity = Gravity.CENTER
        dateRow.addView(date, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        column.addView(dateRow, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(22) })

        buildArrangeBar()
        column.addView(arrange)

        buildSelectionBar()
        column.addView(selection)

        grid.orientation = LinearLayout.VERTICAL
        val gridParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        gridParams.topMargin = dp(34)
        column.addView(grid, gridParams)

        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        hint.gravity = Gravity.CENTER
        hint.text = "Hold a tile to edit, resize or remove it"
        hint.setPadding(0, dp(18), 0, dp(18))
        column.addView(hint)

        scroll.addView(column, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        root.addView(scroll, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))

    }

    /** The compact bar: 12h, the face, the size, and the handle that moves the clock. */
    private fun buildArrangeBar() {
        arrange.orientation = LinearLayout.HORIZONTAL
        arrange.gravity = Gravity.CENTER_VERTICAL
        arrange.visibility = View.GONE
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(30)
        )
        params.topMargin = dp(18)
        arrange.layoutParams = params
        arrange.background = rounded(
            if (onLight()) 0x33FFFFFF else 0x33FFFFFF, dpf(15f)
        )

        val chip = TextView(host)
        chip.text = if (Prefs.clock24) "24h" else "12h"
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        chip.gravity = Gravity.CENTER
        chip.setTextColor(Color.WHITE)
        chip.setPadding(dp(10), dp(3), dp(10), dp(3))
        chip.background = rounded(colour(R.color.accent), dpf(10f))
        chip.setOnClickListener {
            Prefs.clock24 = !Prefs.clock24
            chip.text = if (Prefs.clock24) "24h" else "12h"
            showTime()
        }
        val chipParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        chipParams.marginStart = dp(10)
        chipParams.marginEnd = dp(10)
        arrange.addView(chip, chipParams)

        val face = TextView(host)
        face.text = "Aa"
        face.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        face.setTextColor(textPrimary())
        face.gravity = Gravity.CENTER
        face.setPadding(dp(8), 0, dp(8), 0)
        face.setOnClickListener {
            Prefs.clockFace = ClockLook.next(ClockLook.FACES, Prefs.clockFace)
            showTime()
        }
        arrange.addView(face)

        // The clock's colours: the sky at this hour, or the sunset it always had.
        val sky = TextView(host)
        sky.text = paletteName()
        sky.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        sky.setTextColor(textPrimary())
        sky.gravity = Gravity.CENTER
        sky.setPadding(dp(8), 0, dp(8), 0)
        sky.contentDescription = "Clock colours"
        sky.setOnClickListener {
            Prefs.clockPalette = ClockLook.next(ClockLook.PALETTES, Prefs.clockPalette)
            sky.text = paletteName()
            showTime()
        }
        arrange.addView(sky)
        paletteChip = sky

        val slider = SeekBar(host)
        slider.max = SIZES.size - 1
        slider.progress = sizeIndex(Prefs.clockSize)
        val sliderParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        sliderParams.marginEnd = dp(8)
        arrange.addView(slider, sliderParams)
        slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                Prefs.clockSize = SIZES[progress.coerceIn(0, SIZES.size - 1)]
                showTime()
            }

            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) {}
        })

        val handle = TextView(host)
        handle.text = "✥"
        handle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        handle.setTextColor(textPrimary())
        handle.gravity = Gravity.CENTER
        handle.setPadding(dp(10), 0, dp(12), 0)
        handle.setOnTouchListener(object : View.OnTouchListener {
            private var fromY = 0f
            private var startOffset = 0
            override fun onTouch(view: View, event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        fromY = event.rawY
                        startOffset = Prefs.clockOffset
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val moved = ((event.rawY - fromY) / host.resources.displayMetrics.density).toInt()
                        Prefs.clockOffset = (startOffset + moved).coerceIn(-160, 260)
                        applyClockOffset()
                        return true
                    }
                }
                return true
            }
        })
        arrange.addView(handle)

        // Everything else: the layout, the face, the colours and the rest.
        val more = TextView(host)
        more.text = "⋯"
        more.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        more.setTextColor(textPrimary())
        more.gravity = Gravity.CENTER
        more.setPadding(dp(6), 0, dp(12), 0)
        more.contentDescription = "Clock settings"
        more.setOnClickListener { openClockSettings() }
        arrange.addView(more)
        hourChip = chip
    }

    private var paletteChip: TextView? = null
    private var hourChip: TextView? = null

    private fun paletteName(): String =
        ClockLook.PALETTES.firstOrNull { it.first == Prefs.clockPalette }?.second ?: "Ocean"

    /**
     * Every choice the clock has, in one sheet that stays open while he
     * tries them: the clock changes behind it as he taps.
     */
    private fun openClockSettings() {
        val sheet = Panel.sheet(host)
        sheet.title("Clock")
        fun changed() {
            showTime()
            refresh()
            paletteChip?.text = paletteName()
            hourChip?.text = if (Prefs.clock24) "24h" else "12h"
        }
        sheet.add(choiceRow("Style", ClockLook.THEMES, Prefs.clockTheme) {
            Prefs.clockTheme = it
            changed()
        })
        sheet.add(choiceRow("Hours", listOf("12" to "12 hours", "24" to "24 hours"), if (Prefs.clock24) "24" else "12") {
            Prefs.clock24 = it == "24"
            changed()
        })
        sheet.add(note("Face and colours are for Stacked and One line"))
        sheet.add(choiceRow("Face", ClockLook.FACES, Prefs.clockFace) {
            Prefs.clockFace = it
            changed()
        })
        sheet.add(choiceRow("Colours", ClockLook.PALETTES, Prefs.clockPalette) {
            Prefs.clockPalette = it
            changed()
        })
        sheet.add(choiceRow("Place", listOf("centre" to "Middle", "start" to "Side"),
            if (Prefs.clockAlign == ClockLook.START) "start" else "centre") {
            Prefs.clockAlign = if (it == "start") ClockLook.START else ClockLook.CENTRE
            changed()
        })
        val sizes = SIZES.map { it.toString() to sizeName(it) }
        sheet.add(choiceRow("Size", sizes, SIZES[sizeIndex(Prefs.clockSize)].toString()) {
            Prefs.clockSize = it.toInt()
            changed()
        })
        sheet.add(Grouped.switchRow(host, R.drawable.ic_text, "04 instead of 4", "A zero before a one-digit hour", Prefs.clockLeadingZero) {
            Prefs.clockLeadingZero = it
            changed()
        })
        sheet.add(Grouped.switchRow(host, R.drawable.ic_text, "AM and PM", "Beside a 12 hour clock", Prefs.clockAmPm) {
            Prefs.clockAmPm = it
            changed()
        })
        sheet.add(Grouped.switchRow(host, R.drawable.ic_text, "Day and date", "Under the clock", Prefs.clockDate) {
            Prefs.clockDate = it
            changed()
        })
        sheet.add(Grouped.switchRow(host, R.drawable.ic_text, "Show the clock", "Off leaves your sites and the search", Prefs.showClock) {
            Prefs.showClock = it
            changed()
        })
        sheet.row("Put it back where it started", sub = "Its place on the page") {
            Prefs.clockOffset = 0
            applyClockOffset()
        }
        sheet.show()
    }

    private fun sizeName(size: Int): String = when (SIZES.indexOf(size)) {
        0 -> "XS"
        1 -> "S"
        2 -> "M"
        3 -> "L"
        4 -> "XL"
        else -> "XXL"
    }

    private fun note(text: String): View {
        val line = TextView(host)
        line.text = text
        line.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        line.setTextColor(colour(R.color.text_secondary))
        line.setPadding(dp(16), dp(10), dp(16), 0)
        return line
    }

    /** A name, then its choices as chips in a row that scrolls sideways. */
    private fun choiceRow(title: String, options: List<Pair<String, String>>, current: String, pick: (String) -> Unit): View {
        val box = LinearLayout(host)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(16), dp(8), dp(8), dp(4))
        val label = TextView(host)
        label.text = title
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        label.setTextColor(colour(R.color.text_secondary))
        box.addView(label)
        val scroller = android.widget.HorizontalScrollView(host)
        scroller.isHorizontalScrollBarEnabled = false
        val row = LinearLayout(host)
        row.setPadding(0, dp(6), 0, dp(4))
        scroller.addView(row)
        box.addView(scroller)
        var chosen = current
        fun paint() {
            for (i in 0 until row.childCount) {
                val chip = row.getChildAt(i) as TextView
                val on = chip.tag == chosen
                chip.setTextColor(if (on) Color.WHITE else colour(R.color.text_primary))
                chip.background = rounded(if (on) colour(R.color.accent) else 0x1F888888, dpf(16f))
            }
        }
        options.forEach { (key, name) ->
            val chip = TextView(host)
            chip.tag = key
            chip.text = name
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            chip.setPadding(dp(14), dp(7), dp(14), dp(7))
            chip.setOnClickListener {
                chosen = key
                paint()
                pick(key)
            }
            row.addView(chip, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) })
        }
        paint()
        return box
    }

    /** Edit, Resize, Remove: what a held tile offers, in the app's own dark bar. */
    private fun buildSelectionBar() {
        selection.orientation = LinearLayout.HORIZONTAL
        selection.gravity = Gravity.CENTER
        selection.visibility = View.GONE
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(34)
        )
        params.topMargin = dp(12)
        params.gravity = Gravity.CENTER_HORIZONTAL
        selection.layoutParams = params
        selection.background = rounded(0xE6222222.toInt(), dpf(17f))
    }

    private fun fillSelection() {
        selection.removeAllViews()
        listOf("Edit", "Resize", "Remove").forEachIndexed { index, label ->
            val item = TextView(host)
            item.text = label
            item.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            item.setTextColor(0xFFFFFFFF.toInt())
            item.gravity = Gravity.CENTER
            item.setPadding(dp(14), 0, dp(14), 0)
            item.setOnClickListener {
                when (index) {
                    0 -> editTile(selected)
                    1 -> resizeTiles()
                    else -> removeTile(selected)
                }
            }
            selection.addView(item, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT
            ))
        }
    }

    private fun rounded(fill: Int, radius: Float): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = radius
        }

    private fun toggleArrange() {
        arranging = !arranging
        arrange.visibility = if (arranging) View.VISIBLE else View.GONE
        if (!arranging) {
            selected = -1
            selection.visibility = View.GONE
            renderTiles()
        }
    }

    private fun applyClockOffset() {
        val params = clock.layoutParams as? LinearLayout.LayoutParams ?: return
        params.topMargin = dp(Prefs.clockOffset.coerceIn(-160, 260))
        clock.layoutParams = params
    }

    fun refresh() {
        try {
            showTime()
            date.background = scrimForText()
            date.setPadding(dp(12), dp(4), dp(12), dp(4))
            hint.background = scrimForText()
            hint.setPadding(dp(12), dp(4), dp(12), dp(4))
            hint.setTextColor(textSecondary())
            applyClockOffset()
            clock.visibility = if (Prefs.showClock) View.VISIBLE else View.GONE
            val dated = Prefs.showClock && Prefs.clockDate
            dateRow.visibility = if (dated) View.VISIBLE else View.GONE
            weekday.visibility = if (Prefs.clockTheme == "line") View.GONE else View.VISIBLE
            // The clock in the middle, or at the side of the page.
            val side = if (Prefs.clockAlign == ClockLook.START) Gravity.START else Gravity.CENTER_HORIZONTAL
            dateRow.gravity = if (Prefs.clockAlign == ClockLook.START) Gravity.START or Gravity.CENTER_VERTICAL else Gravity.CENTER
            listOf<View>(clock, dateRow).forEach { v ->
                (v.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
                    if (lp.gravity != side) {
                        lp.gravity = side
                        v.layoutParams = lp
                    }
                }
            }
            val textSide = if (Prefs.clockAlign == ClockLook.START) Gravity.START else Gravity.CENTER
            clock.gravity = textSide
            weekday.gravity = textSide
            date.gravity = textSide
            renderTiles()
        } catch (e: Throwable) {
            CrashLog.record(host, "refreshing the new tab page", e)
        }
    }

    /** The tiles as they are stored, in the order they appear. */
    private fun tiles(): List<Tile> = Tiles.parse(Prefs.shortcuts)

    private fun save(list: List<Tile>) {
        Prefs.shortcuts = Tiles.write(list)
    }

    private fun renderTiles() {
        grid.removeAllViews()
        val all = tiles()
        val columns = Prefs.tileColumns.coerceIn(3, 5)
        val entries = all.toMutableList()
        // The Add tile is always last, so there is always a way to add one.
        val cells = entries.size + 1
        val rows = (cells + columns - 1) / columns
        for (row in 0 until rows) {
            val line = LinearLayout(host)
            line.orientation = LinearLayout.HORIZONTAL
            line.gravity = Gravity.CENTER_HORIZONTAL
            for (col in 0 until columns) {
                val index = row * columns + col
                val cell = FrameLayout(host)
                val cellParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                cellParams.setMargins(dp(13), 0, dp(13), dp(14))
                if (index < entries.size) {
                    cell.addView(tileView(entries[index], index))
                } else if (index == entries.size) {
                    cell.addView(addTile())
                } else {
                    cell.visibility = View.INVISIBLE
                }
                line.addView(cell, cellParams)
            }
            grid.addView(line, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }
    }

    private fun tileView(tile: Tile, index: Int): View {
        val wrap = LinearLayout(host)
        wrap.orientation = LinearLayout.VERTICAL
        wrap.gravity = Gravity.CENTER_HORIZONTAL

        val square = FrameLayout(host)
        val size = dp(61)
        val squareParams = LinearLayout.LayoutParams(size, size)
        square.layoutParams = squareParams
        val fill = tile.colour ?: tileColour(tile)
        val shape = rounded(fill, dpf(17f))
        if (selected == index) {
            shape.setStroke(dp(2), colour(R.color.accent))
        }
        square.background = shape

        val icon = ImageView(host)
        icon.scaleType = ImageView.ScaleType.FIT_CENTER
        icon.setPadding(dp(11), dp(11), dp(11), dp(11))
        val bitmap = iconFor(tile)
        if (bitmap != null) icon.setImageBitmap(bitmap) else icon.setImageResource(R.drawable.ic_globe)
        if (bitmap != null) icon.setColorFilter(null) else icon.setColorFilter(Color.WHITE)
        square.addView(icon, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))

        wrap.addView(square)

        val label = TextView(host)
        label.text = titleOf(tile)
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        label.setTextColor(textPrimary())
        label.gravity = Gravity.CENTER
        label.maxLines = 1
        label.setShadowLayer(4f, 0f, 1f, if (onLight()) 0x33FFFFFF else 0x66000000)
        val labelParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        labelParams.topMargin = dp(12)
        wrap.addView(label, labelParams)

        wrap.setOnClickListener {
            if (selected == index) {
                selected = -1
                selection.visibility = View.GONE
                renderTiles()
            } else {
                open(tile)
            }
        }
        wrap.setOnLongClickListener {
            selected = index
            held = tiles().toMutableList()
            fillSelection()
            selection.visibility = View.VISIBLE
            renderTiles()
            true
        }
        wrap.setOnTouchListener(dragWatcher(index))
        return wrap
    }

    /**
     * Holding a tile and moving it over another swaps the two: the order is his,
     * and it is kept.
     */
    private fun dragWatcher(index: Int): View.OnTouchListener {
        return View.OnTouchListener { _, event ->
            if (selected != index) return@OnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    dragging = true
                    val target = tileAt(event.rawX, event.rawY)
                    if (target >= 0 && target != selected && target < held.size && selected < held.size) {
                        val moved = held.removeAt(selected)
                        held.add(target, moved)
                        save(held)
                        selected = target
                        renderTiles()
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val wasDragging = dragging
                    dragging = false
                    if (!wasDragging) {
                        // A tap on the held tile lets it go again.
                        selected = -1
                        selection.visibility = View.GONE
                        renderTiles()
                    }
                    true
                }
                else -> true
            }
        }
    }

    /** Which tile is under these screen coordinates, or -1. */
    private fun tileAt(rawX: Float, rawY: Float): Int {
        var index = 0
        for (r in 0 until grid.childCount) {
            val row = grid.getChildAt(r) as? ViewGroup ?: continue
            for (c in 0 until row.childCount) {
                val cell = row.getChildAt(c) ?: continue
                if (cell.visibility != View.VISIBLE) continue
                val box = android.graphics.Rect()
                cell.getGlobalVisibleRect(box)
                if (box.contains(rawX.toInt(), rawY.toInt())) return index
                index++
            }
        }
        return -1
    }

    private fun addTile(): View {
        val wrap = LinearLayout(host)
        wrap.orientation = LinearLayout.VERTICAL
        wrap.gravity = Gravity.CENTER_HORIZONTAL

        val square = FrameLayout(host)
        square.layoutParams = LinearLayout.LayoutParams(dp(61), dp(61))
        val shape = rounded(0x22FFFFFF, dpf(17f))
        shape.setStroke(dp(1), textSecondary())
        square.background = shape

        val plus = TextView(host)
        plus.text = "+"
        plus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
        plus.setTextColor(textSecondary())
        plus.gravity = Gravity.CENTER
        square.addView(plus, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        wrap.addView(square)

        val label = TextView(host)
        label.text = "Add site"
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        label.setTextColor(textSecondary())
        label.gravity = Gravity.CENTER
        label.setShadowLayer(4f, 0f, 1f, if (onLight()) 0x33FFFFFF else 0x66000000)
        val labelParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        labelParams.topMargin = dp(12)
        wrap.addView(label, labelParams)

        wrap.setOnClickListener { addSheet() }
        return wrap
    }

    private fun addSheet() {
        val sheet = Panel.sheet(host).title("Add to this page")
        sheet.row("A site", "Its address, and its name if you want one") {
            val ask = Panel.sheet(host).title("Add a site")
            ask.input("Address, for example mycima.fly", "") { typed ->
                if (typed.isNotBlank()) {
                    val list = tiles().toMutableList()
                    list.add(Tile(Urls.normalize(typed, Prefs.engine)))
                    save(list)
                    renderTiles()
                }
            }
            ask.show()
        }
        sheet.row("Downloads", "Bab's own download list") {
            addSpecial(Tile(DOWNLOADS, "Downloads"))
        }
        sheet.row("Mediora", "Your other app") {
            addSpecial(Tile(MEDIORA, "Mediora"))
        }
        sheet.row("Files", "The phone's file app") {
            addSpecial(Tile(FILES, "Files"))
        }
        sheet.row("Arrange the page", "The size and position controls") {
            if (!arranging) toggleArrange()
        }
        sheet.show()
    }

    private fun addSpecial(tile: Tile) {
        val list = tiles().toMutableList()
        if (list.any { it.url == tile.url }) return
        list.add(tile)
        save(list)
        renderTiles()
    }

    private fun editTile(index: Int) {
        val list = tiles().toMutableList()
        if (index !in list.indices) return
        val tile = list[index]
        val sheet = Panel.sheet(host).title("Edit " + titleOf(tile))
        sheet.row("Name", titleOf(tile)) {
            val ask = Panel.sheet(host).title("Name")
            ask.input("What it says under the tile", tile.name) { typed ->
                list[index] = tile.copy(name = typed.trim())
                save(list)
                renderTiles()
            }
            ask.show()
        }
        sheet.row("Address", tile.url) {
            val ask = Panel.sheet(host).title("Address")
            ask.input("Address, or app:// for an app", tile.url) { typed ->
                if (typed.isNotBlank()) {
                    list[index] = tile.copy(url = Urls.normalize(typed, Prefs.engine))
                    save(list)
                    renderTiles()
                }
            }
            ask.show()
        }
        sheet.row("Tile colour", "A colour of its own instead of the site's") {
            val pick = Panel.sheet(host).title("Tile colour")
            val colours = listOf(
                "Site colour" to null,
                "Violet" to 0xFF7E57C2.toInt(),
                "Blue" to 0xFF42A5F5.toInt(),
                "Green" to 0xFF66BB6A.toInt(),
                "Teal" to 0xFF26A69A.toInt(),
                "Coral" to 0xFFFF8A65.toInt(),
                "Pink" to 0xFFF06292.toInt(),
                "Dark" to 0xFF222222.toInt()
            )
            colours.forEach { (name, value) ->
                pick.row(name, sub = if (tile.colour == value) "Used" else null) {
                    list[index] = tile.copy(colour = value)
                    save(list)
                    renderTiles()
                }
            }
            pick.show()
        }
        sheet.row("Remove from this page", "Straight away, no asking") {
            removeTile(index)
        }
        sheet.show()
    }

    /** Three sizes, which is the same as three, four or five tiles in a row. */
    private fun resizeTiles() {
        val sheet = Panel.sheet(host).title("Tile size")
        listOf("Large" to 3, "Normal" to 4, "Small" to 5).forEach { (name, columns) ->
            sheet.row(
                name,
                sub = if (Prefs.tileColumns == columns) "Used" else "$columns in a row"
            ) {
                Prefs.tileColumns = columns
                renderTiles()
            }
        }
        sheet.show()
    }

    private fun removeTile(index: Int) {
        val list = tiles().toMutableList()
        if (index !in list.indices) return
        list.removeAt(index)
        save(list)
        selected = -1
        selection.visibility = View.GONE
        renderTiles()
    }

    private fun titleOf(tile: Tile): String {
        if (tile.name.isNotBlank()) return tile.name
        return when (tile.url) {
            DOWNLOADS -> "Downloads"
            FILES -> "Files"
            MEDIORA -> "Mediora"
            else -> Urls.host(tile.url).ifEmpty { "Site" }
        }
    }

    private fun tileColour(tile: Tile): Int = when (tile.url) {
        DOWNLOADS -> 0xFF7C4DFF.toInt()
        FILES -> 0xFF42A5F5.toInt()
        MEDIORA -> 0xFF26A69A.toInt()
        else -> 0xFF2B2B2B.toInt()
    }

    /** The site's own icon, or its first letter on a colour, the way the design asks. */
    private fun iconFor(tile: Tile): Bitmap? {
        val hostName = Urls.host(tile.url)
        if (hostName.isEmpty()) return null
        val cached = Favicons.cached(host, hostName)
        if (cached != null) return cached
        if (fetching.add(hostName)) {
            Thread {
                try {
                    Favicons.fetch(host, hostName)
                    ticker.post { renderTiles() }
                } catch (e: Throwable) {
                    // The letter stands in.
                } finally {
                    fetching.remove(hostName)
                }
            }.start()
        }
        return Favicons.letter(hostName, dp(40))
    }

    private fun open(tile: Tile) {
        val activity = host as? MainActivity ?: return
        when {
            tile.url == DOWNLOADS -> host.startActivity(
                Intent(host, DownloadsActivity::class.java)
            )
            tile.url == FILES -> {
                try {
                    host.startActivity(Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS))
                } catch (e: Throwable) {
                    activity.toastFor("No file app answered")
                }
            }
            tile.url == MEDIORA || tile.url.startsWith("app://") -> openApp(tile.url.removePrefix("app://"))
            else -> activity.openUrl(tile.url)
        }
    }

    /** His other app, found by the name it is installed under. */
    private fun openApp(name: String) {
        val activity = host as? MainActivity ?: return
        val candidates = if (name == "mediora") MEDIORA_PACKAGES else listOf(name)
        for (pkg in candidates) {
            try {
                val launch = host.packageManager.getLaunchIntentForPackage(pkg)
                if (launch != null) {
                    host.startActivity(launch)
                    return
                }
            } catch (e: Throwable) {
                // Try the next name.
            }
        }
        activity.toastFor("That app is not installed, or its name is different")
    }

    private fun showTime() {
        try {
            val now = Date()
            val cal = java.util.Calendar.getInstance()
            val theme = Prefs.clockTheme
            val stacked = ClockLook.stacked(theme)
            val size = ClockLook.textSize(Prefs.clockSize, theme)
            clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            val face = faceFor(themeFace(theme))
            clock.setFace(face)
            clock.stacked = stacked
            // Hours over minutes sit close, as one block.
            clock.setLineSpacing(0f, if (stacked) 0.8f else 1f)
            val colours = ClockLook.colours(Prefs.clockPalette, cal.get(java.util.Calendar.HOUR_OF_DAY), onLight())
            val t = ClockLook.time(cal, Prefs.clock24, Prefs.clockLeadingZero)
            val half = if (Prefs.clockAmPm) t.half else null
            val strong = textPrimary()
            val soft = textSecondary()
            val dayName = SimpleDateFormat("EEEE", Locale.getDefault()).format(now)
            val monthDay = SimpleDateFormat("MMMM d", Locale.getDefault()).format(now)
            val withHalf = { s: String -> if (half != null && stacked) "$s  ·  $half" else s }

            clock.setTextColor(strong)
            // Each look sets the clock, the day and the date its own way.
            weekday.background = null
            weekday.setPadding(0, 0, 0, 0)
            weekday.letterSpacing = 0f
            date.letterSpacing = 0f
            date.typeface = Typeface.DEFAULT
            var sideBySide = false
            when (theme) {
                "stacked" -> {
                    clock.setColours(colours)
                    clock.text = t.hours + "\n" + t.minutes
                    weekday.setFace(face)
                    weekday.setColours(colours)
                    weekday.setTextSize(TypedValue.COMPLEX_UNIT_SP, (size * 0.2f).coerceIn(14f, 30f))
                    weekday.letterSpacing = 0.28f
                    weekday.text = dayName.uppercase(Locale.getDefault())
                    date.text = withHalf(monthDay.uppercase(Locale.getDefault()))
                    date.letterSpacing = 0.16f
                    date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    date.setTextColor(soft)
                }
                "line" -> {
                    clock.setColours(colours)
                    clock.text = withSuffix(t.hours + ":" + t.minutes, half)
                    // "FRIDAY · 18 DECEMBER", the way the one-line design sets it.
                    val dm = SimpleDateFormat("d MMMM", Locale.getDefault()).format(now)
                    date.text = (dayName + "  ·  " + dm).uppercase(Locale.getDefault())
                    date.letterSpacing = 0.18f
                    date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    date.setTextColor(soft)
                }
                "playful" -> {
                    // Every digit its own colour, the colon quiet between them.
                    clock.setColours(null)
                    val text = withSuffix(t.hours + ":" + t.minutes, half)
                    val spanned = SpannableString(text)
                    var digit = 0
                    for (i in 0 until (t.hours.length + 1 + t.minutes.length)) {
                        val c = if (text[i] == ':') 0xFFB8B8C0.toInt() else ClockLook.PLAYFUL[digit++ % ClockLook.PLAYFUL.size]
                        spanned.setSpan(android.text.style.ForegroundColorSpan(c), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    clock.text = spanned
                    weekday.setFace(faceFor("playful"))
                    weekday.setColours(null)
                    weekday.setTextColor(0xFF1D1B22.toInt())
                    weekday.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    weekday.text = dayName
                    weekday.background = rounded(0xFFF9C6D6.toInt(), dpf(14f))
                    weekday.setPadding(dp(12), dp(4), dp(12), dp(4))
                    date.text = SimpleDateFormat("MMM d", Locale.getDefault()).format(now)
                    date.typeface = faceFor("playful")
                    date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    date.setTextColor(strong)
                    sideBySide = true
                }
                "split" -> {
                    // Tall heavy hours beside thin blue minutes.
                    clock.setColours(null)
                    val text = withSuffix(t.hours + " " + t.minutes, half)
                    val spanned = SpannableString(text)
                    val h = t.hours.length
                    spanned.setSpan(android.text.style.ForegroundColorSpan(strong), 0, h, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    spanned.setSpan(FaceSpan(faceFor("thin")), h, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    spanned.setSpan(android.text.style.ForegroundColorSpan(ClockLook.BLUE), h, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    clock.text = spanned
                    weekday.setFace(face)
                    weekday.setColours(null)
                    weekday.setTextColor(strong)
                    weekday.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
                    weekday.text = dayName
                    date.text = monthDay
                    date.typeface = faceFor("thin")
                    date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
                    date.setTextColor(ClockLook.BLUE)
                    sideBySide = true
                }
                "lines" -> {
                    clock.setColours(intArrayOf(0xFF8CCBFA.toInt(), 0xFF6EA8F5.toInt(), 0xFF5B8DF2.toInt()))
                    clock.text = withSuffix(t.hours + ":" + t.minutes, half)
                    weekday.setFace(faceFor("thin"))
                    weekday.setColours(null)
                    weekday.setTextColor(0xFF7FA6F2.toInt())
                    weekday.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    weekday.letterSpacing = 0.3f
                    weekday.text = dayName.uppercase(Locale.getDefault())
                    date.text = monthDay.uppercase(Locale.getDefault())
                    date.typeface = faceFor("thin")
                    date.letterSpacing = 0.3f
                    date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    date.setTextColor(soft)
                }
                "classic" -> {
                    // Dark hours, a grey colon, blue minutes, in a book face.
                    clock.setColours(null)
                    val text = withSuffix(t.hours + ":" + t.minutes, half)
                    val spanned = SpannableString(text)
                    val h = t.hours.length
                    spanned.setSpan(android.text.style.ForegroundColorSpan(strong), 0, h, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    spanned.setSpan(android.text.style.ForegroundColorSpan(0xFFA8A8B0.toInt()), h, h + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    spanned.setSpan(android.text.style.ForegroundColorSpan(ClockLook.BLUE), h + 1, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    clock.text = spanned
                    weekday.setFace(face)
                    weekday.setColours(null)
                    weekday.setTextColor(strong)
                    weekday.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                    weekday.text = dayName
                    date.text = monthDay
                    date.typeface = face
                    date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    date.setTextColor(soft)
                }
                else -> {
                    // "italic": a slanted heavy clock in blues.
                    val blues = intArrayOf(0xFF5AA9F7.toInt(), 0xFF3D7BF5.toInt(), 0xFF5B5FEF.toInt())
                    clock.setColours(blues)
                    clock.text = withSuffix(t.hours + ":" + t.minutes, half)
                    weekday.setFace(face)
                    weekday.setColours(blues)
                    weekday.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                    weekday.text = dayName
                    date.text = monthDay
                    date.typeface = faceFor("serif")
                    date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    date.setTextColor(soft)
                }
            }
            dateRow.orientation = if (sideBySide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            (date.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
                val start = if (sideBySide) dp(8) else 0
                val top = if (sideBySide) 0 else dp(2)
                if (lp.marginStart != start || lp.topMargin != top) {
                    lp.marginStart = start
                    lp.topMargin = top
                    lp.gravity = if (sideBySide) Gravity.CENTER_VERTICAL else Gravity.CENTER_HORIZONTAL
                    date.layoutParams = lp
                }
            }
        } catch (e: Throwable) {
            // A clock that stops is better than a crash.
        }
    }

    /** "4:17" with a small AM or PM after it, or just the time. */
    private fun withSuffix(time: String, half: String?): CharSequence {
        if (half == null) return time
        val spanned = SpannableString("$time $half")
        spanned.setSpan(RelativeSizeSpan(0.22f), time.length, spanned.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return spanned
    }

    /** The face a look writes its clock in; his own pick for the two that take one. */
    private fun themeFace(theme: String): String = when (theme) {
        "playful" -> "playful"
        "split" -> "tall"
        "lines" -> "lines"
        "classic" -> "classic"
        "italic" -> "italic"
        else -> Prefs.clockFace
    }

    /** Part of the clock in another face, as the two-tone looks need. */
    private class FaceSpan(private val face: Typeface) : android.text.style.MetricAffectingSpan() {
        override fun updateDrawState(paint: android.text.TextPaint) {
            paint.typeface = face
        }

        override fun updateMeasureState(paint: android.text.TextPaint) {
            paint.typeface = face
        }
    }

    private val faces = HashMap<String, Typeface>()

    /** The face by name; the bundled ones are read once. */
    private fun faceFor(name: String): Typeface = faces.getOrPut(name) {
        try {
            when (name) {
                "wide" -> androidx.core.content.res.ResourcesCompat.getFont(host, R.font.clock_wide)
                "round" -> androidx.core.content.res.ResourcesCompat.getFont(host, R.font.clock_round)
                "heavy" -> androidx.core.content.res.ResourcesCompat.getFont(host, R.font.clock_heavy)
                "playful" -> androidx.core.content.res.ResourcesCompat.getFont(host, R.font.clock_playful)
                "tall" -> androidx.core.content.res.ResourcesCompat.getFont(host, R.font.clock_tall)
                "lines" -> androidx.core.content.res.ResourcesCompat.getFont(host, R.font.clock_lines)
                "classic" -> androidx.core.content.res.ResourcesCompat.getFont(host, R.font.clock_classic)
                "italic" -> androidx.core.content.res.ResourcesCompat.getFont(host, R.font.clock_italic)
                "thin" -> Typeface.create("sans-serif-thin", Typeface.NORMAL)
                "mono" -> Typeface.create("monospace", Typeface.BOLD)
                "serif" -> Typeface.create("serif", Typeface.BOLD)
                else -> Typeface.create("sans-serif-medium", Typeface.BOLD)
            } ?: Typeface.DEFAULT_BOLD
        } catch (e: Throwable) {
            Typeface.DEFAULT_BOLD
        }
    }

    private fun sizeIndex(size: Int): Int {
        var best = 0
        for (i in SIZES.indices) if (SIZES[i] <= size) best = i
        return best
    }

    fun view(): View = root

    fun start() {
        refresh()
        ticker.removeCallbacks(everySecond)
        ticker.post(everySecond)
    }

    fun stop() {
        ticker.removeCallbacks(everySecond)
    }

    /**
     * The clock, drawn as a gradient across its own width rather than in one
     * colour. The shader is rebuilt whenever the text or the width changes,
     * because a gradient measured against the wrong width runs off the end.
     */
    private class GradientClock(context: android.content.Context) : TextView(context) {
        private var current: Typeface? = null
        private var measured = 0f
        /** Null: no gradient, so the colours set on parts of the text show. */
        private var colours: IntArray? = CLOCK_COLOURS
        /** Hours over minutes: the colours run down the block, not along a line. */
        var stacked = false
            set(value) {
                if (field != value) {
                    field = value
                    measured = 0f
                    invalidate()
                }
            }

        /** The widest line, with any part in another face measured in it. */
        private fun widest(): Float {
            val all: CharSequence = text ?: return 0f
            var best = 0f
            var from = 0
            while (from <= all.length) {
                var to = all.indexOf('\n', from)
                if (to < 0) to = all.length
                best = maxOf(best, android.text.Layout.getDesiredWidth(all, from, to, paint))
                from = to + 1
            }
            return best
        }

        fun setColours(next: IntArray?) {
            if (next === colours || (next != null && colours != null && next.contentEquals(colours))) return
            colours = next
            measured = 0f
            invalidate()
        }

        fun setFace(typeface: Typeface) {
            if (current === typeface) return
            current = typeface
            this.typeface = typeface
            invalidate()
        }

        /**
         * A clock too wide for the page is made smaller until it fits, so the
         * top of the slider is a clock that fills the width rather than one that
         * runs off it and drags the page sideways.
         */
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val available = MeasureSpec.getSize(widthMeasureSpec) -
                paddingLeft - paddingRight
            if (available > 0) {
                var size = textSize
                var guard = 0
                while (guard < 40) {
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
                    val width = widest()
                    if (width <= available || size <= 12f) break
                    size = size * (available / width) * 0.98f
                    guard++
                }
                setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }

        override fun onDraw(canvas: Canvas) {
            val brush = getPaint()
            val width = widest()
            val key = width + height * 10000f
            val palette = colours
            if (palette == null) {
                brush.shader = null
                measured = 0f
            } else if (width > 0f && key != measured) {
                measured = key
                brush.shader = if (stacked) {
                    // Light at the top left to deep at the bottom right, across
                    // the whole block of hours and minutes.
                    LinearGradient(
                        0f, 0f, width * 0.35f, height.toFloat(),
                        palette, floatArrayOf(0f, 0.5f, 1f),
                        Shader.TileMode.CLAMP
                    )
                } else {
                    LinearGradient(
                        0f, 0f, width, width * 0.30f,
                        palette, floatArrayOf(0f, 0.5f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
            }
            brush.alpha = 255
            super.onDraw(canvas)
        }
    }
}
