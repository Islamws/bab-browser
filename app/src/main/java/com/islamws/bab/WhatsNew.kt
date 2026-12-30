package com.islamws.bab

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * "What's new": shown once after Bab is updated to a version that added
 * something, and any time from Settings › About. A sheet of its own: a
 * summary card, the new things with coloured icons in one rounded group,
 * the earlier ones folded away, and one wide button to carry on.
 */
object WhatsNew {

    /** Raised with each release that has something to tell. */
    const val VERSION = 2

    class Item(val icon: Int, val title: String, val text: String, val from: Int, val to: Int)

    const val HEADLINE = "Downloads, PDFs and sharing"
    const val SUMMARY = "This update lets you choose text in PDFs, download from the share menu without opening Bab, " +
        "take only part of a stream, grab the files of a whole site, and resume downloads more safely."

    val fresh = listOf(
        Item(R.drawable.ic_pdf, "Select text in PDFs",
            "On Android 15 or newer, hold a word and drag, then Copy, Select the whole page or Share.", 0xFFB05CE8.toInt(), 0xFF6D5BF0.toInt()),
        Item(R.drawable.ic_download, "Download with Bab",
            "Share a link to \"Download with Bab\": a small window over the app you're in, with the size and one tap to download.", 0xFFE0569B.toInt(), 0xFF8E5BEF.toInt()),
        Item(R.drawable.ic_play, "Part of a stream",
            "Downloads › a stream's menu › Download a part only: type the start and the end.", 0xFFFF8A5B.toInt(), 0xFFE0569B.toInt()),
        Item(R.drawable.ic_globe, "Grab files from a site",
            "Walks a site's pages and lists its pictures, videos and documents to tick and download. Settings › Downloads.", 0xFF3FB6E8.toInt(), 0xFF5B6CF0.toInt()),
        Item(R.drawable.ic_shield, "Safer downloads",
            "Resuming checks the file did not change, progress is saved only once it is on the disk, and free space is checked first.", 0xFF34C38F.toInt(), 0xFF2E9BD6.toInt()),
        Item(R.drawable.ic_link, "Change the download link",
            "A stopped download can take a new link and carry on from where it stopped.", 0xFF5B8DEF.toInt(), 0xFF8E5BEF.toInt()),
        Item(R.drawable.ic_file, "Real file endings",
            "Files like .md, .yml or .apk keep their own ending instead of gaining .txt or .zip.", 0xFFF2A93B.toInt(), 0xFFE0569B.toInt()),
        Item(R.drawable.ic_desktop, "Desktop mode through links",
            "If you want: links from a computer page stay as on a computer. Settings › Browsing.", 0xFFE86F5C.toInt(), 0xFFB05CE8.toInt())
    )

    val earlier = listOf(
        "Spaces" to "Keep tabs in groups like Work or Films, each with its colour. A space can have its own sign-ins. Tabs screen › + Space.",
        "Add to Home screen" to "Any site as an app: its own icon, its own window in Recents, no address bar. Panel › Add to Home.",
        "Save offline" to "Keep a page, pictures and all, to read with no connection. Panel › Save offline, then Offline pages.",
        "Full-page screenshot" to "The whole page, top to bottom, in one picture in Downloads/Bab/Screenshots.",
        "Listen" to "Bab reads the page out loud, Arabic or English, and carries on while you do something else.",
        "Voice search" to "The microphone in the address bar.",
        "Fingerprint lock" to "For private tabs and saved passwords. Settings › Privacy.",
        "Clear when Bab closes" to "Cookies, site data, cache and history, except the sites you keep. Off unless you turn it on.",
        "Site permissions" to "Which site has your camera, microphone or location, and take it back. Settings › Privacy.",
        "Text size for one site" to "Panel › Text here. Every other site keeps the usual size.",
        "Already-open tabs" to "Typing a page that is open in another tab takes you to it.",
        "PDF reader" to "Go to a page by its number, and search the words (Android 15 and later).",
        "Markdown files" to ".md files open formatted, in Bab's colours.",
        "Gesture guide" to "A short tour of the bar at the bottom. Settings › About plays it again."
    )

    /** Due when this phone has not seen this version's list yet. */
    fun due(): Boolean = Prefs.whatsNewSeen < VERSION

    fun show(activity: Activity, then: () -> Unit = {}) {
        Prefs.whatsNewSeen = VERSION
        Sheet(activity, then).show()
    }

    private class Sheet(private val a: Activity, private val then: () -> Unit) {

