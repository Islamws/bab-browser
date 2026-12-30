package com.islamws.bab

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.LruCache
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import java.io.File
import java.util.concurrent.Executors

/**
 * Bab's own PDF reader. A PDF link he taps, a PDF in Downloads, or one another
 * app hands over opens here: the pages one under the other, pinch or double tap
 * to zoom, and a counter of where he is. Drawn by Android's own PdfRenderer, so
 * it adds nothing to Bab's size. A link is fetched the way the page's browser
 * would, with its cookies, and kept only in Bab's cache.
 */
class PdfActivity : AppCompatActivity() {

    private val worker = Executors.newSingleThreadExecutor()
    private var renderer: PdfRenderer? = null
    private var descriptor: ParcelFileDescriptor? = null
    private var sizes: List<Pair<Int, Int>> = emptyList()
    private var localFile: File? = null
    private var sourceUri: Uri? = null
    private var name = "Document.pdf"
    private var url: String? = null

    private lateinit var status: TextView
    private lateinit var counter: TextView
    private lateinit var title: TextView
    private lateinit var downloadButton: TextView
    private lateinit var pinch: PinchFrame
    private lateinit var sideways: HorizontalScrollView
    private lateinit var list: WideList
    private val adapter = PageAdapter()

    private var baseWidth = 0
    private var zoom = 1f
    private var cache: LruCache<Int, Bitmap> = newCache()
    private val pending = HashSet<Int>()
    @Volatile private var closed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The reader follows Bab's own light or dark setting, whatever the phone
        // is set to and however the reader was started.
        try {
            val wanted = if (Prefs.nightMode) {
                androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
            } else {
                androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
            }
            if (delegate.localNightMode != wanted) delegate.localNightMode = wanted
        } catch (e: Throwable) {
            // The theme Bab already wears is still a working one.
        }
        val fromBab = intent.getBooleanExtra(EXTRA_FROM_BAB, false)
        url = intent.getStringExtra(EXTRA_URL)
        sourceUri = intent.data
        // The reader is the one screen another app can start, so what it has
        // been asked to open is checked before anything is fetched or drawn.
        if (!PdfOpen.acceptable(sourceUri != null, sourceUri?.scheme, url, fromBab)) {
            finish()
            return
        }
        if (sourceUri?.scheme.equals("file", true) && !PdfOpen.insideBab(sourceUri?.path, readableRoots())) {
            finish()
            return
        }
        if (savedInstanceState != null) {
            // A screen that is rebuilt carries on with what it already had: the
            // same name, and the same file, so a one-time link is not asked for
            // a second time.
            url = savedInstanceState.getString(EXTRA_URL) ?: url
            name = savedInstanceState.getString(EXTRA_NAME) ?: name
            val kept = savedInstanceState.getString(EXTRA_LOCAL)?.let { File(it) }
            if (kept != null && kept.exists() && kept.length() > 0) localFile = kept
        } else {
            name = intent.getStringExtra(EXTRA_NAME) ?: nameOf(sourceUri) ?: name
        }
        setContentView(buildScreen())
        cleanOldCache()
        load()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // The file the link was fetched into is kept with the state, so a screen
        // rebuilt after the phone put Bab aside opens the copy instead of the link.
        url?.let { outState.putString(EXTRA_URL, it) }
        outState.putString(EXTRA_NAME, name)
        localFile?.takeIf { it.exists() && it.length() > 0 }?.let {
            outState.putString(EXTRA_LOCAL, it.absolutePath)
        }
    }

    override fun onDestroy() {
        closed = true
        worker.execute {
            runCatching { renderer?.close() }
            runCatching { descriptor?.close() }
        }
        worker.shutdown()
        super.onDestroy()
    }

    // ---- the screen -------------------------------------------------------

    private fun buildScreen(): View {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(getColor(R.color.bg_default))
        root.fitsSystemWindows = true

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(dp(4), dp(4), dp(10), dp(4))

        val back = ImageView(this)
        back.setImageResource(R.drawable.ic_back)
        back.setColorFilter(getColor(R.color.text_primary))
        back.setPadding(dp(11), dp(11), dp(11), dp(11))
        back.contentDescription = "Back"
        back.setOnClickListener { finish() }
        bar.addView(back, LinearLayout.LayoutParams(dp(44), dp(44)))

        val words = LinearLayout(this)
        words.orientation = LinearLayout.VERTICAL
        title = TextView(this)
        title.text = name
        title.setTextColor(getColor(R.color.text_primary))
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        title.typeface = android.graphics.Typeface.DEFAULT_BOLD
        title.maxLines = 1
        title.ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
        words.addView(title)
        counter = TextView(this)
        counter.setTextColor(getColor(R.color.text_secondary))
        counter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        words.addView(counter)
        // A tap on the title or the counter goes to a page by its number.
        words.setOnClickListener { askPage() }
        bar.addView(words, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        downloadButton = TextView(this)
        downloadButton.text = "Download"
        downloadButton.setTextColor(getColor(R.color.accent))
        downloadButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        downloadButton.typeface = android.graphics.Typeface.DEFAULT_BOLD
        downloadButton.setPadding(dp(10), dp(10), dp(10), dp(10))
        downloadButton.visibility = if (url != null) View.VISIBLE else View.GONE
        downloadButton.setOnClickListener { saveToDownloads() }
        bar.addView(downloadButton)

        val find = ImageView(this)
        find.setImageResource(R.drawable.ic_find)
        find.setColorFilter(getColor(R.color.text_primary))
        find.setPadding(dp(11), dp(11), dp(11), dp(11))
        find.contentDescription = "Search in the document"
        find.setOnClickListener { askSearch() }
        bar.addView(find, LinearLayout.LayoutParams(dp(44), dp(44)))

        val other = ImageView(this)
        other.setImageResource(R.drawable.ic_external)
        other.setColorFilter(getColor(R.color.text_primary))
        other.setPadding(dp(11), dp(11), dp(11), dp(11))
        other.contentDescription = "Open in another app"
        other.setOnClickListener { openElsewhere() }
        bar.addView(other, LinearLayout.LayoutParams(dp(44), dp(44)))
        root.addView(bar)

        pinch = PinchFrame()
        sideways = HorizontalScrollView(this)
        sideways.isHorizontalScrollBarEnabled = false
        sideways.isFillViewport = true
        list = WideList()
        list.divider = null
        list.dividerHeight = 0
        list.setPadding(0, dp(4), 0, dp(24))
        list.clipToPadding = false
        list.adapter = adapter
        list.setOnScrollListener(object : AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: AbsListView?, scrollState: Int) = Unit
            override fun onScroll(view: AbsListView?, first: Int, visible: Int, total: Int) {
                counter.text = PdfReader.counter(first, sizes.size)
            }
        })
        sideways.addView(list, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        // The width the pages are drawn at follows the window: turning the phone
        // or a window that changes shape refits the document instead of leaving
        // it at the width it happened to be opened at.
        sideways.addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ -> fitTo(view.width) }
        pinch.addView(sideways, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        status = TextView(this)
        status.setTextColor(getColor(R.color.text_secondary))
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        status.gravity = Gravity.CENTER
        status.setPadding(dp(32), dp(32), dp(32), dp(32))
        status.text = "Opening the PDF…"
        pinch.addView(status, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        root.addView(pinch, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        return root
    }

    // ---- loading ----------------------------------------------------------

    private fun load() {
        worker.execute {
            try {
                val pfd = openSource()
                val r = PdfRenderer(pfd)
                val pages = ArrayList<Pair<Int, Int>>(r.pageCount)
                for (i in 0 until r.pageCount) {
                    val page = r.openPage(i)
                    pages.add(page.width to page.height)
                    page.close()
                }
                descriptor = pfd
                renderer = r
                runOnUiThread { showPages(pages) }
            } catch (e: Cancelled) {
                // He left before the file was complete; there is nothing to show
                // and nothing to report.
            } catch (e: SecurityException) {
                runOnUiThread { showProblem("This PDF is locked with a password. Open it in another app to type it.") }
            } catch (e: Throwable) {
                CrashLog.record(this, "opening a PDF", e)
                runOnUiThread {
                    showProblem(
                        if (url != null) "The site did not send a PDF Bab can read. It may need you to sign in first."
                        else "Bab could not read this PDF."
                    )
                }
            }
        }
    }

    /** The file to draw from: the one he has, or the link fetched into the cache. */
    private fun openSource(): ParcelFileDescriptor {
        val link = url
        if (link != null) {
            val kept = localFile
            if (kept != null && kept.exists() && kept.length() > 0) {
                // Already fetched, so the link is not asked for again.
                return ParcelFileDescriptor.open(kept, ParcelFileDescriptor.MODE_READ_ONLY)
            }
            val file = fetch(link)
            localFile = file
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }
        val uri = sourceUri ?: throw IllegalStateException("nothing to open")
        if (uri.scheme == "file") {
            val file = File(uri.path ?: "")
            localFile = file
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }
        // PdfRenderer needs a file it can seek in; a stream is copied first.
        val direct = runCatching { contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
        if (direct != null && runCatching { android.system.Os.lseek(direct.fileDescriptor, 0, android.system.OsConstants.SEEK_SET) }.isSuccess) {
            return direct
        }
        runCatching { direct?.close() }
        val copy = cacheFile()
        contentResolver.openInputStream(uri)!!.use { input -> copy.outputStream().use { input.copyTo(it) } }
        localFile = copy
        return ParcelFileDescriptor.open(copy, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    /** One request, as the page's browser makes it, the bytes kept in the cache. */
    private fun fetch(link: String): File {
        val agent = intent.getStringExtra(EXTRA_AGENT) ?: ""
        val live = Handoff.take(link) ?: Handoff.open(
            link, agent, intent.getStringExtra(EXTRA_COOKIE), intent.getStringExtra(EXTRA_REFERER)
        ) ?: throw IllegalStateException("the site said no")
        val file = cacheFile()
        // Written under a name of its own and only given the reader's name when
        // the last byte is in, so a half-fetched file is never opened as whole.
        val part = File(file.path + ".part")
        try {
            val total = live.size
            live.connection.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var got = 0L
                    var shown = -1
                    while (!closed) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        got += n
                        val percent = if (total > 0) (got * 100 / total).toInt() else -1
                        if (percent != shown) {
                            shown = percent
                            val text = if (percent >= 0) "Opening the PDF… $percent%" else "Opening the PDF… " + (got / 1024) + " KB"
                            runOnUiThread { status.text = text }
                        }
                    }
                }
            }
        } finally {
            runCatching { live.connection.disconnect() }
        }
        if (closed) {
            // The screen went away while it was arriving: nothing will open it,
            // and leaving early is not something to report as a crash.
            part.delete()
            throw Cancelled()
        }
        if (!part.renameTo(file)) {
            runCatching { part.copyTo(file, true) }
            part.delete()
        }
        // A file that did not land is a real failure, not a document to open.
        if (!file.exists() || file.length() <= 0L) throw IllegalStateException("the file did not land")
        return file
    }

    private fun cacheFile(): File {
        val dir = File(cacheDir, "pdf")
        dir.mkdirs()
        return File(dir, "reader-" + System.currentTimeMillis() + ".pdf")
    }

    /** PDFs read from links are let go after a day. */
    private fun cleanOldCache() {
        worker.execute {
            val dir = File(cacheDir, "pdf")
            val old = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            dir.listFiles()?.forEach { if (it.lastModified() < old) it.delete() }
        }
    }

    private fun showPages(pages: List<Pair<Int, Int>>) {
        sizes = pages
        if (pages.isEmpty()) {
            showProblem("This PDF has no pages.")
            return
        }
        status.visibility = View.GONE
        counter.text = PdfReader.counter(0, pages.size)
        sideways.post {
            fitTo(sideways.width)
            if (baseWidth <= 0) fitTo(resources.displayMetrics.widthPixels)
            adapter.notifyDataSetChanged()
        }
    }

    private fun showProblem(text: String) {
        status.visibility = View.VISIBLE
        status.text = text
    }

    // ---- drawing pages ----------------------------------------------------

    private fun newCache(): LruCache<Int, Bitmap> {
        val budget = PdfReader.cacheBytes(Runtime.getRuntime().maxMemory())
        return object : LruCache<Int, Bitmap>(budget) {
            override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
        }
    }

    /**
     * Draws the pages at the width the reader has now. Called when the pages
     * first appear and whenever the window changes shape, so a phone that is
     * turned shows the document at the new width instead of the one it was
     * opened at. The pictures are dropped and drawn again at the new width, and
     * he is left at the page he was reading.
     */
    private fun fitTo(width: Int) {
        if (width <= 0 || width == baseWidth) return
        val first = list.firstVisiblePosition
        baseWidth = width
        cache.evictAll()
        pending.clear()
        list.forcedWidth = (baseWidth * zoom).toInt()
        list.requestLayout()
        adapter.notifyDataSetChanged()
        if (first > 0) list.setSelection(first)
    }

    private fun pageWidth(): Int = list.forcedWidth.takeIf { it > 0 } ?: baseWidth

    /** The width a page would be drawn at now, which is what a finished picture must match. */
    private fun expectedWidth(index: Int): Int {
        val (pw, ph) = sizes.getOrNull(index) ?: return PdfReader.renderWidth(baseWidth, zoom)
        return PdfReader.renderSize(PdfReader.renderWidth(baseWidth, zoom), pw, ph).first
    }

    private fun requestPage(index: Int) {
        if (!pending.add(index)) return
        val width = PdfReader.renderWidth(baseWidth, zoom)
        worker.execute {
            val r = renderer
            var picture: Bitmap? = null
            if (r != null && !closed) {
                try {
                    val page = r.openPage(index)
                    // A page longer than the cap is drawn smaller rather than
                    // asked for at a size the phone cannot give.
                    val (drawnWidth, drawnHeight) = PdfReader.renderSize(width, page.width, page.height)
                    val bitmap = Bitmap.createBitmap(drawnWidth, drawnHeight, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    page.close()
                    picture = bitmap
                } catch (e: Throwable) {
                    // A page that will not draw stays a white sheet.
                }
            }
            runOnUiThread {
                pending.remove(index)
                val done = picture ?: return@runOnUiThread
                if (done.width != expectedWidth(index)) return@runOnUiThread
                cache.put(index, done)
                for (i in 0 until list.childCount) {
                    val view = list.getChildAt(i) as? ImageView ?: continue
                    if (view.tag == index) view.setImageBitmap(done)
                }
            }
        }
    }

    /** Go to a page by its number. */
    private fun askPage() {
        if (sizes.isEmpty()) return
        val sheet = Panel.sheet(this)
        sheet.title("Go to page (1 to " + sizes.size + ")")
        val field = sheet.input("Page number", "") { typed -> goToPage(typed) }
        field.inputType = android.text.InputType.TYPE_CLASS_NUMBER
        sheet.row("Go") { goToPage(field.text.toString()) }
        sheet.show()
        field.requestFocus()
    }

    private fun goToPage(typed: String) {
        val n = PdfReader.pageFor(typed, sizes.size)
        if (n == null) {
            Toast.makeText(this, Lang.t("There is no page " + typed.trim()), Toast.LENGTH_SHORT).show()
            return
        }
        list.setSelection(n)
        counter.text = PdfReader.counter(n, sizes.size)
    }

    /**
     * Searches the words of every page. Android reads the text of a PDF from
     * Android 15 on; before that there is nothing to search with, and he is
     * told so rather than shown nothing.
     */
    private fun askSearch() {
        if (sizes.isEmpty()) return
        if (android.os.Build.VERSION.SDK_INT < 35) {
            Toast.makeText(this, Lang.t("Searching a PDF's words needs Android 15 or later"), Toast.LENGTH_LONG).show()
            askPage()
            return
        }
        val sheet = Panel.sheet(this)
        sheet.title("Search in this document")
        val field = sheet.input("Words to find", lastSearch) { typed -> search(typed) }
        sheet.row("Search") { search(field.text.toString()) }
        sheet.show()
        field.requestFocus()
    }

    private var lastSearch = ""

    private fun search(typed: String) {
        val query = typed.trim()
        if (query.isEmpty()) return
        lastSearch = query
        Toast.makeText(this, Lang.t("Searching…"), Toast.LENGTH_SHORT).show()
        worker.execute {
            val found = ArrayList<Pair<Int, Int>>()
            val r = renderer
            if (r != null && !closed && android.os.Build.VERSION.SDK_INT >= 35) {
                for (i in 0 until r.pageCount) {
                    if (closed) break
                    try {
                        val page = r.openPage(i)
                        val hits = page.searchText(query).size
                        page.close()
                        if (hits > 0) found.add(i to hits)
                    } catch (e: Throwable) {
                        // A page that will not be read is skipped.
                    }
                }
            }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                if (found.isEmpty()) {
                    Toast.makeText(this, Lang.t("\"" + query + "\" is not in this document"), Toast.LENGTH_LONG).show()
                    return@runOnUiThread
                }
                val sheet = Panel.sheet(this)
                sheet.title("\"" + query + "\" on " + found.size + if (found.size == 1) " page" else " pages")
                found.take(200).forEach { (page, hits) ->
                    sheet.row("Page " + (page + 1), sub = hits.toString() + if (hits == 1) " time" else " times") {
                        list.setSelection(page)
                        counter.text = PdfReader.counter(page, sizes.size)
                    }
                }
                sheet.show()
            }
        }
    }

    /** The screen went away while a link was still arriving: nothing to open. */
    private class Cancelled : Exception()

    private inner class PageAdapter : BaseAdapter() {
        override fun getCount(): Int = if (baseWidth > 0) sizes.size else 0
        override fun getItem(position: Int): Any = position
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val view = (convertView as? ImageView) ?: ImageView(this@PdfActivity).also {
                it.scaleType = ImageView.ScaleType.FIT_XY
                it.setBackgroundColor(Color.WHITE)
            }
            val width = pageWidth() - dp(16)
            val (pw, ph) = sizes[position]
            val lp = AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, PdfReader.heightFor(width, pw, ph) + dp(10))
            view.layoutParams = lp
            view.setPadding(dp(8), dp(5), dp(8), dp(5))
            view.setBackgroundColor(getColor(R.color.bg_default))
            view.tag = position
            markPage(view, position)
            val ready = cache.get(position)
            if (ready != null) {
                view.setImageBitmap(ready)
            } else {
                view.setImageDrawable(android.graphics.drawable.ColorDrawable(Color.WHITE))
                requestPage(position)
            }
            return view
        }
    }

    // ---- zoom -------------------------------------------------------------

    private fun setZoom(target: Float, focusX: Float) {
        val old = zoom
        val next = target.coerceIn(1f, MAX_ZOOM)
        sideways.scaleX = 1f
        sideways.scaleY = 1f
        if (baseWidth <= 0 || kotlin.math.abs(next - old) < 0.01f) return
        val first = list.firstVisiblePosition
        val top = list.getChildAt(0)?.top ?: 0
        val scrollX = sideways.scrollX
        zoom = next
        if (PdfReader.renderWidth(baseWidth, old) != PdfReader.renderWidth(baseWidth, next)) {
            cache.evictAll()
            pending.clear()
        }
        list.forcedWidth = (baseWidth * next).toInt()
        list.requestLayout()
        adapter.notifyDataSetChanged()
        list.setSelectionFromTop(first, (top * next / old).toInt())
        sideways.post { sideways.scrollTo(((scrollX + focusX) * next / old - focusX).toInt(), 0) }
    }

    /** Takes two fingers for itself, to zoom; one finger scrolls the pages as usual. */
    private inner class PinchFrame : FrameLayout(this@PdfActivity) {
        private var pinchZoom = 1f
        private var focusX = 0f

        private val scaler = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                pinchZoom = zoom
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                pinchZoom = (pinchZoom * detector.scaleFactor).coerceIn(1f, MAX_ZOOM)
                focusX = detector.focusX
                // A preview while the fingers move; the pages are laid out again when they lift.
                sideways.pivotX = detector.focusX
                sideways.pivotY = detector.focusY
                sideways.scaleX = pinchZoom / zoom
                sideways.scaleY = pinchZoom / zoom
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                setZoom(pinchZoom, focusX)
            }
        })

        private val taps = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                setZoom(if (zoom > 1.2f) 1f else 2f, e.x)
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                if (android.os.Build.VERSION.SDK_INT < 35) return
                val at = pageAt(e.rawX, e.rawY) ?: return
                // The list lets go of the finger, which now drags the selection.
                val cancel = MotionEvent.obtain(e)
                cancel.action = MotionEvent.ACTION_CANCEL
                super@PinchFrame.dispatchTouchEvent(cancel)
                cancel.recycle()
                selecting = true
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                beginSelection(at)
            }
        })

        /** True while a held finger is choosing text, after a long press on a page. */
        var selecting = false

        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            if (selecting) {
                when (ev.actionMasked) {
                    MotionEvent.ACTION_MOVE -> pageAt(ev.rawX, ev.rawY, selPage)?.let { extendSelection(it) }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        selecting = false
                        selectionDone()
                    }
                }
                return true
            }
            taps.onTouchEvent(ev)
            return super.dispatchTouchEvent(ev)
        }

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            if (ev.pointerCount > 1) {
                scaler.onTouchEvent(ev)
                return true
            }
            return false
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            scaler.onTouchEvent(event)
            return true
        }
    }

    // ---- choosing text (Android 15 and later) ----------------------------------

    private var selPage = -1
    private var selFrom: android.graphics.Point? = null
    private var selRects: List<android.graphics.RectF> = emptyList()
    private var selText = ""
    private var selBusy = false
    private var selNext: android.graphics.Point? = null
    private var keepSelection = false

    /** The page under a point on the screen, and the point in the page's own units. */
    private fun pageAt(rawX: Float, rawY: Float, only: Int = -1): Pair<Int, android.graphics.Point>? {
        val spot = IntArray(2)
        for (i in 0 until list.childCount) {
            val view = list.getChildAt(i) as? ImageView ?: continue
            val index = view.tag as? Int ?: continue
            if (only >= 0 && index != only) continue
            view.getLocationOnScreen(spot)
            val left = spot[0] + view.paddingLeft
            val top = spot[1] + view.paddingTop
            val w = view.width - view.paddingLeft - view.paddingRight
            val h = view.height - view.paddingTop - view.paddingBottom
            if (w <= 0 || h <= 0) continue
            val inside = rawY >= top && rawY <= top + h
            if (!inside && only < 0) continue
            val (pw, ph) = sizes.getOrNull(index) ?: continue
            val x = ((rawX - left) / w * pw).coerceIn(0f, pw.toFloat())
            val y = ((rawY - top) / h * ph).coerceIn(0f, ph.toFloat())
            return index to android.graphics.Point(x.toInt(), y.toInt())
        }
        return null
    }

    private fun beginSelection(at: Pair<Int, android.graphics.Point>) {
        selPage = at.first
        selFrom = at.second
        select(at.second)
    }

    private fun extendSelection(at: Pair<Int, android.graphics.Point>) {
        if (at.first != selPage) return
        select(at.second)
    }

    /** From where the finger first held to [to]; one at a time, the newest point winning. */
    private fun select(to: android.graphics.Point) {
        if (selBusy) {
            selNext = to
            return
        }
        val from = selFrom ?: return
        val index = selPage
        selBusy = true
        worker.execute {
            var text = ""
            var rects: List<android.graphics.RectF> = emptyList()
            val r = renderer
            if (r != null && !closed && android.os.Build.VERSION.SDK_INT >= 35) {
                try {
                    val page = r.openPage(index)
                    val chosen = page.selectContent(
                        android.graphics.pdf.models.selection.SelectionBoundary(from),
                        android.graphics.pdf.models.selection.SelectionBoundary(to)
                    )
                    val parts = chosen?.selectedTextContents.orEmpty()
                    text = parts.joinToString("") { it.text }
                    rects = parts.flatMap { it.bounds }
                    page.close()
                } catch (e: Throwable) {
                    // A page with no text layer gives nothing to choose.
                }
            }
            runOnUiThread {
                selBusy = false
                if (index != selPage) return@runOnUiThread
                selText = text
                selRects = rects
                refreshMarks()
                selNext?.let { next ->
                    selNext = null
                    select(next)
                }
            }
        }
    }

    private fun selectWholePage() {
        val index = selPage
        worker.execute {
            var text = ""
            var rects: List<android.graphics.RectF> = emptyList()
            val r = renderer
            if (r != null && !closed && android.os.Build.VERSION.SDK_INT >= 35) {
                try {
                    val page = r.openPage(index)
                    val parts = page.textContents
                    text = parts.joinToString("\n") { it.text }
                    rects = parts.flatMap { it.bounds }
                    page.close()
                } catch (e: Throwable) {
                    // Nothing to read on this page.
                }
            }
            runOnUiThread {
                if (index != selPage) return@runOnUiThread
                selText = text
                selRects = rects
                refreshMarks()
                selectionDone()
            }
        }
    }

    /** The finger lifted: what to do with the words chosen. */
    private fun selectionDone() {
        if (selBusy) {
            list.postDelayed({ selectionDone() }, 60)
            return
        }
        val text = selText.trim()
        if (text.isEmpty()) {
            Toast.makeText(this, Lang.t("There is no text to choose here"), Toast.LENGTH_SHORT).show()
            clearSelection()
            return
        }
        val sheet = Panel.sheet(this)
        sheet.row(if (text.length > 140) text.take(140) + "…" else text, sub = Lang.t("Page ") + (selPage + 1))
        sheet.rowIcon("Copy", null, R.drawable.ic_copy) {
            val clip = getSystemService(android.content.ClipboardManager::class.java)
            clip?.setPrimaryClip(android.content.ClipData.newPlainText("PDF", text))
            Toast.makeText(this, Lang.t("Copied"), Toast.LENGTH_SHORT).show()
        }
        sheet.rowIcon("Select the whole page", null, R.drawable.ic_file) {
            keepSelection = true
            selectWholePage()
        }
        sheet.rowIcon("Share", null, R.drawable.ic_share) {
            try {
                startActivity(
                    Intent.createChooser(
                        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null
                    )
                )
            } catch (e: Throwable) {
                // Nothing here takes text.
            }
        }
        sheet.onClosed {
            if (keepSelection) keepSelection = false else clearSelection()
        }
        sheet.show()
    }

    private fun clearSelection() {
        selPage = -1
        selFrom = null
        selRects = emptyList()
        selText = ""
        selNext = null
        refreshMarks()
    }

    private fun refreshMarks() {
        for (i in 0 until list.childCount) {
            val view = list.getChildAt(i) as? ImageView ?: continue
            markPage(view, view.tag as? Int ?: continue)
        }
    }

    /** The chosen words, tinted over the page they are on. */
    private fun markPage(view: ImageView, index: Int) {
        if (index != selPage || selRects.isEmpty()) {
            if (view.foreground != null) view.foreground = null
            return
        }
        val (pw, ph) = sizes.getOrNull(index) ?: return
        val rects = selRects
        val paint = android.graphics.Paint().apply { color = 0x553D8BFF }
        view.foreground = object : android.graphics.drawable.Drawable() {
            override fun draw(canvas: android.graphics.Canvas) {
                val w = (view.width - view.paddingLeft - view.paddingRight).toFloat()
                val h = (view.height - view.paddingTop - view.paddingBottom).toFloat()
                val sx = w / pw
                val sy = h / ph
                rects.forEach { r ->
                    canvas.drawRect(
                        view.paddingLeft + r.left * sx, view.paddingTop + r.top * sy,
                        view.paddingLeft + r.right * sx, view.paddingTop + r.bottom * sy, paint
                    )
                }
            }

            override fun setAlpha(alpha: Int) = Unit
            override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) = Unit
            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
        }
    }

    /** The page list, as wide as the zoom says, inside the sideways scroller. */
    private inner class WideList : ListView(this@PdfActivity) {
        var forcedWidth = 0

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val spec = if (forcedWidth > 0) MeasureSpec.makeMeasureSpec(forcedWidth, MeasureSpec.EXACTLY) else widthMeasureSpec
            super.onMeasure(spec, heightMeasureSpec)
        }
    }

    // ---- the buttons ------------------------------------------------------

    private fun saveToDownloads() {
        val here = localFile
        if (here != null && here.exists() && here.length() > 0) {
            // The bytes are already in Bab's hands: copying them is the only
            // honest way to keep a link that works once.
            saveCopy(here)
            return
        }
        val link = url ?: return
        DownloadService.enqueue(
            this, link, if (name.lowercase().endsWith(".pdf")) name else "$name.pdf", "application/pdf", 0,
            referer = intent.getStringExtra(EXTRA_REFERER),
            agent = intent.getStringExtra(EXTRA_AGENT),
            cookie = intent.getStringExtra(EXTRA_COOKIE),
            pageAgent = intent.getStringExtra(EXTRA_PAGE_AGENT)
        )
        Toast.makeText(this, Lang.t("Added to downloads"), Toast.LENGTH_SHORT).show()
        downloadButton.visibility = View.GONE
    }

    /**
     * Copies the file he is reading into the public Downloads folder. The reader
     * keeps its own copy, so the page on screen does not go blank when it lands.
     */
    private fun saveCopy(source: File) {
        val target = if (name.lowercase().endsWith(".pdf")) name else "$name.pdf"
        downloadButton.visibility = View.GONE
        Toast.makeText(this, Lang.t("Saving…"), Toast.LENGTH_SHORT).show()
        worker.execute {
            var saved: String? = null
            try {
                val copy = File(cacheDir, "saving-" + System.currentTimeMillis() + ".pdf")
                source.inputStream().use { input -> copy.outputStream().use { input.copyTo(it, 64 * 1024) } }
                saved = PublicStorage.save(this, copy, target, "application/pdf")
            } catch (e: Throwable) {
                CrashLog.record(this, "saving a PDF he is reading", e)
            }
            val landed = saved
            runOnUiThread {
                if (landed != null) {
                    Toast.makeText(this, Lang.t("Saved to " + PublicStorage.whereNow(this)), Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this, Lang.t("Bab could not save this one. Open it in another app to keep it."), Toast.LENGTH_LONG).show()
                    downloadButton.visibility = View.VISIBLE
                }
            }
        }
    }

    /** The folders Bab itself opens files from: his Downloads, and Bab's own folder there. */
    private fun readableRoots(): List<String> = listOfNotNull(
        android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)?.absolutePath,
        getExternalFilesDir(null)?.absolutePath
    )

    private fun openElsewhere() {
        try {
            val file = localFile
            val uri = when {
                file != null && file.exists() && file.absolutePath.startsWith(cacheDir.absolutePath) ->
                    FileProvider.getUriForFile(this, "$packageName.files", file)
                sourceUri != null && sourceUri?.scheme == "content" -> sourceUri!!
                file != null && file.exists() -> Uri.fromFile(file)
                else -> {
                    Toast.makeText(this, Lang.t("Wait until the PDF has opened"), Toast.LENGTH_SHORT).show()
                    return
                }
            }
            val intent = Intent(Intent.ACTION_VIEW)
            intent.setDataAndType(uri, "application/pdf")
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(intent, "Open with"))
        } catch (e: Throwable) {
            Toast.makeText(this, Lang.t("No other app can open it"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun nameOf(uri: Uri?): String? {
        if (uri == null) return null
        if (uri.scheme == "content") {
            runCatching {
                contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) return c.getString(0)
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val MAX_ZOOM = 3f
        const val EXTRA_URL = "url"
        const val EXTRA_NAME = "name"
        const val EXTRA_AGENT = "agent"
        const val EXTRA_COOKIE = "cookie"
        const val EXTRA_REFERER = "referer"
        const val EXTRA_PAGE_AGENT = "page_agent"
        const val EXTRA_FROM_BAB = "from_bab"
        const val EXTRA_LOCAL = "local_file"

        /** A saved file, a PDF in Downloads. */
        fun openFile(activity: Activity, target: String, name: String?) {
            val uri = if (target.startsWith("content://")) Uri.parse(target) else Uri.fromFile(File(target))
            val intent = Intent(activity, PdfActivity::class.java)
            intent.data = uri
            intent.putExtra(EXTRA_FROM_BAB, true)
            if (name != null) intent.putExtra(EXTRA_NAME, name)
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            activity.startActivity(intent)
        }
    }
}
