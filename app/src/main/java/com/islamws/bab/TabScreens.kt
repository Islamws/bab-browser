package com.islamws.bab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat

/**
 * The looks the tabs screen comes in: the cards it always had, a grid, a stack,
 * a list by site, glass and a carousel. The rules are plain functions; [Builder]
 * turns the open tabs into the views of the chosen look.
 */
object TabScreens {

    const val CLASSIC = 0
    const val GRID = 1
    const val STACK = 2
    const val LIST = 3
    const val GLASS = 4
    const val CAROUSEL = 5

    val names = listOf("Classic", "Grid", "Stack", "List", "Glass", "Carousel")

    val descriptions = listOf(
        "Big cards one under the other",
        "Two cards side by side, with the page and its name",
        "Cards stacked at an angle on a dark screen",
        "Rows by site, with a search for your tabs",
        "Clear cards on a dark violet screen",
        "One big card at a time, swipe sideways"
    )

    fun clamp(look: Int): Int = if (look in names.indices) look else CLASSIC

    fun name(look: Int): String = names[clamp(look)]

    /** The looks drawn on their own dark screen, whatever the theme. */
    fun dark(look: Int): Boolean = clamp(look) == STACK || clamp(look) == GLASS

    /** Two to a row for the grids, the odd one alone at the end. */
    fun <T> rows(items: List<T>): List<List<T>> = items.chunked(2)

    /**
     * The list's groups: a site with two tabs or more is a group of its own, in
     * the order its first tab appears; every other tab goes under "Other". With
     * no site shared there are no headings at all.
     */
    fun groups(hosts: List<String>): List<Pair<String, List<Int>>> {
        val count = HashMap<String, Int>()
        hosts.forEach { if (it.isNotEmpty()) count[it] = (count[it] ?: 0) + 1 }
        val shared = hosts.filter { it.isNotEmpty() && (count[it] ?: 0) >= 2 }.distinct()
        if (shared.isEmpty()) return listOf("" to hosts.indices.toList())
        val out = ArrayList<Pair<String, List<Int>>>()
        shared.forEach { host -> out.add(host to hosts.indices.filter { hosts[it] == host }) }
        val rest = hosts.indices.filter { hosts[it] !in shared }
        if (rest.isNotEmpty()) out.add("Other" to rest)
        return out
    }

    /** Whether a tab answers what he typed in the list's search. */
    fun matches(filter: String, vararg fields: String): Boolean {
        val f = filter.trim().lowercase()
        if (f.isEmpty()) return true
        return fields.any { it.lowercase().contains(f) }
    }

    /** One tab, as every look needs it. */
    class Info(
        val id: Int,
        val label: String,
        val sub: String,
        val host: String,
        val icon: Bitmap?,
        val preview: Bitmap?,
        val current: Boolean,
        val pinned: Boolean
    )

    /**
     * Builds the chosen look into [box]. [decorate] gives the activity a card to
     * add its own sideways swipe to; [open], [close] and [newTab] are the actions.
     */
    class Builder(
        private val context: Context,
        private val open: (Int) -> Unit,
        private val close: (Int) -> Unit,
        private val decorate: (View, Int) -> Unit
    ) {
        private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()
        private fun dpf(v: Float): Float = v * context.resources.displayMetrics.density
        private fun colour(id: Int): Int = ContextCompat.getColor(context, id)
        private val accent get() = colour(R.color.accent)

        private fun rounded(fill: Int, radius: Float, stroke: Int = 0, strokeColour: Int = 0): GradientDrawable =
            GradientDrawable().apply {
                setColor(fill)
                cornerRadius = radius
                if (stroke > 0) setStroke(stroke, strokeColour)
            }

        fun build(look: Int, tabs: List<Info>, box: LinearLayout, filter: String = "") {
            box.removeAllViews()
            when (clamp(look)) {
                GRID -> grid(tabs, box, glass = false)
                GLASS -> grid(tabs, box, glass = true)
                STACK -> stack(tabs, box)
                LIST -> list(tabs, box, filter)
                CAROUSEL -> carousel(tabs, box)
            }
        }

        /** The page as he left it, or the site's letter where there is no picture yet. */
        private fun shot(tab: Info, height: Int, radius: Float, dark: Boolean): View {
            val frame = FrameLayout(context)
            frame.background = rounded(if (dark) 0xFF262A36.toInt() else colour(R.color.surface), radius)
            frame.clipToOutline = true
            if (tab.preview != null) {
                val picture = TopCrop(context)
                picture.setImageBitmap(tab.preview)
                frame.addView(picture, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            } else {
                val letter = TextView(context)
                letter.text = (tab.label.firstOrNull() ?: '?').uppercaseChar().toString()
                letter.setTextColor(if (dark) 0xFFB9A8FF.toInt() else accent)
                letter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 40f)
                letter.typeface = Typeface.DEFAULT_BOLD
                letter.gravity = Gravity.CENTER
                frame.addView(letter, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
            frame.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height)
            return frame
        }

        private fun favicon(tab: Info, size: Int): ImageView {
            val view = ImageView(context)
            if (tab.icon != null) view.setImageBitmap(tab.icon) else view.setImageResource(R.drawable.ic_globe)
            view.background = rounded(Color.TRANSPARENT, dpf(size / 4f))
            view.clipToOutline = true
            view.layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
            return view
        }

        private fun closeButton(tab: Info, dark: Boolean, onPicture: Boolean = false): TextView {
            val x = TextView(context)
            x.text = "✕"
            x.gravity = Gravity.CENTER
            x.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            x.setTextColor(if (dark || onPicture) Color.WHITE else colour(R.color.text_secondary))
            x.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (onPicture) 0xAA000000.toInt() else if (dark) 0x33FFFFFF else 0x14000000)
            }
            x.contentDescription = "Close tab"
            x.setOnClickListener { close(tab.id) }
            return x
        }