        private val dialog = Dialog(a)
        private val primary = a.getColor(R.color.text_primary)
        private val secondary = a.getColor(R.color.text_secondary)
        private val night = (a.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

        fun show() {
            val sheet = LinearLayout(a)
            sheet.orientation = LinearLayout.VERTICAL
            sheet.background = GradientDrawable().apply {
                setColor(a.getColor(R.color.panel_solid))
                cornerRadii = floatArrayOf(dp(28f), dp(28f), dp(28f), dp(28f), 0f, 0f, 0f, 0f)
            }

            // The handle.
            val handle = View(a)
            handle.background = round(if (night) 0x40FFFFFF else 0x33000000, dp(3f))
            sheet.addView(handle, LinearLayout.LayoutParams(dp(40), dp(5)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(10)
                bottomMargin = dp(6)
            })

            val body = LinearLayout(a)
            body.orientation = LinearLayout.VERTICAL
            body.setPadding(dp(18), dp(6), dp(18), dp(8))
            val scroll = ScrollView(a)
            scroll.isVerticalScrollBarEnabled = false
            scroll.addView(body)
            sheet.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

            body.addView(text("What's new", 28f, primary, Typeface.create("sans-serif-black", Typeface.NORMAL)).apply {
                setPadding(dp(4), dp(4), dp(4), 0)
            })
            body.addView(text("Bab " + BuildConfig.VERSION_NAME + "  ·  " + Lang.t("what changed lately"), 14f, secondary).apply {
                setPadding(dp(4), dp(2), dp(4), dp(14))
            })
            body.addView(summaryCard())

            body.addView(sectionLabel("New", fresh.size))
            body.addView(group(fresh.map { row(it) }))

            // The earlier list, folded until asked for.
            val older = group(earlier.map { (title, sub) -> plainRow(title, sub) })
            older.visibility = View.GONE
            val toggle = linkRow(R.drawable.ic_more, "Earlier changes", earlier.size.toString() + " " + Lang.t("more")) {}
            toggle.setOnClickListener {
                val open = older.visibility != View.VISIBLE
                older.visibility = if (open) View.VISIBLE else View.GONE
                if (open) older.post { scroll.smoothScrollTo(0, older.top - dp(60)) }
            }
            body.addView(toggle)
            body.addView(older)

            body.addView(linkRow(R.drawable.ic_play, "Take the gesture guide", "A minute on the bar at the bottom") {
                dialog.dismiss()
                Prefs.tourSeen = 0
                then()
            })
            body.addView(linkRow(R.drawable.ic_external, "Every change", "The full list, on GitHub") {
                try {
                    a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(CHANGES)).setClass(a, MainActivity::class.java))
                } catch (e: Throwable) {
                    // Nowhere to open it.
                }
                dialog.dismiss()
            })

