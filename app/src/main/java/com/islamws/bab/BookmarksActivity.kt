package com.islamws.bab

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.text.format.DateUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/**
 * Bookmarks, two ways (Settings needs nothing: the button at the top
 * switches, and Bab remembers):
 *
 *  - Tiles: folder chips, the sites he opens most as big tiles, then the
 *    rest as a list.
 *  - Folders: a card per folder; the chosen folder's pages below, with
 *    "Bookmark this page" to save the page he came from straight into it.
 *
 * Opening a bookmark answers the same way the old list did: the address in
 * "url", for the tab he came from.
 */
class BookmarksActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_PAGE_URL = "page_url"
        const val EXTRA_PAGE_TITLE = "page_title"
    }

    private lateinit var db: Db
    private lateinit var body: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var search: EditText
    private lateinit var switchView: ImageView
    private lateinit var footer: FrameLayout

    /** The folder on screen; null is every bookmark. */
    private var folder: String? = null
    private var look = BookmarkLook.TILES
    private var pageUrl = ""
    private var pageTitle = ""

    private val bg by lazy { getColor(R.color.bg_default) }
    private val surface by lazy { getColor(R.color.surface) }
    private val ink by lazy { getColor(R.color.text_primary) }
    private val soft by lazy { getColor(R.color.text_secondary) }
    private val accent by lazy { getColor(R.color.accent) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        db = Db.get(this)
        look = if (Prefs.bookmarksView == BookmarkLook.FOLDERS) BookmarkLook.FOLDERS else BookmarkLook.TILES
        pageUrl = intent.getStringExtra(EXTRA_PAGE_URL).orEmpty()
        pageTitle = intent.getStringExtra(EXTRA_PAGE_TITLE).orEmpty()
        folder = savedInstanceState?.getString("folder")

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            fitsSystemWindows = true
        }
        root.addView(topBar())
        root.addView(searchField(), LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(dp(16), dp(4), dp(16), dp(10))
        })
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(body, ViewGroup.LayoutParams(-1, -2))
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        footer = FrameLayout(this)
        root.addView(footer, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
        build()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        folder?.let { outState.putString("folder", it) }
    }

    // ---- the parts that stay ----

    private fun topBar(): View {
        val bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(10), dp(8), dp(4))
        }
        bar.addView(iconButton(R.drawable.ic_back, "Back", ink) { finish() })
        bar.addView(TextView(this).apply {
            text = Lang.t("Bookmarks")
            setTextColor(ink)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(dp(4), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        switchView = iconButton(R.drawable.ic_grid, "", ink) {
            look = if (look == BookmarkLook.TILES) BookmarkLook.FOLDERS else BookmarkLook.TILES
            Prefs.bookmarksView = look
            build()
            scroll.scrollTo(0, 0)
        }
        bar.addView(switchView)
        bar.addView(iconButton(R.drawable.ic_plus, Lang.t("New folder"), accent) { askNewFolder(null) })
        return bar
    }

    private fun searchField(): View {
        search = EditText(this).apply {
            hint = Lang.t("Search bookmarks")
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setTextColor(ink)
            setHintTextColor(soft)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            background = rounded(surface, dp(23).toFloat())
            setPadding(dp(18), 0, dp(18), 0)
            minHeight = dp(46)
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) = build()
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        return search
    }

    private fun build() {
        body.removeAllViews()
        footer.removeAllViews()
        val folders = folders()
        if (folder != null && folders.none { it == folder }) folder = null
        val inView = db.bookmarksIn(folder).filter { BookmarkLook.matches(it, query()) }
        val asTiles = look == BookmarkLook.TILES
        switchView.setImageResource(if (asTiles) R.drawable.ic_folder else R.drawable.ic_grid)
        switchView.contentDescription = Lang.t(if (asTiles) "Show as folders" else "Show as tiles")
        if (asTiles) buildTiles(folders, inView) else buildFolders(folders, inView)
    }

    private fun query(): String = search.text?.toString()?.trim().orEmpty()

    private fun folders(): List<String> =
        BookmarkLook.folders(db.bookmarkFolders(), BookmarkLook.parseMade(Prefs.bookmarkFoldersMade))

    // ---- 1 · Tiles ----

    private fun buildTiles(folders: List<String>, inView: List<Bookmark>) {
        val chips = LinearLayout(this).apply { setPadding(dp(16), 0, dp(16), dp(14)) }
        chips.addView(chip(Lang.t("All"), folder == null, null))
        folders.forEach { chips.addView(chip(it, folder == it, it)) }
        body.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(chips)
        })

        val total = db.bookmarkCount()
        if (folder == null && query().isEmpty() && total >= 4) {
            body.addView(label(Lang.t("MOST OPENED"), dp(20), dp(10)))
            val top = db.mostOpenedBookmarks(8)
            top.chunked(4).forEach { rowItems ->
                val row = LinearLayout(this).apply { setPadding(dp(10), 0, dp(10), dp(16)) }
                rowItems.forEach { row.addView(tile(it), LinearLayout.LayoutParams(0, -2, 1f)) }
                repeat(4 - rowItems.size) { row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f)) }
                body.addView(row)
            }
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = topRounded(surface, dp(26).toFloat())
            setPadding(0, dp(8), 0, dp(24))
        }
        val name = (folder ?: Lang.t("All")).uppercase()
        card.addView(label("$name · ${inView.size}", dp(18), dp(6)).apply { setPadding(dp(18), dp(12), dp(18), dp(6)) })
        if (inView.isEmpty()) card.addView(emptyNote())
        inView.forEach { card.addView(listRow(it, round = false, withMore = false)) }
        body.addView(card, LinearLayout.LayoutParams(-1, -1).apply { setMargins(dp(12), 0, dp(12), 0) })
    }

    private fun chip(text: String, on: Boolean, name: String?): View = TextView(this).apply {
        this.text = text
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setPadding(dp(16), 0, dp(16), 0)
        minHeight = dp(38)
        setTextColor(if (on) Color.WHITE else ink)
        background = rounded(if (on) BookmarkLook.ALL_COLOUR else surface, dp(19).toFloat(),
            stroke = if (on) 0 else (soft and 0x00FFFFFF) or 0x33000000)
        layoutParams = LinearLayout.LayoutParams(-2, dp(38)).apply { marginEnd = dp(8) }
        setOnClickListener { folder = name; build() }
        if (name != null) setOnLongClickListener { folderMenu(name); true }
    }

    private fun tile(b: Bookmark): View {
        val cell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setOnClickListener { open(b.url) }
            setOnLongClickListener { bookmarkMenu(b); true }
            contentDescription = b.title.ifBlank { b.url }
        }
        cell.addView(siteIcon(b, dp(62), dp(20).toFloat(), 24f, iconBg = surface))
        cell.addView(TextView(this).apply {
            text = BookmarkLook.shortName(b.title, b.url)
            setTextColor(ink)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            setPadding(dp(2), dp(8), dp(2), 0)
        }, LinearLayout.LayoutParams(-1, -2))
        return cell
    }

    // ---- 2 · Folders ----

    private fun buildFolders(folders: List<String>, inView: List<Bookmark>) {
        val cards = ArrayList<View>()
        cards.add(folderCard(Lang.t("All bookmarks"), db.bookmarkCount(), folder == null, BookmarkLook.ALL_COLOUR, null))
        folders.forEachIndexed { i, name ->
            cards.add(folderCard(name, db.bookmarksIn(name).size, folder == name, BookmarkLook.folderColour(i), name))
        }
        cards.add(newFolderCard())
        val grid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(2), dp(16), dp(8))
        }
        cards.chunked(2).forEach { pair ->
            val row = LinearLayout(this)
            pair.forEachIndexed { i, v ->
                row.addView(v, LinearLayout.LayoutParams(0, -2, 1f).apply {
                    if (i == 0) marginEnd = dp(5) else marginStart = dp(5)
                    bottomMargin = dp(10)
                })
            }
            if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = dp(5) })
            grid.addView(row)
        }
        body.addView(grid)

        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = topRounded(surface, dp(28).toFloat())
            setPadding(0, dp(18), 0, dp(24))
        }
        val head = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), 0, dp(20), dp(8))
        }
        head.addView(TextView(this).apply {
            text = folder ?: Lang.t("All bookmarks")
            setTextColor(ink)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(TextView(this).apply {
            text = Lang.t("Hold a row to move it")
            setTextColor(soft)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        })
        sheet.addView(head)
        if (inView.isEmpty()) sheet.addView(emptyNote())
        inView.forEach { sheet.addView(listRow(it, round = true, withMore = true)) }
        body.addView(sheet, LinearLayout.LayoutParams(-1, -1))
        addPageButton()
    }

    private fun folderCard(name: String, count: Int, on: Boolean, colour: Int, folderName: String?): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(14))
            minimumHeight = dp(104)
            background = rounded(if (on) colour else surface, dp(22).toFloat())
            setOnClickListener { folder = folderName; build() }
            if (folderName != null) setOnLongClickListener { folderMenu(folderName); true }
            contentDescription = name
        }
        val fg = if (on) Color.WHITE else ink
        card.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_folder)
            imageTintList = ColorStateList.valueOf(if (on) Color.WHITE else colourOrAccent(colour))
        }, LinearLayout.LayoutParams(dp(26), dp(26)))
        card.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        card.addView(TextView(this).apply {
            text = name
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(16), 0, 0)
        })
        card.addView(TextView(this).apply {
            text = Lang.t(if (count == 1) "1 page" else "$count pages")
            setTextColor(if (on) 0xD9FFFFFF.toInt() else soft)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        })
        return card
    }

    private fun newFolderCard(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            minimumHeight = dp(104)
            background = rounded(Color.TRANSPARENT, dp(22).toFloat(), stroke = (soft and 0x00FFFFFF) or 0x55000000)
            setOnClickListener { askNewFolder(null) }
        }
        card.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_plus)
            imageTintList = ColorStateList.valueOf(accent)
        }, LinearLayout.LayoutParams(dp(24), dp(24)))
        card.addView(TextView(this).apply {
            text = Lang.t("New folder")
            setTextColor(accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        }, LinearLayout.LayoutParams(-1, -2))
        return card
    }

    /** Bookmark the page he came from, straight into the folder on screen. */
    private fun addPageButton() {
        if (!pageUrl.startsWith("http://") && !pageUrl.startsWith("https://")) return
        val saved = db.bookmarksIn().firstOrNull { it.url == pageUrl }
        val target = folder
        if (saved != null && (target == null || saved.folder == target)) return
        val text = Lang.t(if (saved == null) "Bookmark this page" else "Move this page here")
        val button = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), 0, dp(22), 0)
            background = rounded(BookmarkLook.ALL_COLOUR, dp(18).toFloat())
            elevation = dp(4).toFloat()
            contentDescription = text
            setOnClickListener {
                db.addBookmark(pageUrl, pageTitle.ifBlank { pageUrl }, target)
                toast(if (target == null) "Bookmarked" else "Saved in $target")
                build()
            }
        }
        button.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_plus)
            imageTintList = ColorStateList.valueOf(Color.WHITE)
        }, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(8) })
        button.addView(TextView(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        })
        footer.addView(button, FrameLayout.LayoutParams(-2, dp(52), Gravity.END or Gravity.BOTTOM).apply {
            setMargins(dp(16), 0, dp(16), dp(18))
        })
        footer.setBackgroundColor(surface)
    }

    // ---- rows, icons, menus ----

    private fun listRow(b: Bookmark, round: Boolean, withMore: Boolean): View {
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(9), if (withMore) dp(6) else dp(18), dp(9))
            minimumHeight = dp(58)
            isClickable = true
            isFocusable = true
            setOnClickListener { open(b.url) }
            setOnLongClickListener { bookmarkMenu(b); true }
            foreground = getDrawable(android.R.drawable.list_selector_background)
        }
        row.addView(siteIcon(b, dp(40), if (round) dp(20).toFloat() else dp(12).toFloat(), 16f, iconBg = bg),
            LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(14) })
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(this).apply {
            text = b.title.ifBlank { BookmarkLook.host(b.url) }
            setTextColor(ink)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        val site = BookmarkLook.host(b.url)
        texts.addView(TextView(this).apply {
            text = if (withMore) "$site · ${whenSaved(b.created)}" else site
            setTextColor(soft)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        if (withMore) row.addView(iconButton(R.drawable.ic_more, Lang.t("More"), soft) { bookmarkMenu(b) })
        return row
    }

    /** The site's own icon when Bab has it, else its letter on its colour. */
    private fun siteIcon(b: Bookmark, size: Int, radius: Float, letterSp: Float, iconBg: Int): View {
        val box = FrameLayout(this)
        box.layoutParams = LinearLayout.LayoutParams(size, size)
        val icon = try { Favicons.cached(this, BookmarkLook.host(b.url)) } catch (e: Throwable) { null }
        if (icon != null) {
            box.background = rounded(iconBg, radius)
            box.addView(ImageView(this).apply {
                setImageBitmap(icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }, FrameLayout.LayoutParams((size * 0.55f).toInt(), (size * 0.55f).toInt(), Gravity.CENTER))
        } else {
            box.background = rounded(BookmarkLook.siteColour(b.url), radius)
            box.addView(TextView(this).apply {
                text = BookmarkLook.letter(b.title, b.url)
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, letterSp)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                gravity = Gravity.CENTER
            }, FrameLayout.LayoutParams(-1, -1))
        }
        return box
    }

    private fun bookmarkMenu(b: Bookmark) {
        val sheet = Panel.sheet(this)
        sheet.title(b.title.ifBlank { Urls.pretty(b.url) })
        sheet.row(Lang.t("Open")) { open(b.url) }
        sheet.row(Lang.t("Move to folder"), sub = b.folder.ifEmpty { Lang.t("No folder") }) { moveMenu(b) }
        sheet.row(Lang.t("Rename")) { askRename(b) }
        sheet.row(Lang.t("Copy link")) {
            val manager = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            manager.setPrimaryClip(ClipData.newPlainText("Bab", LinkCleaner.forSharing(b.url)))
            toast("Copied")
        }
        sheet.row(Lang.t("Remove bookmark")) {
            db.removeBookmark(b.url)
            build()
        }
        sheet.show()
    }

    private fun moveMenu(b: Bookmark) {
        val sheet = Panel.sheet(this).title(Lang.t("Move to folder"))
        sheet.row(Lang.t("No folder"), trailing = if (b.folder.isEmpty()) "Used" else null) {
            db.setBookmarkFolder(b.url, "")
            build()
        }
        folders().forEach { name ->
            sheet.row(name, trailing = if (b.folder == name) "Used" else null) {
                db.setBookmarkFolder(b.url, name)
                build()
            }
        }
        sheet.row(Lang.t("New folder…")) { askNewFolder(b) }
        sheet.show()
    }

    private fun folderMenu(name: String) {
        val sheet = Panel.sheet(this).title(name)
        sheet.row(Lang.t("Rename folder")) { askRenameFolder(name) }
        sheet.row(Lang.t("Delete folder"), sub = Lang.t("Its bookmarks stay, outside any folder")) {
            db.renameBookmarkFolder(name, "")
            saveMade(BookmarkLook.parseMade(Prefs.bookmarkFoldersMade).filter { it != name })
            if (folder == name) folder = null
            build()
        }
        sheet.show()
    }

    /** A new folder; with a bookmark, that bookmark goes into it. */
    private fun askNewFolder(moving: Bookmark?) {
        askText(Lang.t("New folder"), Lang.t("Folder name"), "") { text ->
            val name = text.trim()
            if (name.isEmpty()) return@askText
            val existing = folders().firstOrNull { it.equals(name, true) } ?: name
            saveMade(BookmarkLook.parseMade(Prefs.bookmarkFoldersMade) + existing)
            if (moving != null) db.setBookmarkFolder(moving.url, existing)
            folder = existing
            build()
        }
    }

    private fun askRenameFolder(name: String) {
        askText(Lang.t("Rename folder"), Lang.t("Folder name"), name) { text ->
            val next = text.trim()
            if (next.isEmpty() || next == name) return@askText
            db.renameBookmarkFolder(name, next)
            saveMade(BookmarkLook.parseMade(Prefs.bookmarkFoldersMade).map { if (it == name) next else it })
            if (folder == name) folder = next
            build()
        }
    }

    private fun askRename(b: Bookmark) {
        askText(Lang.t("Rename"), Lang.t("Name"), b.title) { text ->
            if (text.isBlank()) return@askText
            db.renameBookmark(b.url, text.trim())
            build()
        }
    }

    private fun askText(title: String, hint: String, value: String, done: (String) -> Unit) {
        val sheet = Panel.sheet(this).title(title)
        val edit = sheet.input(hint, value, done)
        edit.imeOptions = EditorInfo.IME_ACTION_DONE
        sheet.row(Lang.t("Save")) { done(edit.text.toString()) }
        sheet.show()
        edit.requestFocus()
    }

    private fun saveMade(list: List<String>) {
        Prefs.bookmarkFoldersMade = BookmarkLook.formatMade(BookmarkLook.folders(emptyList(), list))
    }

    private fun open(url: String) {
        setResult(RESULT_OK, Intent().putExtra("url", url))
        finish()
    }

    // ---- small helpers ----

    private fun emptyNote(): View = TextView(this).apply {
        text = Lang.t(if (query().isEmpty()) "No bookmarks here yet" else "No bookmarks match")
        setTextColor(soft)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        gravity = Gravity.CENTER
        setPadding(dp(20), dp(40), dp(20), dp(40))
    }

    private fun label(text: String, start: Int, bottom: Int): TextView = TextView(this).apply {
        this.text = text
        setTextColor(soft)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        letterSpacing = 0.04f
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setPadding(start, 0, start, bottom)
    }

    private fun whenSaved(at: Long): String =
        DateUtils.getRelativeTimeSpanString(at, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS).toString()

    private fun iconButton(res: Int, description: String, tint: Int, onClick: () -> Unit): ImageView =
        ImageView(this).apply {
            setImageResource(res)
            imageTintList = ColorStateList.valueOf(tint)
            contentDescription = description
            setPadding(dp(11), dp(11), dp(11), dp(11))
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            background = getDrawable(android.R.drawable.list_selector_background)
            setOnClickListener { onClick() }
        }

    /** A folder's colour as an icon on a plain card; dark ones lighten at night. */
    private fun colourOrAccent(colour: Int): Int = if (luminance(surface) < 0.4f) accent else colour

    private fun luminance(c: Int): Float =
        (0.2126f * Color.red(c) + 0.7152f * Color.green(c) + 0.0722f * Color.blue(c)) / 255f

    private fun rounded(colour: Int, radius: Float, stroke: Int = 0): GradientDrawable = GradientDrawable().apply {
        setColor(colour)
        cornerRadius = radius
        if (stroke != 0) setStroke(dp(1), stroke)
    }

    private fun topRounded(colour: Int, radius: Float): GradientDrawable = GradientDrawable().apply {
        setColor(colour)
        cornerRadii = floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)
    }

    private fun toast(text: String) = Toast.makeText(this, Lang.t(text), Toast.LENGTH_SHORT).show()

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
