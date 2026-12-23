package com.islamws.bab

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.graphics.drawable.ColorDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * The pill opened up: a long press on the magnifier puts every shortcut in one
 * card, four to a row, in the order he asked for. The page keeps the screen;
 * this only comes when he reaches for it.
 */
object QuickPanel {

    const val BOOKMARK = "bookmark"
    const val PIN = "pin"
    const val DESKTOP = "desktop"
    const val READER = "reader"
    const val SETTINGS = "settings"
    const val SHIELD = "shield"
    const val NEW_TAB = "new_tab"
    const val SHARE = "share"
    const val COPY = "copy"
    const val FIND = "find"
    const val TRANSLATE = "translate"
    const val PDF = "pdf"
    const val RELOAD = "reload"
    const val PRIVATE = "private"
    const val BOOKMARKS = "bookmarks"
    const val HISTORY = "history"
    const val DOWNLOADS = "downloads"
    const val PASSWORDS = "passwords"
    const val EDIT = "edit"
    const val OPEN_APP = "open_app"
    const val EXTENSIONS = "extensions"
    const val SEND_APP = "send_app"
    const val SEND_APP_CHANGE = "send_app_change"
    const val SCAN_QR = "scan_qr"
    const val SAVE_LATER = "save_later"
    const val READ_LIST = "read_list"
    const val SPACES = "spaces"
    const val ADD_HOME = "add_home"
    const val SAVE_OFFLINE = "save_offline"
    const val OFFLINE_LIST = "offline_list"
    const val SCREENSHOT = "screenshot"
    const val LISTEN = "listen"
    const val SITE_TEXT = "site_text"
    const val VOICE = "voice"

    /** The text size Settings offers, in percent, from one end to the other. */
    const val TEXT_MIN = 50
    const val TEXT_MAX = 200

    /** What the panel shows about the page he is on. */
    class State(
        val host: String,
        val bookmarked: Boolean,
        val pinned: Boolean,
        val desktop: Boolean,
        val reader: Boolean,
        /** The app a link is sent to, when he has picked one. */
        val sendTo: String? = null,
        /** The page is being read out loud. */
        val listening: Boolean = false,
        /** This site has a text size of its own. */
        val siteText: Boolean = false
    )

    /** One shortcut: what it says, its icon, and whether it is switched on. */
    class Item(val key: String, val label: String, val icon: Int, val on: Boolean)

    /** What the send tile says: the app it goes to, or that it will ask. */
    fun sendLabel(state: State): String {
        val app = state.sendTo?.trim().orEmpty()
        return if (app.isEmpty()) "Send to app" else app
    }

    /** The shortcuts in his order. */
    fun items(state: State): List<Item> = listOf(
        Item(BOOKMARK, "Bookmark", R.drawable.ic_star, state.bookmarked),
        Item(PIN, "Pin tab", R.drawable.ic_pin, state.pinned),
        Item(DESKTOP, "Desktop", R.drawable.ic_desktop, state.desktop),
        Item(READER, "Reader", R.drawable.ic_reader, state.reader),
        Item(SETTINGS, "Settings", R.drawable.ic_gear, false),
        Item(SHIELD, "Shield", R.drawable.ic_shield, false),
        Item(NEW_TAB, "New tab", R.drawable.ic_plus, false),
        Item(SHARE, "Share", R.drawable.ic_share, false),
        Item(COPY, "Copy link", R.drawable.ic_link, false),
        Item(FIND, "Find", R.drawable.ic_find, false),
        Item(TRANSLATE, "Translate", R.drawable.ic_translate, false),
        Item(PDF, "Save PDF", R.drawable.ic_pdf, false),
        Item(RELOAD, "Reload", R.drawable.ic_refresh, false),
        Item(PRIVATE, "Incognito", R.drawable.ic_incognito, false),
        Item(BOOKMARKS, "Bookmarks", R.drawable.ic_bookmarks, false),
        Item(HISTORY, "History", R.drawable.ic_history, false),
        Item(DOWNLOADS, "Downloads", R.drawable.ic_download, false),
        Item(PASSWORDS, "Passwords", R.drawable.ic_key, false),
        Item(EDIT, "Edit", R.drawable.ic_edit, false),
        Item(OPEN_APP, "Open in app", R.drawable.ic_external, false),
        Item(EXTENSIONS, "Extensions", R.drawable.ic_extension, false),
        Item(SEND_APP, sendLabel(state), R.drawable.ic_send, false),
        Item(SCAN_QR, "Scan QR", R.drawable.ic_qr, false),
        Item(SAVE_LATER, "Read later", R.drawable.ic_later, false),
        Item(READ_LIST, "Saved pages", R.drawable.ic_reader, false),
        Item(SPACES, "Spaces", R.drawable.ic_spaces, false),
        Item(ADD_HOME, "Add to Home", R.drawable.ic_home_add, false),
        Item(SAVE_OFFLINE, "Save offline", R.drawable.ic_offline, false),
        Item(OFFLINE_LIST, "Offline pages", R.drawable.ic_folder, false),
        Item(SCREENSHOT, "Screenshot", R.drawable.ic_screenshot, false),
        Item(LISTEN, if (state.listening) "Stop reading" else "Listen", R.drawable.ic_speaker, state.listening),
        Item(SITE_TEXT, "Text here", R.drawable.ic_text_size, state.siteText),
        Item(VOICE, "Voice search", R.drawable.ic_mic, false)
    )