            // The one button.
            val go = text("Let's go", 16f, if (night) Color.BLACK else Color.WHITE, Typeface.DEFAULT_BOLD)
            go.gravity = Gravity.CENTER
            go.background = round(if (night) 0xFFF2F2F4.toInt() else 0xFF2B2A30.toInt(), dp(30f))
            go.setOnClickListener { dialog.dismiss() }
            val goWrap = FrameLayout(a)
            goWrap.setPadding(dp(16), dp(10), dp(16), dp(16))
            goWrap.addView(go, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(58)))
            sheet.addView(goWrap)
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(goWrap) { v, insets ->
                val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars()).bottom
                v.setPadding(dp(16), dp(10), dp(16), dp(16) + bars)
                insets
            }

            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
            dialog.setContentView(sheet)
            dialog.window?.let { w ->
                w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, (a.resources.displayMetrics.heightPixels * 0.88f).toInt())
                w.setGravity(Gravity.BOTTOM)
                w.setDimAmount(0.45f)
                if (android.os.Build.VERSION.SDK_INT >= 31) {
                    w.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    w.attributes = w.attributes.apply { blurBehindRadius = dp(18) }
                }
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(w, false)
            }
            dialog.setCanceledOnTouchOutside(true)
            dialog.show()
            Lang.watch(dialog.window?.decorView)

            // Up from the bottom, settling like the tabs screen.
            sheet.translationY = a.resources.displayMetrics.heightPixels.toFloat()
            sheet.animate().translationY(0f).setDuration(Motion.ms(420L))
                .setInterpolator(PillWarp.Spring(0.82f, 12f)).start()
        }

        private fun summaryCard(): View {
            val card = LinearLayout(a)
            card.orientation = LinearLayout.VERTICAL
            card.setPadding(dp(16), dp(14), dp(16), dp(16))
            card.background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                if (night) intArrayOf(0x40B05CE8, 0x305B6CF0) else intArrayOf(0x26E0569B, 0x1F5B6CF0)
            ).apply {
                cornerRadius = dp(20f)
                setStroke(dp(1), if (night) 0x40B05CE8 else 0x33B05CE8)
            }
            val top = LinearLayout(a)
            top.gravity = Gravity.CENTER_VERTICAL
            val chip = text(BuildConfig.VERSION_NAME, 13f, Color.WHITE, Typeface.DEFAULT_BOLD)
            chip.setPadding(dp(10), dp(3), dp(10), dp(4))
            chip.background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xFFB05CE8.toInt(), 0xFF6D5BF0.toInt())
            ).apply { cornerRadius = dp(12f) }
            top.addView(chip)
            top.addView(text(HEADLINE, 14f, primary).apply { setPadding(dp(12), 0, 0, 0) })
            card.addView(top)
            card.addView(text(SUMMARY, 15f, primary).apply {
                setPadding(0, dp(10), 0, 0)
                setLineSpacing(0f, 1.2f)
            })
            card.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(18) }
            return card
        }

        private fun sectionLabel(label: String, count: Int): View {
            val line = LinearLayout(a)
            line.gravity = Gravity.CENTER_VERTICAL
            line.setPadding(dp(6), dp(4), dp(6), dp(8))
            val name = text(Lang.t(label).uppercase(), 12f, secondary, Typeface.DEFAULT_BOLD)
            name.letterSpacing = 0.12f
            line.addView(name, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            line.addView(text(count.toString(), 12f, secondary, Typeface.DEFAULT_BOLD))
            return line
        }

        private fun group(rows: List<View>): LinearLayout {
            val box = LinearLayout(a)
            box.orientation = LinearLayout.VERTICAL
            box.setPadding(0, dp(6), 0, dp(6))
            box.background = round(a.getColor(R.color.quick_tile), dp(22f))
            rows.forEachIndexed { i, row ->
                if (i > 0) {
                    val line = View(a)
                    line.setBackgroundColor(if (night) 0x1FFFFFFF else 0x1A000000)
                    box.addView(line, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
                        leftMargin = dp(76)
                        rightMargin = dp(16)
                    })
                }
                box.addView(row)
            }
            box.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(14) }
            return box
        }

        private fun row(item: Item): View {
            val line = LinearLayout(a)
            line.setPadding(dp(14), dp(12), dp(16), dp(12))
            val icon = ImageView(a)
            icon.setImageResource(item.icon)
            icon.setColorFilter(Color.WHITE)
            icon.setPadding(dp(11), dp(11), dp(11), dp(11))
            icon.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(item.from, item.to))
                .apply { cornerRadius = dp(14f) }
            line.addView(icon, LinearLayout.LayoutParams(dp(46), dp(46)).apply { topMargin = dp(2) })
            val words = LinearLayout(a)
            words.orientation = LinearLayout.VERTICAL
            words.setPadding(dp(16), 0, 0, 0)
            words.addView(text(item.title, 17f, primary, Typeface.create("sans-serif-black", Typeface.NORMAL)))
            words.addView(text(item.text, 14f, secondary).apply {
                setPadding(0, dp(3), 0, 0)
                setLineSpacing(0f, 1.15f)
            })
            line.addView(words, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            return line
        }

        private fun plainRow(title: String, sub: String): View {
            val words = LinearLayout(a)
            words.orientation = LinearLayout.VERTICAL
            words.setPadding(dp(18), dp(12), dp(18), dp(12))
            words.addView(text(title, 16f, primary, Typeface.DEFAULT_BOLD))
            words.addView(text(sub, 13.5f, secondary).apply { setPadding(0, dp(2), 0, 0) })
            return words
        }

        private fun linkRow(iconRes: Int, title: String, sub: String, onClick: () -> Unit): View {
            val line = LinearLayout(a)
            line.gravity = Gravity.CENTER_VERTICAL
            line.setPadding(dp(8), dp(12), dp(8), dp(12))
            val icon = ImageView(a)
            icon.setImageResource(iconRes)
            icon.setColorFilter(primary)
            line.addView(icon, LinearLayout.LayoutParams(dp(26), dp(26)))
            val words = LinearLayout(a)
            words.orientation = LinearLayout.VERTICAL
            words.setPadding(dp(18), 0, 0, 0)
            words.addView(text(title, 16f, primary))
            words.addView(text(sub, 13.5f, secondary))
            line.addView(words, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val ripple = TypedValue()
            a.theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
            line.setBackgroundResource(ripple.resourceId)
            line.setOnClickListener { onClick() }
            return line
        }

        private fun text(value: String, sp: Float, colour: Int, face: Typeface? = null): TextView {
            val tv = TextView(a)
            tv.text = value
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            tv.setTextColor(colour)
            face?.let { tv.typeface = it }
            return tv
        }

        private fun round(colour: Int, radius: Float) = GradientDrawable().apply {
            setColor(colour)
            cornerRadius = radius
        }

        private fun dp(v: Int): Int = (v * a.resources.displayMetrics.density).toInt()
        private fun dp(v: Float): Float = v * a.resources.displayMetrics.density
    }

    private const val CHANGES = "https://github.com/Islamws/bab-browser/blob/main/CHANGELOG.md"
}