        private fun title(text: String, colour: Int, size: Float, bold: Boolean = true): TextView {
            val t = TextView(context)
            t.text = text
            t.setTextColor(colour)
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            if (bold) t.typeface = Typeface.DEFAULT_BOLD
            t.maxLines = 1
            t.ellipsize = android.text.TextUtils.TruncateAt.END
            t.textDirection = View.TEXT_DIRECTION_FIRST_STRONG
            return t
        }

        private fun opens(view: View, tab: Info) {
            view.isClickable = true
            view.setOnClickListener {
                view.animate().scaleX(1.04f).scaleY(1.04f).alpha(0f).setDuration(Motion.ms(140))
                    .withEndAction { open(tab.id) }.start()
            }
        }

        // ---- Grid and Glass ----------------------------------------------------

        private fun grid(tabs: List<Info>, box: LinearLayout, glass: Boolean) {
            for (pair in rows(tabs)) {
                val row = LinearLayout(context)
                row.orientation = LinearLayout.HORIZONTAL
                for ((i, tab) in pair.withIndex()) {
                    val card = if (glass) glassCard(tab) else gridCard(tab)
                    row.addView(card, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (i == 0) marginEnd = dp(6) else marginStart = dp(6)
                    })
                }
                if (pair.size == 1) row.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = dp(6) })
                box.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(12)
                })
            }
        }

        private fun gridCard(tab: Info): View {
            val card = LinearLayout(context)
            card.orientation = LinearLayout.VERTICAL
            card.background = if (tab.current) rounded(colour(R.color.surface), dpf(18f), dp(3), accent)
            else rounded(colour(R.color.surface), dpf(18f))
            card.clipToOutline = true
            card.elevation = dpf(2f)
            card.setPadding(if (tab.current) dp(3) else 0, if (tab.current) dp(3) else 0, if (tab.current) dp(3) else 0, if (tab.current) dp(3) else 0)
            val head = LinearLayout(context)
            head.gravity = Gravity.CENTER_VERTICAL
            head.setPadding(dp(8), dp(8), dp(6), dp(7))
            head.addView(favicon(tab, 20))
            head.addView(title(tab.label, colour(R.color.text_primary), 12f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(7); marginEnd = dp(4) })
            head.addView(closeButton(tab, false), LinearLayout.LayoutParams(dp(22), dp(22)))
            card.addView(head)
            card.addView(shot(tab, dp(170), 0f, false))
            opens(card, tab)
            decorate(card, tab.id)
            return card
        }

        private fun glassCard(tab: Info): View {
            val card = FrameLayout(context)
            val inner = LinearLayout(context)
            inner.orientation = LinearLayout.VERTICAL
            inner.setPadding(dp(6), dp(6), dp(6), 0)
            inner.addView(shot(tab, dp(150), dpf(18f), true))
            val foot = LinearLayout(context)
            foot.gravity = Gravity.CENTER_VERTICAL
            foot.setPadding(dp(4), dp(9), dp(4), dp(10))
            foot.addView(favicon(tab, 20))
            foot.addView(title(tab.label, Color.WHITE, 12f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(7) })
            inner.addView(foot)
            card.addView(inner)
            card.addView(closeButton(tab, true, onPicture = true), FrameLayout.LayoutParams(dp(24), dp(24), Gravity.TOP or Gravity.END).apply {
                topMargin = dp(12); marginEnd = dp(12)
            })
            card.background = rounded(0x14FFFFFF, dpf(24f), dp(1), if (tab.current) 0xFFA78BFA.toInt() else 0x26FFFFFF)
            if (tab.current) {
                card.background = rounded(0x22A78BFA, dpf(24f), dp(2), 0xFFA78BFA.toInt())
            }
            card.clipToOutline = true
            opens(card, tab)
            decorate(card, tab.id)
            return card
        }

        // ---- Stack -------------------------------------------------------------

        private fun stack(tabs: List<Info>, box: LinearLayout) {
            val cardHeight = dp(300)
            val step = dp(112)
            tabs.forEachIndexed { index, tab ->
                val card = LinearLayout(context)
                card.orientation = LinearLayout.VERTICAL
                card.background = rounded(0xFF22263A.toInt(), dpf(22f), if (tab.current) dp(2) else 0, 0xFF8A90FF.toInt())
                card.clipToOutline = true
                card.elevation = dpf(4f + index)
                val head = LinearLayout(context)
                head.gravity = Gravity.CENTER_VERTICAL
                head.setPadding(dp(14), dp(12), dp(10), dp(12))
                head.addView(favicon(tab, 22))
                val texts = LinearLayout(context)
                texts.orientation = LinearLayout.VERTICAL
                texts.addView(title(tab.label, Color.WHITE, 14f))
                texts.addView(title(tab.host.ifEmpty { "Bab" }, 0xFF9AA0C0.toInt(), 11f, bold = false))
                head.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(9) })
                head.addView(closeButton(tab, true), LinearLayout.LayoutParams(dp(26), dp(26)))
                card.addView(head)
                card.addView(shot(tab, 0, 0f, true), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
                // Each card leans back a little less than the one behind it.
                card.pivotY = 0f
                card.rotationX = (-10f + index * 1.5f).coerceAtMost(0f)
                card.cameraDistance = dpf(3000f)
                val last = index == tabs.size - 1
                box.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, cardHeight).apply {
                    if (index > 0) topMargin = step - cardHeight
                    if (last) bottomMargin = dp(12)
                })
                opens(card, tab)
                decorate(card, tab.id)
            }
        }

        // ---- List --------------------------------------------------------------

        private fun list(tabs: List<Info>, box: LinearLayout, filter: String) {
            val shown = tabs.filter { matches(filter, it.label, it.sub, it.host) }
            if (shown.isEmpty()) {
                val none = title(if (filter.isBlank()) "No tabs" else "No tab matches \"" + filter.trim() + "\"", colour(R.color.text_secondary), 13f, bold = false)
                none.setPadding(dp(8), dp(24), dp(8), dp(24))
                none.gravity = Gravity.CENTER
                box.addView(none, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                return
            }
            for ((heading, members) in groups(shown.map { it.host })) {
                if (heading.isNotEmpty()) {
                    val h = title(heading.uppercase() + " · " + members.size, colour(R.color.text_secondary), 11f)
                    h.letterSpacing = 0.06f
                    h.setPadding(dp(8), dp(12), dp(8), dp(6))
                    box.addView(h)
                }
                members.forEach { box.addView(listRow(shown[it])) }
            }
        }

        private fun listRow(tab: Info): View {
            val row = LinearLayout(context)
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(10), dp(9), dp(6), dp(9))
            row.background = if (tab.current) rounded(0x1F5B3FD1, dpf(14f)) else rounded(Color.TRANSPARENT, dpf(14f))
            val icon = favicon(tab, 32)
            icon.setPadding(dp(4), dp(4), dp(4), dp(4))
            icon.background = rounded(0x14000000, dpf(10f))
            row.addView(icon)
            val texts = LinearLayout(context)
            texts.orientation = LinearLayout.VERTICAL
            texts.addView(title(tab.label, colour(R.color.text_primary), 15f))
            val sub = title(tab.host.ifEmpty { "New tab" } + if (tab.pinned) "  ·  pinned" else "", colour(R.color.text_secondary), 12f, bold = false)
            texts.addView(sub)
            row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12); marginEnd = dp(8) })
            val mini = shot(tab, dp(46), dpf(10f), false)
            row.addView(mini, LinearLayout.LayoutParams(dp(62), dp(46)))
            row.addView(closeButton(tab, false), LinearLayout.LayoutParams(dp(28), dp(28)).apply { marginStart = dp(8) })
            row.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(2) }
            opens(row, tab)
            decorate(row, tab.id)
            return row
        }

        // ---- Carousel ----------------------------------------------------------

        private fun carousel(tabs: List<Info>, box: LinearLayout) {
            val metrics = context.resources.displayMetrics
            val cardWidth = (metrics.widthPixels * 0.72f).toInt()
            val cardHeight = (metrics.heightPixels * 0.56f).toInt()
            val gap = dp(14)
            val side = (metrics.widthPixels - dp(28) - cardWidth) / 2
            val scroller = object : HorizontalScrollView(context) {
                // The card nearest the middle settles in the middle when he lets go.
                override fun onTouchEvent(ev: MotionEvent): Boolean {
                    val handled = super.onTouchEvent(ev)
                    if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                        post { snap(this, cardWidth + gap) }
                    }
                    return handled
                }

                override fun fling(velocityX: Int) {
                    val pageSize = cardWidth + gap
                    val page = (scrollX + pageSize / 2) / pageSize + when {
                        velocityX > 600 -> 1
                        velocityX < -600 -> -1
                        else -> 0
                    }
                    smoothScrollTo(page.coerceAtLeast(0) * pageSize, 0)
                }
            }
            scroller.isHorizontalScrollBarEnabled = false
            scroller.overScrollMode = View.OVER_SCROLL_NEVER
            val strip = LinearLayout(context)
            strip.setPadding(side, dp(12), side, dp(12))
            var currentAt = 0
            tabs.forEachIndexed { index, tab ->
                if (tab.current) currentAt = index
                strip.addView(bigCard(tab, cardHeight), LinearLayout.LayoutParams(cardWidth, cardHeight).apply {
                    if (index > 0) marginStart = gap
                })
            }
            scroller.addView(strip)
            val hint = title("Swipe sideways · push a card up to close it", colour(R.color.text_secondary), 12f, bold = false)
            hint.gravity = Gravity.CENTER
            hint.setPadding(0, dp(6), 0, dp(10))
            box.addView(hint, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            box.addView(scroller, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, cardHeight + dp(24)))
            scroller.post { scroller.scrollTo(currentAt * (cardWidth + gap), 0) }
        }

        private fun snap(scroller: HorizontalScrollView, pageSize: Int) {
            val page = (scroller.scrollX + pageSize / 2) / pageSize
            scroller.smoothScrollTo(page * pageSize, 0)
        }

        private fun bigCard(tab: Info, height: Int): View {
            val card = LinearLayout(context)
            card.orientation = LinearLayout.VERTICAL
            card.background = rounded(colour(R.color.surface), dpf(28f), if (tab.current) dp(3) else 0, accent)
            card.clipToOutline = true
            card.elevation = dpf(8f)
            val head = LinearLayout(context)
            head.gravity = Gravity.CENTER_VERTICAL
            head.setPadding(dp(14), dp(14), dp(10), dp(12))
            head.addView(favicon(tab, 24))
            val texts = LinearLayout(context)
            texts.orientation = LinearLayout.VERTICAL
            texts.addView(title(tab.label, colour(R.color.text_primary), 14f))
            texts.addView(title(tab.host.ifEmpty { "Bab" }, colour(R.color.text_secondary), 11f, bold = false))
            head.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(9) })
            head.addView(closeButton(tab, false), LinearLayout.LayoutParams(dp(26), dp(26)))
            card.addView(head)
            card.addView(shot(tab, 0, 0f, false), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            card.isClickable = true
            card.setOnClickListener { open(tab.id) }
            // A push upwards throws the card away; sideways still belongs to the carousel.
            var downX = 0f
            var downY = 0f
            var lifting = false
            card.setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = e.rawX; downY = e.rawY; lifting = false
                        false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dy = e.rawY - downY
                        val dx = e.rawX - downX
                        if (!lifting && dy < -dp(16) && kotlin.math.abs(dy) > kotlin.math.abs(dx) * 1.5f) {
                            lifting = true
                            v.parent?.requestDisallowInterceptTouchEvent(true)
                        }
                        if (lifting) {
                            v.translationY = dy.coerceAtMost(0f)
                            v.alpha = 1f + dy.coerceAtMost(0f) / (height * 1.2f)
                            true
                        } else false
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (lifting) {
                            lifting = false
                            if (v.translationY < -height * 0.25f && e.actionMasked == MotionEvent.ACTION_UP) {
                                v.animate().translationY(-height.toFloat()).alpha(0f).setDuration(Motion.ms(160))
                                    .withEndAction { close(tab.id) }.start()
                            } else {
                                v.animate().translationY(0f).alpha(1f).setDuration(Motion.ms(140)).start()
                            }
                            true
                        } else false
                    }
                    else -> false
                }
            }
            return card
        }
    }

    /** A page picture filling its card from the top, where the page starts. */
    private class TopCrop(context: Context) : ImageView(context) {
        init {
            scaleType = ScaleType.MATRIX
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            fit()
        }

        override fun setImageBitmap(bm: Bitmap?) {
            super.setImageBitmap(bm)
            fit()
        }

        private fun fit() {
            val picture = drawable ?: return
            val pw = picture.intrinsicWidth
            val ph = picture.intrinsicHeight
            if (pw <= 0 || ph <= 0 || width <= 0 || height <= 0) return
            val scale = maxOf(width.toFloat() / pw, height.toFloat() / ph)
            val m = android.graphics.Matrix()
            m.setScale(scale, scale)
            m.postTranslate((width - pw * scale) / 2f, 0f)
            imageMatrix = m
        }
    }
}