    /**
     * The shortcuts, with one more when a link already goes to a named app:
     * a way to change it from the same card, rather than only from Settings.
     */
    fun panel(state: State): List<Item> {
        val all = items(state)
        if (state.sendTo?.trim().isNullOrEmpty()) return all
        val out = ArrayList<Item>(all.size + 1)
        all.forEach { item ->
            out.add(item)
            if (item.key == SEND_APP) {
                out.add(Item(SEND_APP_CHANGE, "Change app", R.drawable.ic_edit, false))
            }
        }
        return out
    }

    /** Text sizes run in steps of ten percent between the two ends. */
    fun percentFor(progress: Int): Int = TEXT_MIN + progress.coerceAtLeast(0) * 10

    fun progressFor(percent: Int): Int = ((percent.coerceIn(TEXT_MIN, TEXT_MAX) - TEXT_MIN) / 10)

    fun steps(): Int = (TEXT_MAX - TEXT_MIN) / 10

    /** How soft the page behind the panel goes, in pixels of blur. */
    const val BLUR_RADIUS = 48f

    fun show(activity: Activity, state: State, onAction: (String) -> Unit) {
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val card = LinearLayout(activity)
        card.orientation = LinearLayout.VERTICAL
        card.setBackgroundResource(R.drawable.bg_quick_card)
        card.elevation = dp(activity, 12).toFloat()
        card.setPadding(dp(activity, 14), dp(activity, 18), dp(activity, 14), dp(activity, 16))

        val header = TextView(activity)
        header.text = if (state.host.isEmpty()) "BAB" else state.host.uppercase()
        header.setTextColor(colour(activity, R.color.quick_header))
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        header.typeface = android.graphics.Typeface.DEFAULT_BOLD
        header.letterSpacing = 0.08f
        header.maxLines = 1
        header.ellipsize = android.text.TextUtils.TruncateAt.END
        header.setPadding(dp(activity, 10), 0, dp(activity, 10), dp(activity, 12))
        card.addView(header)

        val scroll = ScrollView(activity)
        scroll.isVerticalScrollBarEnabled = false
        val grid = LinearLayout(activity)
        grid.orientation = LinearLayout.VERTICAL
        scroll.addView(grid)
        card.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        addGrid(activity, grid, panel(state)) { key ->
            dialog.dismiss()
            onAction(key)
        }

        val root = FrameLayout(activity)
        root.setPadding(dp(activity, 22), dp(activity, 8), dp(activity, 22), dp(activity, 22))
        root.clipToPadding = false
        root.addView(card)
        dialog.setContentView(root)

        val behind = blurBehind(activity, dialog)
        dialog.setOnDismissListener { behind() }
        dialog.setCanceledOnTouchOutside(true)
        dialog.show()

        // On a short phone the card gives way to scrolling instead of running off the top.
        val tallest = (activity.resources.displayMetrics.heightPixels * 0.72f).toInt()
        scroll.post {
            if (scroll.height > tallest) {
                scroll.layoutParams = scroll.layoutParams.also { it.height = tallest }
                scroll.requestLayout()
            }
        }
    }

