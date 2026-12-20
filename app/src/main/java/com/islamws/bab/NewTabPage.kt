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
        private val MEDIORA_PACKAGES = listOf(
            // What the app's own project config generates, so it comes first.
            "com.islamws.all_in_one",
            "com.islamws.mediora",
            "com.islamws.mymediaapp",
            "com.islamws.my_media_app",
            "com.example.my_media_app",
            "com.islamws.allinone"
        )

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
        clock.setOnClickListener { toggleArrange() }
        column.addView(clock, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        date.letterSpacing = 0.18f
        date.gravity = Gravity.CENTER
        date.setPadding(0, dp(50), 0, 0)
        column.addView(date)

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
            Prefs.clockStyle = (Prefs.clockStyle + 1) % 4
            clock.setFace(faceFor(Prefs.clockStyle))
            showTime()
        }
        arrange.addView(face)

        // The clock's colours: the sky at this hour, or the sunset it always had.
        val sky = TextView(host)
        sky.text = if (Prefs.clockSky) "Sky" else "Sunset"
        sky.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        sky.setTextColor(textPrimary())
        sky.gravity = Gravity.CENTER
        sky.setPadding(dp(8), 0, dp(8), 0)
        sky.contentDescription = "Clock colours"
        sky.setOnClickListener {
            Prefs.clockSky = !Prefs.clockSky
            sky.text = if (Prefs.clockSky) "Sky" else "Sunset"
            showTime()
        }
        arrange.addView(sky)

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
            date.setTextColor(textSecondary())
            date.background = scrimForText()
            date.setPadding(dp(12), dp(4), dp(12), dp(4))
            hint.background = scrimForText()
            hint.setPadding(dp(12), dp(4), dp(12), dp(4))
            hint.setTextColor(textSecondary())
            applyClockOffset()
            clock.visibility = if (Prefs.showClock) View.VISIBLE else View.GONE
            date.visibility = clock.visibility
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
            clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, Prefs.clockSize.toFloat())
            clock.setFace(faceFor(Prefs.clockStyle))
            val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            clock.setColours(if (Prefs.clockSky) SkyClock.colours(hour) else CLOCK_COLOURS)
            val pattern = if (Prefs.clock24) "HH:mm" else "h:mm"
            val time = SimpleDateFormat(pattern, Locale.getDefault()).format(now)
            if (Prefs.clock24) {
                clock.text = time
            } else {
                val suffix = " " + SimpleDateFormat("a", Locale.getDefault()).format(now)
                val spanned = SpannableString(time + suffix)
                spanned.setSpan(
                    RelativeSizeSpan(0.22f),
                    time.length,
                    spanned.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                clock.text = spanned
            }
            // "FRIDAY · 18 DECEMBER", the way the design sets it.
            val day = SimpleDateFormat("EEEE", Locale.getDefault()).format(now)
            val dayOfMonth = SimpleDateFormat("d MMMM", Locale.getDefault()).format(now)
            date.text = (day + "  ·  " + dayOfMonth).uppercase(Locale.getDefault())
        } catch (e: Throwable) {
            // A clock that stops is better than a crash.
        }
    }

    private fun faceFor(style: Int): Typeface = when (style) {
        1 -> Typeface.create("sans-serif-thin", Typeface.NORMAL)
        2 -> Typeface.create("monospace", Typeface.BOLD)
        3 -> Typeface.create("serif", Typeface.BOLD)
        else -> Typeface.create("sans-serif-medium", Typeface.BOLD)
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
        private var colours: IntArray = CLOCK_COLOURS

        fun setColours(next: IntArray) {
            if (next.contentEquals(colours)) return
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
                    val width = paint.measureText(text.toString())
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
            val width = brush.measureText(text.toString())
            if (width > 0f && width != measured) {
                measured = width
                brush.shader = LinearGradient(
                    0f, 0f, width, width * 0.30f,
                    colours, floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            brush.alpha = 255
            super.onDraw(canvas)
        }
    }
}