    /**
     * The page behind goes soft and a little darker while the panel is up.
     * Where the phone blurs across windows the system does it, video included;
     * otherwise, on Android 12 and later, the page's own views are blurred; and
     * on older phones it is only darkened. Returns what puts the page back.
     */
    private fun blurBehind(activity: Activity, dialog: Dialog): () -> Unit {
        val w = dialog.window ?: return {}
        w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        w.setGravity(Gravity.BOTTOM)
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        w.setDimAmount(0.32f)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return {}
        val radius = (BLUR_RADIUS * activity.resources.displayMetrics.density / 2f)
        val wm = activity.getSystemService(WindowManager::class.java)
        if (wm != null && wm.isCrossWindowBlurEnabled) {
            w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            w.attributes = w.attributes.also { it.blurBehindRadius = radius.toInt() }
            return {}
        }
        val page = activity.findViewById<View>(android.R.id.content) ?: return {}
        try {
            page.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
        } catch (e: Throwable) {
            return {}
        }
        return { runCatching { page.setRenderEffect(null) } }
    }

    /** Rows of four, each a rounded tile with its name under it. */
    private fun addGrid(activity: Activity, parent: LinearLayout, items: List<Item>, onTap: (String) -> Unit) {
        var index = 0
        while (index < items.size) {
            val row = LinearLayout(activity)
            row.orientation = LinearLayout.HORIZONTAL
            row.setPadding(0, dp(activity, 6), 0, dp(activity, 6))
            for (slot in 0 until 4) {
                val item = items.getOrNull(index + slot)
                if (item == null) {
                    val gap = View(activity)
                    row.addView(gap, LinearLayout.LayoutParams(0, 1, 1f))
                } else {
                    row.addView(tile(activity, item) { onTap(item.key) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                }
            }
            parent.addView(row)
            index += 4
        }
    }

    private fun tile(activity: Activity, item: Item, onTap: () -> Unit): LinearLayout {
        val cell = LinearLayout(activity)
        cell.orientation = LinearLayout.VERTICAL
        cell.gravity = Gravity.CENTER_HORIZONTAL
        cell.isClickable = true
        cell.contentDescription = item.label
        cell.setOnClickListener { onTap() }

        val box = FrameLayout(activity)
        box.setBackgroundResource(if (item.on) R.drawable.bg_quick_tile_on else R.drawable.bg_quick_tile)
        box.clipToOutline = true
        box.foreground = ripple(activity)
        box.isDuplicateParentStateEnabled = true
        val picture = ImageView(activity)
        picture.setImageResource(item.icon)
        picture.setColorFilter(if (item.on) Color.WHITE else colour(activity, R.color.quick_icon))
        val side = dp(activity, 24)
        box.addView(picture, FrameLayout.LayoutParams(side, side, Gravity.CENTER))
        cell.addView(box, LinearLayout.LayoutParams(dp(activity, 58), dp(activity, 44)))

        val label = TextView(activity)
        label.text = item.label
        label.setTextColor(colour(activity, R.color.quick_label))
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        label.maxLines = 1
        label.ellipsize = android.text.TextUtils.TruncateAt.END
        label.gravity = Gravity.CENTER_HORIZONTAL
        label.setPadding(0, dp(activity, 7), 0, 0)
        cell.addView(label, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return cell
    }

    /** A soft press on the tile, kept inside its rounded corners. */
    private fun ripple(activity: Activity): android.graphics.drawable.Drawable {
        val mask = android.graphics.drawable.GradientDrawable()
        mask.cornerRadius = dp(activity, 18).toFloat()
        mask.setColor(Color.WHITE)
        return android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x22000000), null, mask)
    }

    private fun dp(activity: Activity, value: Int): Int =
        (value * activity.resources.displayMetrics.density).toInt()

    private fun colour(activity: Activity, id: Int): Int =
        androidx.core.content.ContextCompat.getColor(activity, id)
}
