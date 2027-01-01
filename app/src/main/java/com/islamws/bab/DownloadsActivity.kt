package com.islamws.bab

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.io.File
import java.util.Locale

/**
 * The library: everything Bab has been asked to save, with how far along it is.
 * Pause, resume, cancel and open all live on the row's long press.
 *
 * This screen closed the app the moment it opened on his phone, so nothing here
 * is trusted any more. Opening it, filling it, drawing a row and reacting to a
 * tap are each wrapped: a failure puts the reason on the screen and in Settings
 * > Last crash, and the app stays open.
 */
class DownloadsActivity : AppCompatActivity() {

    private companion object {
        val RESUMABLE = setOf(Jobs.PAUSED, Jobs.FAILED, Jobs.QUEUED)
        val PAUSABLE = setOf(Jobs.RUNNING, Jobs.QUEUED)
        const val FILTER_ALL = 0
        const val FILTER_DOWNLOADING = 1
        const val FILTER_FINISHED = 2
        const val FILTER_ERROR = 3
        const val FILTER_PAUSED = 4
    }

    private var db: Db? = null
    private var list: ListView? = null
    private var empty: TextView? = null
    private var adapter: JobAdapter? = null
    private var filters: LinearLayout? = null
    private var filter = FILTER_ALL

    /** The kind of file he is looking at, empty for all kinds. */
    private var category = ""
    private var query = ""
    private var allJobs: List<Job> = emptyList()

    /** The downloads he has picked; picking starts with a long press. */
    private val selection = Selection()
    private var hero: DownloadHero? = null
    private var cards: LinearLayout? = null
    /** Each running download's last reading: bytes, when, and its softened speed. */
    private val readings = HashMap<Long, LongArray>()
    /** The copied link the card offers, by its clipboard time; gone once he answers. */
    private var clipCard: Long = 0L
    private var clipAnswered: Long = -1L
    private var broken = false
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            try {
                reload()
            } catch (e: Throwable) {
                fail(e, "refreshing the list")
            }
            if (!broken) handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            Prefs.init(this)
            db = Db.get(this)
            setContentView(R.layout.activity_downloads)
            findViewById<BackdropView>(R.id.backdrop)?.refresh()
        Night.applyBars(this)
            list = findViewById(R.id.list)
            empty = findViewById(R.id.empty)
            empty?.text = "Nothing downloaded yet. Files Bab saves go to " + PublicStorage.whereNow(this) + " on the phone."
            findViewById<ImageView>(R.id.back)?.setOnClickListener { finish() }
            findViewById<TextView>(R.id.folder)?.setOnClickListener { openFolderApp() }
            filters = findViewById(R.id.filters)
            hero = findViewById(R.id.hero)
            hero?.onBeam = { id -> allJobs.firstOrNull { it.id == id }?.let { showRowMenu(it) } }
            cards = findViewById(R.id.cards)
            findViewById<TextView>(R.id.pauseAll)?.setOnClickListener { toggleAll() }
            findViewById<TextView>(R.id.search)?.setOnClickListener { askForSearch() }
            findViewById<TextView>(R.id.later)?.setOnClickListener { scheduleSheet(null) }
            findViewById<TextView>(R.id.addLink)?.setOnClickListener { addLinkSheet() }
            findViewById<TextView>(R.id.selectAll)?.setOnClickListener { selectAllShown() }
            findViewById<TextView>(R.id.selResume)?.setOnClickListener { resumePicked() }
            findViewById<TextView>(R.id.selPause)?.setOnClickListener { pausePicked() }
            findViewById<TextView>(R.id.selRemove)?.setOnClickListener { removePicked() }
            findViewById<TextView>(R.id.selDelete)?.setOnClickListener { deletePicked() }
            adapter = JobAdapter(ArrayList())
            list?.adapter = adapter
            list?.setOnItemClickListener { _, _, position, _ ->
                try {
                    val job = adapter?.rows?.getOrNull(position)
                    if (job != null) {
                        when {
                            selection.active -> {
                                selection.toggle(job.id)
                                showSelection()
                            }
                            job.status == Jobs.DONE -> open(job)
                            else -> showRowMenu(job)
                        }
                    }
                } catch (e: Throwable) {
                    fail(e, "opening a download")
                }
            }
            // A long press starts picking, the way lists on the phone do; the
            // row's own menu stays on its three dots.
            list?.setOnItemLongClickListener { _, _, position, _ ->
                try {
                    val job = adapter?.rows?.getOrNull(position)
                    if (job != null) {
                        selection.toggle(job.id)
                        showSelection()
                    }
                } catch (e: Throwable) {
                    fail(e, "picking a download")
                }
                true
            }
        } catch (e: Throwable) {
            fail(e, "opening the downloads list")
        }
    }

    override fun onResume() {
        super.onResume()
        if (broken) return
        try {
            reload()
        } catch (e: Throwable) {
            fail(e, "filling the list")
            return
        }
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }

    override fun onDestroy() {
        broken = true
        handler.removeCallbacks(tick)
        super.onDestroy()
    }

    override fun onBackPressed() {
        if (selection.active) {
            selection.clear()
            showSelection()
            return
        }
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    private fun reload() {
        showSpeedChip()
        val rows = db?.jobs() ?: emptyList()
        allJobs = rows
        drawHero(rows)
        drawCards()
        selection.keepOnly(rows.map { it.id })
        val shown = rows.filter { matches(it) }
        adapter?.setRows(shown)
        showSelectionChrome()
        drawFilters(rows)
        empty?.visibility = if (shown.isEmpty()) View.VISIBLE else View.GONE
        empty?.text = if (rows.isEmpty()) {
            "Nothing downloaded yet. Files Bab saves go to " + PublicStorage.whereNow(this) + " on the phone."
        } else {
            "Nothing in this filter."
        }
    }

    // ------------------------------------------------------------ the prism

    /** The speed, and a beam for each running download. */
    private fun drawHero(rows: List<Job>) {
        val view = hero ?: return
        try {
            val now = System.currentTimeMillis()
            val running = rows.filter { it.status == Jobs.RUNNING }
            readings.keys.retainAll(running.map { it.id }.toSet())
            var total = 0L
            val beams = running.take(6).map { job ->
                val last = readings[job.id]
                val speed = if (last == null) 0L else Beams.smooth(last[2], last[0], job.done, now - last[1])
                if (last == null || now - last[1] >= 700) readings[job.id] = longArrayOf(job.done, now, speed)
                total += speed
                val fraction = if (job.total > 0) job.done.toFloat() / job.total else -1f
                val parts = ArrayList<String>()
                if (job.total > 0) parts.add(((job.done * 100) / job.total).toString() + "%")
                if (speed > 0) parts.add(Beams.speed(speed))
                DownloadHero.Beam(
                    job.id, Urls.displayName(job.name, Urls.host(job.url)), fraction,
                    parts.joinToString(" · "), Beams.color(job.id)
                )
            }
            if (beams.isEmpty() || selection.active) {
                view.visibility = View.GONE
                return
            }
            view.visibility = View.VISIBLE
            view.show(beams, Beams.speed(total), Beams.line(running.size, network()) { Lang.t(it) })
        } catch (e: Throwable) {
            view.visibility = View.GONE
        }
    }

    private fun network(): String? = try {
        val cm = getSystemService(android.net.ConnectivityManager::class.java)
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        when {
            caps == null -> null
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> Lang.t("Mobile data")
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> null
        }
    } catch (e: Throwable) {
        null
    }

    // ------------------------------------------------------------ cards

    /** One card at a time: the phone's stop first, then a copied link. */
    private fun drawCards() {
        val box = cards ?: return
        val want = when {
            selection.active -> null
            MakerStop.pending(this) -> "maker"
            clipCard != 0L && clipCard != clipAnswered -> "clip"
            else -> null
        }
        if (box.tag == want) return
        box.tag = want
        box.removeAllViews()
        when (want) {
            "maker" -> box.addView(card(
                R.drawable.ic_bolt, "Downloads were stopped", MakerStop.advice(),
                "Got it", { MakerStop.close(this); drawCards() },
                "Open settings", { MakerStop.open(this); MakerStop.close(this); drawCards() }
            ))
            "clip" -> box.addView(card(
                R.drawable.ic_link, "A link is copied", "Add it to the downloads?",
                "Not now", { clipAnswered = clipCard; drawCards() },
                "Add it", { clipAnswered = clipCard; drawCards(); addLinkSheet() }
            ))
        }
    }

    private fun card(
        icon: Int, title: String, text: String,
        no: String, onNo: () -> Unit,
        yes: String, onYes: () -> Unit
    ): View {
        val dp = resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_row_card)
            setPadding(px(16), px(14), px(16), px(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(px(12), px(4), px(12), px(8)) }
        }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
        head.addView(ImageView(this).apply {
            setImageResource(icon)
            imageTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.accent))
            layoutParams = LinearLayout.LayoutParams(px(20), px(20)).apply { marginEnd = px(10) }
        })
        head.addView(TextView(this).apply {
            this.text = Lang.t(title)
            setTextColor(getColor(R.color.text_primary))
            textSize = 15f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        card.addView(head)
        card.addView(TextView(this).apply {
            this.text = Lang.t(text)
            setTextColor(getColor(R.color.text_secondary))
            textSize = 13f
            setPadding(0, px(6), 0, px(4))
        })
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.END }
        fun button(label: String, strong: Boolean, act: () -> Unit) = TextView(this).apply {
            this.text = Lang.t(label)
            setTextColor(getColor(if (strong) R.color.accent else R.color.text_secondary))
            textSize = 14f
            if (strong) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(px(12), px(10), px(12), px(10))
            setOnClickListener { act() }
        }
        buttons.addView(button(no, false, onNo))
        buttons.addView(button(yes, true, onYes))
        card.addView(buttons)
        return card
    }

    /**
     * A copied link, seen without reading the clipboard where the phone can
     * tell from its description: reading it shows the system's note, so it is
     * read only when he says "Add it".
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        try {
            val clipboard = getSystemService(android.content.ClipboardManager::class.java) ?: return
            val description = clipboard.primaryClipDescription ?: return
            val stamp = if (android.os.Build.VERSION.SDK_INT >= 26) description.timestamp else 1L
            val link = if (android.os.Build.VERSION.SDK_INT >= 31) {
                description.classificationStatus == android.content.ClipDescription.CLASSIFICATION_COMPLETE &&
                    description.getConfidenceScore(android.view.textclassifier.TextClassifier.TYPE_URL) >= 0.5f
            } else {
                // Before Android 12 reading it shows nothing.
                clipboard.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()?.trim()
                    ?.let { it.startsWith("http://") || it.startsWith("https://") } == true
            }
            clipCard = if (link) stamp else 0L
            drawCards()
        } catch (e: Throwable) {
            // No card, nothing else.
        }
    }

    // ------------------------------------------------------------ picking

    /** The rows in front of him now, in this filter and search. */
    private fun shownIds(): List<Long> = adapter?.rows?.map { it.id } ?: emptyList()

    private fun picked(): List<Job> = allJobs.filter { selection.contains(it.id) }

    /** " · 1.2 GB": what the chosen downloads come to together. */
    private fun pickedSize(): String {
        val bytes = picked().sumOf { maxOf(it.total, it.done).coerceAtLeast(0L) }
        return if (bytes > 0) "  ·  " + ShadeCard.bytes(bytes) else ""
    }

    /** The header and the bar follow the pick; the rows redraw with their marks. */
    private fun showSelection() {
        showSelectionChrome()
        adapter?.notifyDataSetChanged()
    }

    private fun showSelectionChrome() {
        val picking = selection.active
        findViewById<TextView>(R.id.title)?.text =
            if (picking) getString(R.string.downloads_selected_count, selection.size) + pickedSize()
            else getString(R.string.downloads_title)
        findViewById<View>(R.id.pauseAll)?.visibility = if (picking) View.GONE else View.VISIBLE
        findViewById<View>(R.id.later)?.visibility = if (picking) View.GONE else View.VISIBLE
        findViewById<View>(R.id.search)?.visibility = if (picking) View.GONE else View.VISIBLE
        findViewById<View>(R.id.folder)?.visibility = if (picking) View.GONE else View.VISIBLE
        findViewById<TextView>(R.id.selectAll)?.text = when {
            !picking -> getString(R.string.downloads_select)
            selection.allOf(shownIds()) -> getString(R.string.downloads_none)
            else -> getString(R.string.downloads_all)
        }
        findViewById<View>(R.id.selectionBar)?.visibility = if (picking) View.VISIBLE else View.GONE
        val jobs = if (picking) picked() else emptyList()
        findViewById<View>(R.id.selResume)?.isEnabled = jobs.any { it.status in RESUMABLE }
        findViewById<View>(R.id.selResume)?.alpha = if (jobs.any { it.status in RESUMABLE }) 1f else 0.35f
        findViewById<View>(R.id.selPause)?.isEnabled = jobs.any { it.status in PAUSABLE }
        findViewById<View>(R.id.selPause)?.alpha = if (jobs.any { it.status in PAUSABLE }) 1f else 0.35f
    }

    /** "Select" starts picking with everything shown; "All" and "None" then switch it. */
    private fun selectAllShown() {
        try {
            val shown = shownIds()
            if (shown.isEmpty()) {
                toast("Nothing in this filter to select")
                return
            }
            selection.toggleAll(shown)
            showSelection()
        } catch (e: Throwable) {
            fail(e, "selecting everything")
        }
    }

    private fun endPicking() {
        selection.clear()
        reload()
        showSelection()
    }

    private fun resumePicked() {
        try {
            val jobs = picked().filter { it.status in RESUMABLE }
            jobs.forEach { DownloadService.resume(this, it.id) }
            toast(countText(jobs.size) + " resumed")
            endPicking()
        } catch (e: Throwable) {
            fail(e, "resuming the selected downloads")
        }
    }

    private fun pausePicked() {
        try {
            val jobs = picked().filter { it.status in PAUSABLE }
            jobs.forEach { DownloadService.pause(this, it.id) }
            toast(countText(jobs.size) + " paused")
            endPicking()
        } catch (e: Throwable) {
            fail(e, "pausing the selected downloads")
        }
    }

    /** Off the list; finished files stay on the phone, unfinished ones are stopped first. */
    private fun removePicked() {
        try {
            val jobs = picked()
            if (jobs.isEmpty()) return
            jobs.forEach { job ->
                if (job.status != Jobs.DONE) DownloadService.cancel(this, job.id)
                db?.deleteJob(job.id)
            }
            toast(countText(jobs.size) + " removed from the list")
            endPicking()
        } catch (e: Throwable) {
            fail(e, "removing the selected downloads")
        }
    }

    /** Asks first: the saved files themselves go, not only the rows. */
    private fun deletePicked() {
        try {
            val jobs = picked()
            if (jobs.isEmpty()) return
            val files = jobs.count { it.status == Jobs.DONE }
            val sheet = Panel.sheet(this).title("Delete " + countText(jobs.size) + "?")
            sheet.row(
                "Delete",
                sub = if (files > 0) {
                    "$files saved " + (if (files == 1) "file is" else "files are") + " deleted from the phone; the rest are stopped"
                } else {
                    "They are stopped and removed from the list"
                }
            ) {
                var failed = 0
                jobs.forEach { job ->
                    if (job.status == Jobs.DONE) {
                        if (!deleteSavedFile(job)) failed++
                    } else {
                        DownloadService.cancel(this, job.id)
                    }
                    db?.deleteJob(job.id)
                }
                toast(if (failed == 0) countText(jobs.size) + " deleted" else "$failed could not be deleted from the phone")
                endPicking()
            }
            sheet.row("Keep them") {}
            sheet.show()
        } catch (e: Throwable) {
            fail(e, "deleting the selected downloads")
        }
    }

    private fun countText(n: Int): String = if (n == 1) "1 download" else "$n downloads"

    /** Pauses everything that is going, or puts everything paused back in the queue. */
    private fun toggleAll() {
        try {
            val anyRunning = allJobs.any { it.status == Jobs.RUNNING || it.status == Jobs.QUEUED }
            if (anyRunning) {
                DownloadService.pauseAll(this)
                toast("All paused")
            } else {
                DownloadService.resumeAll(this)
                toast("All resumed")
            }
            reload()
        } catch (e: Throwable) {
            fail(e, "pausing or resuming everything")
        }
    }

    /** How many queued downloads are in front of this one. */
    private fun aheadOf(job: Job): Int {
        if (job.status != Jobs.QUEUED) return 0
        val queued = allJobs.filter { it.status == Jobs.QUEUED }.sortedBy { it.created }
        return queued.indexOfFirst { it.id == job.id }.coerceAtLeast(0)
    }

    /**
     * The whole exchange, in one card: the address as it was given, the address
     * as it went on the wire, the answer, and the start of what the server said.
     * A refusal with no reason on screen is what made this take three rounds.
     */
    private fun showRequest(job: Job) {
        val sheet = Panel.sheet(this)
        sheet.title("What Bab sent")
        sheet.row("The address", sub = job.url) {
            copy(job.url)
            toast("Copied")
        }
        val sent = job.sentUrl ?: Urls.encodedRequest(job.url)
        sheet.row(
            "On the wire",
            sub = if (sent == job.url) "The same, unchanged" else sent
        ) {
            copy(sent)
            toast("Copied")
        }
        sheet.row(
            "The answer",
            sub = when {
                job.statusCode > 0 -> job.statusCode.toString()
                job.status == Jobs.DONE -> "200"
                else -> "No answer was recorded"
            }
        ) {}
        val mint = job.mint
        if (!mint.isNullOrBlank()) {
            sheet.row("How Bab got this address", sub = mint) { copy(mint); toast("Copied") }
        }
        val page = job.pageAgent
        if (!page.isNullOrBlank()) {
            sheet.row(
                "The page was loaded with",
                sub = page
            ) { copy(page); toast("Copied") }
        }
        val headers = job.reqHeaders
        if (!headers.isNullOrBlank()) {
            sheet.title("How it asked")
            headers.split("\n").forEach { line ->
                sheet.row(line, sub = null) { copy(line) }
            }
        }
        val body = job.bodySnippet
        if (!body.isNullOrBlank()) {
            sheet.title("What the server said")
            sheet.row(body.take(300), sub = null) { copy(body) }
        }
        sheet.show()
    }

    /** Every time he set, in one list, each one taken back with a tap. */
    private fun showScheduled() {
        val sheet = Panel.sheet(this)
        sheet.title("Set to start later")
        val items = Schedules.all(this)
        if (items.isEmpty()) {
            sheet.row("Nothing set", sub = "Use Later to pick a time") {}
        }
        items.forEach { item ->
            val what = if (item.kind == Schedules.KIND_QUEUE) "The whole queue" else Urls.displayName(item.label, null)
            sheet.row(what, sub = atText(item.at) + "   ·   tap to clear") {
                Schedules.remove(this, item.kind, item.jobId)
                Scheduler.reschedule(this)
                reload()
                toast("Cleared")
            }
        }
        sheet.show()
    }

    /** A search over the names and the sites, on top of the filter. */
    private fun askForSearch() {
        try {
            val sheet = Panel.sheet(this).title("Search the downloads")
            sheet.input("Part of a name or a site", query) { typed ->
                query = typed.trim()
                reload()
            }
            if (query.isNotEmpty()) {
                sheet.row("Clear the search") {
                    query = ""
                    reload()
                }
            }
            sheet.show()
        } catch (e: Throwable) {
            fail(e, "searching the downloads")
        }
    }

    private fun matchesQuery(job: Job): Boolean {
        if (query.isEmpty()) return true
        val needle = query.lowercase()
        return Urls.readableName(job.name).lowercase().contains(needle) ||
            Urls.host(job.url).lowercase().contains(needle)
    }

    private fun matches(job: Job): Boolean {
        if (!matchesQuery(job)) return false
        if (category.isNotEmpty() && JobText.category(job) != category) return false
        return when (filter) {
            FILTER_DOWNLOADING -> job.status == Jobs.RUNNING || job.status == Jobs.QUEUED
            FILTER_FINISHED -> job.status == Jobs.DONE
            FILTER_ERROR -> job.status == Jobs.FAILED
            FILTER_PAUSED -> job.status == Jobs.PAUSED
            else -> true
        }
    }

    /** The filters across the top, each with how many rows are in it. */
    private fun drawFilters(all: List<Job>) {
        val bar = filters ?: return
        bar.removeAllViews()
        val options = listOf(
            Triple(FILTER_ALL, "All", all.size),
            Triple(FILTER_DOWNLOADING, "Downloading", all.count { it.status == Jobs.RUNNING }),
            Triple(FILTER_FINISHED, "Finished", all.count { it.status == Jobs.DONE }),
            Triple(FILTER_ERROR, "Error", all.count { it.status == Jobs.FAILED }),
            Triple(FILTER_PAUSED, "Paused", all.count { it.status == Jobs.PAUSED })
        )
        options.forEach { option ->
            val chip = TextView(this)
            chip.text = option.second + " (" + option.third + ")"
            chip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
            chip.isClickable = true
            chip.gravity = Gravity.CENTER
            chip.setPadding(dp(14), dp(8), dp(14), dp(8))
            if (filter == option.first) {
                chip.setBackgroundResource(R.drawable.bg_filter_on)
                chip.setTextColor(getColor(R.color.bg_default))
            } else {
                chip.setBackgroundResource(R.drawable.bg_filter_off)
                chip.setTextColor(getColor(R.color.text_primary))
            }
            val params = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            params.marginEnd = dp(8)
            chip.layoutParams = params
            chip.setOnClickListener {
                filter = option.first
                try {
                    reload()
                } catch (e: Throwable) {
                    fail(e, "changing the filter")
                }
            }
            bar.addView(chip)
        }

        // Then the kinds, with how many of each, so a long list can be narrowed
        // to the videos or the archives in one tap.
        val kinds = all.groupBy { JobText.category(it) }
            .mapValues { it.value.size }
            .toList()
            .sortedByDescending { it.second }
        kinds.forEach { (name, count) ->
            if (count == 0) return@forEach
            val chip = TextView(this)
            chip.text = name + " (" + count + ")"
            chip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
            chip.isClickable = true
            chip.gravity = Gravity.CENTER
            chip.setPadding(dp(14), dp(8), dp(14), dp(8))
            if (category == name) {
                chip.setBackgroundResource(R.drawable.bg_filter_on)
                chip.setTextColor(getColor(R.color.bg_default))
            } else {
                chip.setBackgroundResource(R.drawable.bg_filter_off)
                chip.setTextColor(getColor(R.color.text_primary))
            }
            val params = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            params.marginEnd = dp(8)
            chip.layoutParams = params
            chip.setOnClickListener {
                category = if (category == name) "" else name
                reload()
            }
            bar.addView(chip)
        }

        // And the times he set, so they can be seen and taken back from one place.
        val scheduled = Schedules.all(this)
        if (scheduled.isNotEmpty()) {
            val chip = TextView(this)
            chip.text = "Scheduled (" + scheduled.size + ")"
            chip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
            chip.isClickable = true
            chip.gravity = Gravity.CENTER
            chip.setPadding(dp(14), dp(8), dp(14), dp(8))
            chip.setBackgroundResource(R.drawable.bg_filter_off)
            chip.setTextColor(getColor(R.color.accent))
            val params = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            params.marginEnd = dp(8)
            chip.layoutParams = params
            chip.setOnClickListener { showScheduled() }
            bar.addView(chip)
        }
    }

    /** A failure stays on this screen instead of closing the app. */
    private fun fail(e: Throwable, label: String) {
        CrashLog.record(this, label, e)
        if (broken) return
        broken = true
        handler.removeCallbacks(tick)
        showBroken(label, e)
    }

    private fun showBroken(label: String, e: Throwable) {
        try {
            val reason = e.message ?: e.javaClass.simpleName
            val box = LinearLayout(this)
            box.orientation = LinearLayout.VERTICAL
            box.gravity = Gravity.CENTER
            box.setBackgroundColor(getColor(R.color.bg_default))
            box.setPadding(dp(28), dp(28), dp(28), dp(28))

            val title = TextView(this)
            title.text = "The downloads list could not open"
            title.setTextColor(getColor(R.color.text_primary))
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            title.gravity = Gravity.CENTER
            box.addView(title)

            val why = TextView(this)
            why.text = label + ": " + reason
            why.setTextColor(getColor(R.color.text_secondary))
            why.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            why.gravity = Gravity.CENTER
            why.setPadding(0, dp(10), 0, dp(16))
            box.addView(why)

            val copy = TextView(this)
            copy.text = "Copy the reason"
            copy.setTextColor(getColor(R.color.accent))
            copy.gravity = Gravity.CENTER
            copy.setPadding(dp(12), dp(12), dp(12), dp(12))
            copy.setOnClickListener {
                try {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val text = label + ": " + reason + "\n\n" + CrashLog.last(this).orEmpty()
                    clipboard.setPrimaryClip(ClipData.newPlainText("Bab", text))
                    toast("Copied")
                } catch (ignored: Throwable) {
                    toast("Could not copy")
                }
            }
            box.addView(copy)

            val close = TextView(this)
            close.text = "Close"
            close.setTextColor(getColor(R.color.accent))
            close.gravity = Gravity.CENTER
            close.setPadding(dp(12), dp(12), dp(12), dp(12))
            close.setOnClickListener { finish() }
            box.addView(close)

            setContentView(box)
        } catch (ignored: Throwable) {
            finish()
        }
    }

    /**
     * Everything a download needs, in one sheet over the list: the address, the
     * page it came from, the name it will take, the room there is for it, where
     * it will land, and whether to wait for Wi-Fi.
     *
     * It is the same glass panel as every other sheet in the app, so the page
     * behind it stays visible through it.
     */
    private fun addLinkSheet() {
        val sheet = Panel.sheet(this).grouped()
        sheet.bigTitle("Add link")

        val field = field("Paste one address, or several, one per line. pic[01-20].jpg adds twenty", 2)
        importInto = field
        try {
            val clip = getSystemService(android.content.ClipboardManager::class.java)
                ?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
            if (!clip.isNullOrBlank() && clip.startsWith("http")) field.setText(clip)
        } catch (e: Throwable) {
            // Nothing on the clipboard is not a problem.
        }
        val linkCard = Grouped.Card(this, dividers = false)
        linkCard.add(boxed(field))
        linkCard.add(
            actions(
                "Paste" to {
                    try {
                        val clip = getSystemService(android.content.ClipboardManager::class.java)
                            ?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
                        if (clip.isNullOrBlank()) toast("Nothing to paste") else field.setText(clip)
                    } catch (e: Throwable) {
                        toast("Nothing to paste")
                    }
                },
                "From a site" to {
                    startActivity(
                        android.content.Intent(this, GrabberActivity::class.java)
                            .putExtra(GrabberActivity.EXTRA_URL, field.text?.toString()?.trim().orEmpty())
                    )
                },
                "From a file" to {
                    try {
                        pickLinkFile.launch(arrayOf("text/plain", "text/*", "*/*"))
                    } catch (e: Throwable) {
                        toast("No file app answered")
                    }
                },
                "Copy" to {
                    try {
                        getSystemService(android.content.ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("link", field.text?.toString().orEmpty()))
                        toast("Copied")
                    } catch (e: Throwable) {
                        toast("Could not copy")
                    }
                },
                "Share" to {
                    val text = field.text?.toString().orEmpty()
                    if (text.isBlank()) {
                        toast("Nothing to share")
                    } else {
                        try {
                            startActivity(
                                Intent.createChooser(
                                    Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text),
                                    "Share the link"
                                )
                            )
                        } catch (e: Throwable) {
                            toast("Nothing answered")
                        }
                    }
                }
            )
        )

        val understood = TextView(this)
        understood.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        understood.setTextColor(getColor(R.color.text_secondary))
        understood.setPadding(dp(20), dp(2), dp(20), dp(14))
        linkCard.add(understood)
        sheet.view(linkCard.view.also { it.layoutParams = linkCard.params() })

        // The page he started from: the referer a hotlink-protected server asks
        // for, and the same one the downloader already sends.
        val referrer = field("Leave empty if not sure", 1)
        val pageCard = Grouped.Card(this, dividers = false)
        pageCard.add(caption("Page it came from (referrer)"))
        pageCard.add(boxed(referrer))
        sheet.view(pageCard.view.also { it.layoutParams = pageCard.params() })

        val nameRow = LinearLayout(this)
        nameRow.orientation = LinearLayout.HORIZONTAL
        nameRow.setPadding(dp(14), dp(4), dp(14), dp(14))
        val name = field("File name", 1)
        val ending = field("Extension", 1)
        val nameParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f)
        nameParams.marginEnd = dp(8)
        nameRow.addView(name, nameParams)
        nameRow.addView(ending, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val nameCard = Grouped.Card(this, dividers = false)
        nameCard.add(caption("Save as"))
        nameCard.add(nameRow)
        sheet.view(nameCard.view.also { it.layoutParams = nameCard.params() })

        // Where it goes: the room there is, the folder (tap to change it), and Wi-Fi.
        val placeCard = Grouped.Card(this)
        val storageRow = Grouped.row(this, R.drawable.ic_storage, "Storage", sub = "…")
        val sizeLine = storageRow.findViewWithTag<TextView>(Grouped.SUB)
        placeCard.add(storageRow)
        placeCard.add(
            Grouped.row(this, R.drawable.ic_folder, "Save to", sub = folderPath()) {
                try {
                    pickSaveFolder.launch(null)
                } catch (e: Throwable) {
                    toast("No folder picker answered")
                }
            }
        )
        placeCard.add(
            Grouped.switchRow(
                this, R.drawable.ic_wifi, "Wi-Fi only", "Waits for Wi-Fi, then starts by itself", Prefs.wifiOnly
            ) { checked -> Prefs.wifiOnly = checked }
        )
        sheet.view(placeCard.view.also { it.layoutParams = placeCard.params() })

        val known = try {
            (db?.jobs()?.map { it.url } ?: emptyList()) + Prefs.lastTabs.split("\n")
        } catch (e: Throwable) {
            emptyList()
        }
        fun read() = PasteLinks.read(field.text?.toString(), known)

        // One address can be measured before it starts; a batch cannot, and says
        // nothing rather than guessing.
        fun measure() {
            val found = read()
            val single = found.links.singleOrNull()
            sizeLine.text = storageLine(0).removePrefix("Storage: ")
            if (single == null) return
            val agent = Prefs.pageAgent.takeIf { it.isNotBlank() }
            Thread {
                val size = try {
                    LinkSniffer.probe(single, agent).size
                } catch (e: Throwable) {
                    0L
                }
                if (size > 0) runOnUiThread { sizeLine.text = storageLine(size).removePrefix("Storage: ") }
            }.start()
        }

        fun fillNames() {
            val found = read()
            val single = found.links.singleOrNull()
            // A name belongs to one file: a batch keeps each link's own name.
            nameRow.visibility = if (single == null && found.links.size > 1) View.GONE else View.VISIBLE
            if (single != null) {
                val suggested = Urls.fileNameFrom(single, null, null)
                name.setText(suggested.substringBeforeLast('.', suggested))
                ending.setText(suggested.substringAfterLast('.', ""))
            }
        }

        var typed = 0L
        field.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(text: android.text.Editable?) {
                val found = read()
                understood.text = if (found.links.isEmpty()) {
                    "Nothing to add yet"
                } else {
                    PasteLinks.summary(found) + "\n" + found.links.take(4).joinToString("\n") { url ->
                        Urls.displayName(Urls.fileNameFrom(url, null, null), Urls.host(url))
                    }
                }
                // A name and a size are only worth asking about once he stops
                // typing, so a half-typed address is never measured.
                typed++
                val mine = typed
                Handler(Looper.getMainLooper()).postDelayed({
                    if (mine == typed) {
                        fillNames()
                        measure()
                    }
                }, 600)
            }
            override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
            override fun onTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
        })
        understood.text = "Nothing to add yet"
        fillNames()
        measure()

        val add = TextView(this)
        add.text = "Add"
        add.gravity = Gravity.CENTER
        add.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        add.setTypeface(add.typeface, android.graphics.Typeface.BOLD)
        add.setTextColor(getColor(R.color.on_accent))
        add.setBackgroundResource(R.drawable.bg_button_pill)
        val addParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54))
        addParams.setMargins(dp(16), dp(8), dp(16), dp(2))
        add.layoutParams = addParams
        sheet.view(add)
        val cancel = TextView(this)
        cancel.text = "Cancel"
        cancel.gravity = Gravity.CENTER
        cancel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        cancel.setTextColor(getColor(R.color.accent))
        cancel.setPadding(0, dp(14), 0, dp(10))
        cancel.setOnClickListener { sheet.dismiss() }
        sheet.view(cancel)
        add.setOnClickListener addClick@{
            val found = read()
            if (found.links.isEmpty()) {
                toast("Nothing to add")
                return@addClick
            }
            val single = found.links.singleOrNull()
            val typedName = if (single != null) {
                SaveAs.name(name.text?.toString(), ending.text?.toString())
            } else {
                null
            }
            queueLinks(found.links, referrer.text?.toString()?.trim(), typedName)
            sheet.dismiss()
        }
        sheet.show()
    }

    /** A plain text box in the sheet's own hand. */
    private fun field(hint: String, lines: Int): android.widget.EditText {
        val edit = android.widget.EditText(this)
        edit.hint = hint
        edit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        edit.setMinLines(lines)
        edit.setMaxLines(lines + 2)
        edit.setPadding(dp(14), dp(12), dp(14), dp(12))
        edit.setBackgroundResource(R.drawable.bg_group_field)
        edit.setTextColor(getColor(R.color.text_primary))
        edit.setHintTextColor(getColor(R.color.text_secondary))
        return edit
    }

    /** A field inside a card, with room around it. */
    private fun boxed(field: View): View {
        val box = android.widget.FrameLayout(this)
        box.setPadding(dp(14), dp(14), dp(14), dp(4))
        box.addView(field)
        return box
    }

    /** A quiet heading over a field. */
    private fun caption(text: String): TextView {
        val label = TextView(this)
        label.text = text
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        label.setTextColor(getColor(R.color.text_secondary))
        label.setPadding(dp(18), dp(14), dp(18), 0)
        return label
    }

    /** The small actions beside the address field. */
    private fun actions(vararg pairs: Pair<String, () -> Unit>): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(dp(14), dp(6), dp(14), dp(8))
        pairs.forEach { (label, run) ->
            val button = TextView(this)
            button.text = label
            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            button.setTextColor(getColor(R.color.accent))
            button.gravity = Gravity.CENTER
            button.setPadding(dp(16), dp(8), dp(16), dp(8))
            button.setBackgroundResource(R.drawable.bg_chip)
            button.setOnClickListener { run() }
            val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            params.marginEnd = dp(8)
            row.addView(button, params)
        }
        return row
    }

    /** The room there is, and how much of it is free, with the file's own size when known. */
    private fun storageLine(estimate: Long): String {
        val free: Long
        val total: Long
        try {
            val stat = android.os.StatFs(android.os.Environment.getExternalStorageDirectory().absolutePath)
            free = stat.availableBytes
            total = stat.totalBytes
        } catch (e: Throwable) {
            return if (estimate > 0) "The file is about " + JobText.size(estimate) else "Storage: unknown"
        }
        if (total <= 0) return if (estimate > 0) "The file is about " + JobText.size(estimate) else "Storage: unknown"
        val share = free * 100 / total
        val base = "Storage: " + JobText.size(free) + " free of " + JobText.size(total) + " (" + share + "% free)"
        return if (estimate > 0) base + "\nThe file is about " + JobText.size(estimate) else base
    }

    /** Where a finished file will land, in words he can act on. */
    private fun folderPath(): String {
        val chosen = Prefs.saveFolder
        if (chosen.isEmpty()) return "Downloads/Bab, in the folder for the file's kind"
        return try {
            val uri = Uri.parse(chosen)
            android.provider.DocumentsContract.getTreeDocumentId(uri) ?: chosen
        } catch (e: Throwable) {
            chosen
        }
    }

    /** The Add link box a picked list of links goes into. */
    private var importInto: android.widget.EditText? = null

    /** A text file of links (one a line, as Bab exports them) fills the Add link box. */
    private val pickLinkFile =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@registerForActivityResult
            try {
                val text = contentResolver.openInputStream(uri)?.use { it.readBytes().take(2_000_000).toByteArray().toString(Charsets.UTF_8) }
                val links = LinkList.read(text)
                if (links.isEmpty()) toast("That file has no links") else importInto?.setText(links.joinToString("\n"))
            } catch (e: Throwable) {
                CrashLog.record(this, "reading a list of links", e)
                toast("Bab could not read that file")
            }
        }

    private val pickSaveFolder =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                try {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                } catch (e: Throwable) {
                    CrashLog.record(this, "keeping the chosen folder", e)
                }
                Prefs.saveFolder = uri.toString()
                toast("Downloads go to the folder you picked")
            }
        }

    /**
     * Each address is queued on its own: a file goes straight to the downloader,
     * a page goes through the same sniffer the browser uses, and a page with
     * nothing on it says so on its own line instead of failing the paste.
     */
    private fun queueLinks(links: List<String>, referer: String? = null, name: String? = null) {
        // The name the last page was loaded with, so a pasted link is asked for
        // the way the browser would ask.
        val agent = Prefs.pageAgent.takeIf { it.isNotBlank() }
        // A TikTok post is not a file and not a page to sniff: what it offers is
        // read first, so he chooses before anything is downloaded.
        val posts = links.filter { TikTok.isPost(it) }
        if (posts.isNotEmpty()) {
            if (posts.size > 1) toast("TikTok links are chosen one at a time")
            tiktokSheet(posts.first())
            links.filter { !TikTok.isPost(it) }.takeIf { it.isNotEmpty() }?.let { rest ->
                queueFiles(rest, agent, referer, name)
            }
            return
        }
        // A YouTube address is not a file and not a page to sniff either: the
        // player gives a plain request no address, so the sound is read in the
        // page's own browser first and he is shown what it found.
        val videos = links.filter { YouTube.isVideo(it) }
        if (videos.isNotEmpty()) {
            if (videos.size > 1) toast("YouTube links are chosen one at a time")
            YouTubeAsk.offer(this, videos.first())
            val rest = links.filter { !YouTube.isVideo(it) }
            if (rest.isNotEmpty()) queueLinks(rest, referer, name)
            return
        }
        queueFiles(links, agent, referer, name)
    }

    /** The posts whose choices are being read, so a slow page cannot double up. */
    private val readingPost = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * Reads the post the way the browser would read it, with the same identity
     * and cookies, and then shows what it offers.
     */
    private fun tiktokSheet(url: String) {
        if (!readingPost.compareAndSet(false, true)) return
        toast("Reading the post…")
        // The post is read by a page Bab itself loads, the way he reads it: a
        // plain request to TikTok answers a wall, a real browser answers the post.
        TikTokWeb.read(this, url) { seen, read ->
            // Written down whether it worked or not: a wall on his phone is only
            // diagnosable from what the page actually was.
            if (seen != null) Prefs.tiktokLast = seen.record
            // Telling a dead link from a check costs one more request, and a
            // request never runs on the thread that draws the screen.
            Thread {
                val reason = TikTok.why(seen, read) { TikTok.exists(seen?.url ?: url) }
                runOnUiThread {
                    readingPost.set(false)
                    showTikTokChoices(url, seen, reason)
                }
            }.start()
        }
    }

    private fun showTikTokChoices(url: String, seen: TikTok.Seen?, read: TikTok.Read?) {
        when (read) {
            null -> toast(TikTok.NOT_A_POST)
            is TikTok.Read.Refused -> toast(read.reason)
            is TikTok.Read.Found -> {
                val post = read.post
                val options = TikTokAsk.options(post)
                if (options.isEmpty()) {
                    toast("This post had nothing to save")
                    return
                }
                // The post's own address and the cookies its page set: the media
                // servers ask for both before they will serve the film.
                val referer = seen?.url ?: url
                // The cookies the browser itself holds: the media servers ask
                // for them before they will serve the film.
                val cookie = pageCookies(TikTok.HOME) ?: pageCookies(referer)
                val id = TikTok.postId(referer) ?: "post"
                val only = TikTokAsk.only(post)
                if (only != null) {
                    // One thing on offer: say what it is and go, no sheet.
                    chooseTikTok(id, cookie, referer, post, only)
                    return
                }
                val sheet = Panel.sheet(this)
                sheet.title(if (post.onlyWatermarked) "Only with the watermark" else "What to save")
                options.forEachIndexed { index, option ->
                    // The first row is the best copy without a watermark: the
                    // default he gets if he takes the marked one.
                    sheet.row(option.label, option.detail, if (index == 0) "Best" else null) {
                        chooseTikTok(id, cookie, referer, post, option)
                    }
                }
                sheet.show()
            }
        }
    }

    /** What the browser itself holds for an address, so a post is read as the page would be. */
    private fun pageCookies(url: String): String? = try {
        android.webkit.CookieManager.getInstance().getCookie(url)?.takeIf { it.isNotBlank() }
    } catch (e: Throwable) {
        null
    }

    /** Queues the one thing he chose, with the identity, cookies and referer TikTok asks for. */
    private fun chooseTikTok(id: String, cookie: String?, referer: String, post: TikTok.Post, option: TikTokAsk.Option) {
        // The name the post page was read with, and the post itself as referer:
        // TikTok's media servers refuse a request without either.
        val agent = TikTok.DESKTOP
        val mime = TikTokAsk.mime(option)
        var trouble: String? = null
        try {
            when (option.kind) {
                TikTokAsk.Kind.PHOTOS -> post.photos.forEachIndexed { index, photo ->
                    trouble = DownloadService.enqueue(
                        this, photo, TikTokAsk.fileName(id, option, index), mime, 0, referer, agent, cookie
                    ) ?: trouble
                }
                else -> {
                    val url = option.url ?: post.copies.firstOrNull()?.url
                    if (url == null) {
                        trouble = "That copy had no address on the page"
                    } else {
                        trouble = DownloadService.enqueue(
                            this,
                            url,
                            TikTokAsk.fileName(id, option),
                            mime,
                            0,
                            referer,
                            agent,
                            cookie,
                            remux = if (option.kind == TikTokAsk.Kind.AUDIO) Remux.SOUND else null
                        )
                    }
                }
            }
        } catch (e: Throwable) {
            trouble = e.message ?: e.javaClass.simpleName
            CrashLog.record(this, "queueing a TikTok post", e)
        }
        reload()
        toast(trouble ?: TikTokAsk.said(option, post.photos.size))
    }

    private fun queueFiles(links: List<String>, agent: String?, referer: String? = null, typedName: String? = null) {
        var queued = 0
        var failed = 0
        links.forEach { url ->
            try {
                if (LinkSniffer.isDownloadable(url) || LinkSniffer.isStream(url)) {
                    // His own name when he typed one, otherwise the one the
                    // address suggests.
                    val name = typedName ?: Urls.fileNameFrom(url, null, null)
                    DownloadService.enqueue(this, url, name, null, 0, referer, agent)
                    queued++
                } else {
                    val found = PageLinks.find(url, agent)
                    if (found == null) {
                        failed++
                    } else {
                        DownloadService.enqueue(
                            this, found, typedName ?: Urls.fileNameFrom(found, null, null), null, 0, referer, agent
                        )
                        queued++
                    }
                }
            } catch (e: Throwable) {
                failed++
                CrashLog.record(this, "queueing a pasted link", e)
            }
        }
        reload()
        toast(
            when {
                queued == 0 -> "Nothing was added"
                failed == 0 -> "Added " + queued + " to the list"
                else -> "Added " + queued + ", and " + failed + " had nothing to download"
            }
        )
    }

    private fun openFolderApp() {
        try {
            startActivity(Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS))
        } catch (e: Throwable) {
            toast("No file app answered")
        }
    }

    private fun open(job: Job) {
        try {
            val target = job.target
            if (target != null && Archives.isArchive(job.name, job.mime)) {
                // An archive is Bab's own to show: the list inside, extract, install.
                val intent = Intent(this, ArchiveActivity::class.java)
                intent.putExtra("name", job.name)
                intent.putExtra("target", target)
                intent.putExtra("mime", job.mime)
                startActivity(intent)
                return
            }
            if (target != null && Prefs.pdfInBab && PdfReader.isPdf(job.name, job.mime)) {
                PdfActivity.openFile(this, target, job.name)
                return
            }
            if (target != null && Markdown.isMarkdown(job.name, job.mime)) {
                // A .md file reads formatted in Bab, as a PDF does.
                val uri = if (target.startsWith("content://")) Uri.parse(target) else Uri.fromFile(File(target))
                startActivity(Intent(this, MarkdownActivity::class.java).setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                return
            }
            if (target != null && target.startsWith("content://")) {
                val intent = Intent(Intent.ACTION_VIEW)
                intent.setDataAndType(Uri.parse(target), job.mime ?: "*/*")
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                startActivity(intent)
                return
            }
            if (target != null && File(target).exists()) {
                val intent = Intent(Intent.ACTION_VIEW)
                intent.setDataAndType(Uri.fromFile(File(target)), job.mime ?: "*/*")
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                startActivity(intent)
                return
            }
            toast("The file is in " + PublicStorage.whereNow(this))
        } catch (e: Throwable) {
            toast("No app can open that file")
        }
    }

    /**
     * Everything a download can do, on the app's own panel with the app's own
     * icons. A finished row opens the file on a plain tap; this is where the
     * rest lives, from the three dots on the row or a long press on it.
     */
    /**
     * A time for this download, or for the whole queue, to start by itself. The
     * list of what is already set is here too, with a way to take it back.
     */
    private fun scheduleSheet(job: Job?) {
        try {
            val kind = if (job == null) Schedules.KIND_QUEUE else Schedules.KIND_JOB
            val id = job?.id ?: 0L
            val sheet = Panel.sheet(this)
            sheet.title(if (job == null) "Start the queue later" else "Start this later")
            val now = System.currentTimeMillis()
            val choices = listOf(
                "In 15 minutes" to now + 15 * 60_000L,
                "In 30 minutes" to now + 30 * 60_000L,
                "In an hour" to now + 60 * 60_000L,
                "In three hours" to now + 3 * 60 * 60_000L,
                "Tomorrow morning at 7" to tomorrowAtSeven()
            )
            choices.forEach { (label, at) ->
                sheet.row(label, sub = atText(at)) {
                    Schedules.put(this, Schedules.Item(at, kind, id, job?.name ?: "the whole queue"))
                    Scheduler.reschedule(this)
                    toast("Set for " + atText(at))
                }
            }
            if (job == null) {
                val stop = Schedules.all(this).firstOrNull { it.kind == Schedules.KIND_STOP }
                sheet.row("Stop the queue later", sub = stop?.let { "Stops at " + atText(it.at) } ?: "Pause everything at a time you pick") { stopSheet() }
            }
            val set = Schedules.all(this).filter { it.kind == kind && it.jobId == id }
            if (set.isNotEmpty()) {
                set.forEach { item ->
                    sheet.row("Set for " + atText(item.at), sub = "Tap to clear it") {
                        Schedules.remove(this, item.kind, item.jobId)
                        Scheduler.reschedule(this)
                        toast("Cleared")
                    }
                }
            }
            sheet.show()
        } catch (e: Throwable) {
            CrashLog.record(this, "setting a start time", e)
            toast("Bab could not set that time")
        }
    }

    private fun speedText(kb: Int): String = if (kb >= 1024 && kb % 1024 == 0) (kb / 1024).toString() + " MB/s" else kb.toString() + " KB/s"

    /** A ceiling for one file alone, on top of the one for everything. */
    /**
     * A new address for a download that stopped: the same size carries on
     * from the bytes already here, another size asks before starting over.
     */
    private fun clipSheet(job: Job) {
        toast("Reading the stream…")
        Thread {
            val length = streamLength(job)
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                val now = StreamClip.get(this, job.id)
                val sheet = Panel.sheet(this).title("Download a part only")
                sheet.row(
                    if (length > 0) Lang.t("Length: ") + StreamClip.format(length) else "The stream does not say how long it is",
                    sub = "Type the start and the end, like 1:30 - 4:00"
                )
                sheet.input("1:30 - 4:00", now?.let { StreamClip.format(it.start) + " - " + StreamClip.format(it.end) } ?: "") { typed ->
                    val span = StreamClip.span(typed)
                    when {
                        span == null -> toast("Write it like 1:30 - 4:00")
                        length > 0 && span.start >= length -> toast("That starts after the stream ends")
                        else -> {
                            StreamClip.save(this, job.id, span)
                            toast(Lang.t("Only this part will be downloaded: ") + StreamClip.label(span))
                            if (job.status != Jobs.QUEUED) DownloadService.resume(this, job.id)
                            reload()
                        }
                    }
                }
                sheet.row("It may start a few seconds before the time chosen, where the stream's piece begins")
                if (now != null) {
                    sheet.row("The whole stream again") {
                        StreamClip.clear(this, job.id)
                        toast("The whole stream will be downloaded")
                        reload()
                    }
                }
                sheet.show()
            }
        }.start()
    }

    /** How long the stream plays, from its playlist (the best quality's, for a master list). */
    private fun streamLength(job: Job): Double = try {
        var url = job.url
        var text = LinkSniffer.fetchText(url, job.agent, job.cookie)
        if (text != null && StreamPlaylist.isMaster(text)) {
            val variant = StreamPlaylist.choose(StreamPlaylist.parseMaster(text)).first
            url = variant?.let { java.net.URL(java.net.URL(url), it.uri).toString() } ?: url
            text = variant?.let { LinkSniffer.fetchText(url, job.agent, job.cookie) }
        }
        text?.let { StreamClip.length(StreamPlaylist.parts(it)) } ?: 0.0
    } catch (e: Throwable) {
        0.0
    }

    private fun changeLinkSheet(job: Job) {
        val sheet = Panel.sheet(this).title("Change the download link")
        sheet.row(job.name, sub = Urls.pretty(job.url))
        sheet.input("Paste the new link", "") { typed ->
            val url = typed.trim()
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                toast("That is not a link")
                return@input
            }
            toast("Checking the new link…")
            val app = applicationContext
            Thread {
                val size = LinkProbe.size(app, url, job.agent ?: Prefs.pageAgent, job.cookie)
                runOnUiThread {
                    if (isFinishing) return@runOnUiThread
                    when (LinkProbe.verdict(job.total, size)) {
                        LinkProbe.Verdict.NO_ANSWER -> toast("The new link did not answer with a file")
                        LinkProbe.Verdict.SAME_FILE -> {
                            db?.setJobUrl(job.id, url, if (size > 0) size else job.total)
                            Validators.clear(this, job.id)
                            DownloadService.resume(this, job.id)
                            reload()
                            toast("New link set, carrying on from where it stopped")
                        }
                        LinkProbe.Verdict.OTHER_SIZE -> {
                            val ask = Panel.sheet(this).title("This link is another size")
                            ask.row(
                                "Start over with it",
                                sub = JobText.size(job.total) + " before, " + JobText.size(size) + " now: what arrived does not fit"
                            ) {
                                db?.setJobUrl(job.id, url, size)
                                db?.saveParts(job.id, emptyList())
                                db?.setJobProgress(job.id, 0L, size)
                                Validators.clear(this, job.id)
                                DownloadService.resume(this, job.id)
                                reload()
                            }
                            ask.row("Keep the old link") {}
                            ask.show()
                        }
                    }
                }
            }.start()
        }
        sheet.show()
    }

    /** A chip by the title while a speed limit is on, so a slow list is not a mystery. */
    private fun showSpeedChip() {
        try {
            val title = findViewById<TextView>(R.id.title) ?: return
            val row = title.parent as? LinearLayout ?: return
            var chip = row.findViewWithTag<TextView>("speedChip")
            val kb = Prefs.maxSpeedKb
            if (kb <= 0) {
                chip?.visibility = View.GONE
                return
            }
            if (chip == null) {
                chip = TextView(this)
                chip.tag = "speedChip"
                chip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11f)
                chip.setTextColor(getColor(R.color.accent))
                chip.setBackgroundResource(R.drawable.bg_chip)
                val pad = (8 * resources.displayMetrics.density).toInt()
                chip.setPadding(pad, pad / 2, pad, pad / 2)
                chip.setOnClickListener { startActivity(android.content.Intent(this, SettingsActivity::class.java)) }
                row.addView(chip, row.indexOfChild(title) + 1)
            }
            chip.text = "⚡ " + speedText(kb)
            chip.contentDescription = "Speed limit on: " + speedText(kb)
            chip.visibility = View.VISIBLE
        } catch (e: Throwable) {
            // Only the reminder is missing.
        }
    }

    private fun jobSpeedSheet(job: Job) {
        val sheet = Panel.sheet(this).title("Speed for this file")
        val now = Prefs.jobSpeedKb(job.id)
        listOf(0, 128, 256, 512, 1024, 2048).forEach { kb ->
            sheet.row(
                if (kb == 0) "No limit of its own" else speedText(kb),
                sub = if (now == kb) "Used" else null
            ) {
                Prefs.setJobSpeedKb(job.id, kb)
                toast(if (kb == 0) "This file follows the general limit" else "This file: at most " + speedText(kb))
                reload()
            }
        }
        sheet.show()
    }

    /**
     * A time for the whole queue to stop by itself: whatever is going pauses,
     * nothing is deleted, and every file can be resumed.
     */
    private fun stopSheet() {
        try {
            val sheet = Panel.sheet(this).title("Stop the queue later")
            val now = System.currentTimeMillis()
            listOf(
                "In an hour" to now + 60 * 60_000L,
                "In two hours" to now + 2 * 60 * 60_000L,
                "In three hours" to now + 3 * 60 * 60_000L,
                "At 7 in the morning" to nextAt(7),
                "At 8 in the morning" to nextAt(8)
            ).forEach { (label, at) ->
                sheet.row(label, sub = atText(at)) { setStop(at) }
            }
            sheet.row("Pick a time") {
                val c = java.util.Calendar.getInstance()
                android.app.TimePickerDialog(this, { _, hour, minute ->
                    setStop(nextAt(hour, minute))
                }, c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE), true).show()
            }
            Schedules.all(this).filter { it.kind == Schedules.KIND_STOP }.forEach { item ->
                sheet.row("Stops at " + atText(item.at), sub = "Tap to clear it") {
                    Schedules.remove(this, Schedules.KIND_STOP, 0L)
                    Scheduler.reschedule(this)
                    toast("Cleared")
                }
            }
            sheet.show()
        } catch (e: Throwable) {
            CrashLog.record(this, "setting a stop time", e)
            toast("Bab could not set that time")
        }
    }

    private fun setStop(at: Long) {
        Schedules.put(this, Schedules.Item(at, Schedules.KIND_STOP, 0L, "stop the queue"))
        Scheduler.reschedule(this)
        toast("The queue stops at " + atText(at))
    }

    /** The next time the clock reads this, today or tomorrow. */
    private fun nextAt(hour: Int, minute: Int = 0): Long {
        val c = java.util.Calendar.getInstance()
        c.set(java.util.Calendar.HOUR_OF_DAY, hour)
        c.set(java.util.Calendar.MINUTE, minute)
        c.set(java.util.Calendar.SECOND, 0)
        c.set(java.util.Calendar.MILLISECOND, 0)
        if (c.timeInMillis <= System.currentTimeMillis()) c.add(java.util.Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    /** Tomorrow at seven in the morning, in his own time zone. */
    private fun tomorrowAtSeven(): Long {
        val calendar = java.util.Calendar.getInstance()
        calendar.add(java.util.Calendar.DAY_OF_YEAR, 1)
        calendar.set(java.util.Calendar.HOUR_OF_DAY, 7)
        calendar.set(java.util.Calendar.MINUTE, 0)
        calendar.set(java.util.Calendar.SECOND, 0)
        calendar.set(java.util.Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    private fun atText(at: Long): String =
        java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.getDefault()).format(java.util.Date(at))

    /** The shortcuts for a file that is on the phone. */
    private fun doneTiles(job: Job): List<Panel.Tile> = listOf(
        Panel.Tile("Open", R.drawable.ic_forward) { open(job) },
        Panel.Tile("Share", R.drawable.ic_share) { share(job) },
        Panel.Tile("Other app", R.drawable.ic_external, "Open in another app") { openExternal(job) },
        Panel.Tile("Copy link", R.drawable.ic_copy, "Copy the link") { copy(job.url) }
    )

    /** The shortcuts for one still coming down, waiting, paused or stopped. */
    private fun waitingTiles(job: Job): List<Panel.Tile> {
        val go = when (job.status) {
            Jobs.RUNNING -> Panel.Tile("Pause", R.drawable.ic_pause) {
                DownloadService.pause(this, job.id)
                reload()
            }
            Jobs.PAUSED -> resumeTile(job, "Resume", R.drawable.ic_play)
            Jobs.QUEUED -> resumeTile(job, "Start now", R.drawable.ic_play)
            Jobs.FAILED -> resumeTile(job, "Try again", R.drawable.ic_retry)
            else -> null
        }
        val own = Prefs.jobSpeedKb(job.id)
        return listOfNotNull(
            go,
            Panel.Tile("Later", R.drawable.ic_history, "Start it later") { scheduleSheet(job) },
            // A limit he set for this file shows on the tile itself.
            Panel.Tile(if (own > 0) speedText(own) else "Speed", R.drawable.ic_bolt, "Speed for this file") {
                jobSpeedSheet(job)
            },
            Panel.Tile("Copy link", R.drawable.ic_copy, "Copy the link") { copy(job.url) }
        )
    }

    private fun resumeTile(job: Job, label: String, icon: Int) = Panel.Tile(label, icon) {
        DownloadService.resume(this, job.id)
        reload()
    }

    private fun showRowMenu(job: Job) {
        try {
            val sheet = Panel.sheet(this)
            val done = job.status == Jobs.DONE
            val times = JobTimes.lines(
                job.created, JobTimes.started(this, job.id), JobTimes.finished(this, job.id)
            ) { at ->
                android.text.format.DateUtils.formatDateTime(
                    this, at,
                    android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_SHOW_TIME or
                        android.text.format.DateUtils.FORMAT_ABBREV_MONTH
                )
            }
            // What went wrong comes before when it happened.
            val lines = listOfNotNull(job.error?.takeIf { job.status == Jobs.FAILED && it.isNotBlank() }) + times
            sheet.header(
                Urls.displayName(job.name, Urls.host(job.url)),
                lines.joinToString("\n").ifEmpty { null },
                iconRes = if (done) R.drawable.ic_file else R.drawable.ic_download
            )
            sheet.tiles(if (done) doneTiles(job) else waitingTiles(job))
            if (done) {
                val medioraPkg = if (job.target != null && MedioraHandoff.canHandle(job.name, job.mime)) {
                    MedioraHandoff.resolvePackage(this)
                } else null
                if (medioraPkg != null) {
                    sheet.rowIcon("Open in Mediora", null, R.drawable.ic_external) {
                        openInMediora(job, medioraPkg)
                    }
                }
                sheet.rowIcon("Start it later", null, R.drawable.ic_history) { scheduleSheet(job) }
                // The only way to ask for a file he already has: Bab will not
                // ask him about it again by itself.
                sheet.rowIcon("Download it again", "Saves a second copy", R.drawable.ic_download) {
                    // The same page context the first attempt had.
                    DownloadService.enqueue(
                        this, job.url, job.name, job.mime, 0,
                        referer = job.referer, agent = job.agent, cookie = job.cookie
                    )
                    toast("Added to downloads")
                }
            }
            if (job.status == Jobs.QUEUED || job.status == Jobs.PAUSED) {
                sheet.rowIcon("Download this first", "Ahead of everything else waiting", R.drawable.ic_play) {
                    db?.setJobPriorityFirst(job.id)
                    toast("This one goes first")
                    reload()
                }
            }
            if (job.status != Jobs.DONE && job.status != Jobs.RUNNING && LinkSniffer.isStream(job.url) &&
                !job.url.substringBefore('?').lowercase().endsWith(".mpd")
            ) {
                val clip = StreamClip.get(this, job.id)
                sheet.rowIcon(
                    "Download a part only",
                    clip?.let { StreamClip.label(it) } ?: "Choose where it starts and ends",
                    R.drawable.ic_play
                ) { clipSheet(job) }
            }
            if (job.status == Jobs.PAUSED || job.status == Jobs.FAILED || job.status == Jobs.QUEUED) {
                sheet.rowIcon(
                    "Change the download link",
                    "A new link to the same file carries on from where it stopped",
                    R.drawable.ic_link
                ) { changeLinkSheet(job) }
            }
            sheet.gap()
            if (done) {
                sheet.rowIcon(
                    "SHA-256 fingerprint",
                    job.sha256?.take(16)?.plus("…") ?: "Tap to work it out",
                    R.drawable.ic_file
                ) { showFingerprint(job) }
            }
            sheet.rowIcon("What Bab sent", "The address, the answer and its reason", R.drawable.ic_globe) {
                showRequest(job)
            }
            sheet.rowIcon("Where it went", JobText.location(job, PublicStorage.whereNow(this)), R.drawable.ic_folder) { showPath(job) }
            sheet.gap()
            if (!done) {
                sheet.rowIcon("Cancel this download", null, R.drawable.ic_close, danger = true) {
                    DownloadService.cancel(this, job.id)
                    reload()
                }
            } else {
                sheet.rowIcon("Delete the file from the phone", "Also removes it from this list", R.drawable.ic_delete, danger = true) {
                    deleteFile(job)
                }
            }
            sheet.rowIcon(
                "Remove from the list",
                if (done) "Leaves the file on the phone" else null,
                if (done) R.drawable.ic_close else R.drawable.ic_delete,
                danger = true
            ) {
                db?.deleteJob(job.id)
                reload()
            }
            sheet.show()
        } catch (e: Throwable) {
            fail(e, "opening a download's menu")
        }
    }

    /**
     * The finished file's SHA-256, to copy and compare with what a site
     * publishes. New downloads carry it from completion; an older file is
     * read once here, off the main thread, and remembered.
     */
    private fun showFingerprint(job: Job) {
        val known = job.sha256
        if (!known.isNullOrBlank()) {
            val sheet = Panel.sheet(this).title("SHA-256 fingerprint")
            sheet.row(known, sub = "Tap to copy") { copy(known) }
            sheet.row("Compare with the site's fingerprint", sub = "Paste the MD5, SHA-1 or SHA-256 it shows") { compareSheet(job.copy(sha256 = known)) }
            sheet.row("MD5", sub = "Tap to work it out") { otherDigest(job, "MD5", null) }
            sheet.show()
            return
        }
        toast("Working out the fingerprint…")
        Thread {
            val hash = try {
                val target = job.target
                when {
                    target == null -> null
                    target.startsWith("content://") ->
                        contentResolver.openInputStream(Uri.parse(target))?.let { Fingerprint.sha256(it) }
                    else -> Fingerprint.sha256(File(target))
                }
            } catch (e: Throwable) {
                null
            }
            runOnUiThread {
                if (hash == null) {
                    toast("Bab could not read the file to fingerprint it")
                } else {
                    db?.setJobSha256(job.id, hash)
                    showFingerprint(job.copy(sha256 = hash))
                    reload()
                }
            }
        }.start()
    }

    /** He pastes what the download page publishes, and Bab says whether this file is that file. */
    private fun compareSheet(job: Job) {
        val sheet = Panel.sheet(this).title("Compare fingerprints")
        var typed: android.widget.EditText? = null
        typed = sheet.input("Paste the fingerprint from the site", "") { text -> checkAgainst(job, text) }
        sheet.row("Paste") {
            try {
                val clip = getSystemService(android.content.ClipboardManager::class.java)
                    ?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
                if (clip.isNullOrBlank()) toast("Nothing to paste") else typed?.setText(clip.trim())
            } catch (e: Throwable) {
                toast("Nothing to paste")
            }
        }
        sheet.row("Compare") {
            sheet.dismiss()
            checkAgainst(job, typed?.text?.toString().orEmpty())
        }
        sheet.show()
    }

    private fun checkAgainst(job: Job, text: String) {
        val algorithm = Fingerprint.algorithmFor(text)
        if (algorithm == null) {
            toast("That is not an MD5, SHA-1 or SHA-256 fingerprint")
            return
        }
        val known = job.sha256
        if (algorithm == "SHA-256" && !known.isNullOrBlank()) {
            verdict(Fingerprint.matches(text, known), algorithm)
            return
        }
        otherDigest(job, algorithm, text)
    }

    /** Works out another fingerprint off the main thread; with [against], compares it. */
    private fun otherDigest(job: Job, algorithm: String, against: String?) {
        toast("Working out the " + algorithm + "…")
        Thread {
            val hash = try {
                val target = job.target
                when {
                    target == null -> null
                    target.startsWith("content://") ->
                        contentResolver.openInputStream(Uri.parse(target))?.let { Fingerprint.digest(it, algorithm) }
                    else -> Fingerprint.digest(File(target), algorithm)
                }
            } catch (e: Throwable) {
                null
            }
            runOnUiThread {
                when {
                    hash == null -> toast("Bab could not read the file to fingerprint it")
                    against != null -> verdict(Fingerprint.matches(against, hash), algorithm)
                    else -> {
                        val sheet = Panel.sheet(this).title(algorithm + " fingerprint")
                        sheet.row(hash, sub = "Tap to copy") { copy(hash) }
                        sheet.show()
                    }
                }
            }
        }.start()
    }

    private fun verdict(same: Boolean, algorithm: String) {
        val sheet = Panel.sheet(this).title(if (same) "The fingerprints match" else "The fingerprints do not match")
        sheet.row(
            if (same) "This is the file the site published ($algorithm)."
            else "The file is not the one the site published: it may be incomplete or changed. Download it again.",
        ) {}
        sheet.show()
    }

    /** The full place the file went, with a copy button for when he needs it elsewhere. */
    private fun showPath(job: Job) {
        try {
            val sheet = Panel.sheet(this).title("Where it went")
            sheet.row(JobText.location(job, PublicStorage.whereNow(this)), sub = if (job.target == null) null else "Tap to copy") {
                copy(JobText.location(job, PublicStorage.whereNow(this)))
            }
            sheet.show()
        } catch (e: Throwable) {
            fail(e, "showing where a download went")
        }
    }

    private fun openInMediora(job: Job, pkg: String) {
        try {
            val target = job.target ?: return
            val intent = MedioraHandoff.viewIntent(this, pkg, target, job.mime)
            if (intent != null) {
                startActivity(intent)
                return
            }
        } catch (_: Throwable) {
            // Fall through to the normal chooser below.
        }
        openExternal(job)
    }

    private fun openExternal(job: Job) {
        try {
            val target = job.target
            val intent = Intent(Intent.ACTION_VIEW)
            when {
                target != null && target.startsWith("content://") -> {
                    intent.setDataAndType(Uri.parse(target), job.mime ?: "*/*")
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                target != null -> {
                    intent.setDataAndType(Uri.fromFile(File(target)), job.mime ?: "*/*")
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                else -> {
                    toast("The file is in " + PublicStorage.whereNow(this))
                    return
                }
            }
            startActivity(Intent.createChooser(intent, "Open with"))
        } catch (e: Throwable) {
            toast("No app can open that file")
        }
    }

    private fun share(job: Job) {
        try {
            val target = job.target
            val intent = Intent(Intent.ACTION_SEND)
            intent.type = job.mime ?: "*/*"
            when {
                target != null && target.startsWith("content://") -> {
                    intent.putExtra(Intent.EXTRA_STREAM, Uri.parse(target))
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                target != null -> {
                    intent.putExtra(Intent.EXTRA_STREAM, Uri.fromFile(File(target)))
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                else -> intent.type = "text/plain"
            }
            intent.putExtra(Intent.EXTRA_TEXT, Urls.readableName(job.name) + "\n" + job.url)
            startActivity(Intent.createChooser(intent, "Share"))
        } catch (e: Throwable) {
            toast("Nothing answered to share it")
        }
    }

    /** The saved file itself; true when it is gone, or was never there. */
    private fun deleteSavedFile(job: Job): Boolean {
        return try {
            val target = job.target
            if (target != null && target.startsWith("content://")) {
                contentResolver.delete(Uri.parse(target), null, null)
            } else if (target != null) {
                val file = File(target)
                if (file.exists()) file.delete() else true
            } else {
                true
            }
            true
        } catch (e: Throwable) {
            CrashLog.record(this, "deleting a downloaded file", e)
            false
        }
    }

    /** Deletes the saved file itself, then the row that pointed at it. */
    private fun deleteFile(job: Job) {
        try {
            val target = job.target
            if (target != null && target.startsWith("content://")) {
                contentResolver.delete(Uri.parse(target), null, null)
            } else if (target != null) {
                File(target).delete()
            }
            db?.deleteJob(job.id)
            reload()
            toast("Deleted")
        } catch (e: Throwable) {
            CrashLog.record(this, "deleting a downloaded file", e)
            toast("Bab could not delete the file")
        }
    }

    private fun copy(text: String) {
        try {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Bab", text))
            toast("Copied")
        } catch (e: Throwable) {
            toast("Could not copy")
        }
    }

    private fun toast(text: String) {
        try {
            Toast.makeText(this, Lang.t(text), Toast.LENGTH_SHORT).show()
        } catch (ignored: Throwable) {
            // A toast is never worth a crash.
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    /**
     * The piece map under the bar: one segment per connection's piece, as
     * wide as its share of the file and as bright as it is done.
     */
    private fun drawPieceMap(row: View, job: Job) {
        val map = row.findViewById<LinearLayout>(R.id.rowPieces) ?: return
        val parts = if (job.status == Jobs.DONE || job.total <= 0) emptyList()
            else db?.parts(job.id) ?: emptyList()
        val segments = PieceMap.segments(parts, job.total)
        if (segments.size < 2) {
            map.visibility = View.GONE
            map.removeAllViews()
            return
        }
        map.visibility = View.VISIBLE
        map.removeAllViews()
        val accent = getColor(R.color.accent)
        val track = getColor(R.color.text_secondary)
        segments.forEachIndexed { index, segment ->
            val cell = View(this)
            val alpha = (40 + (segment.fraction * 215).toInt()).coerceIn(40, 255)
            cell.setBackgroundColor(
                androidx.core.graphics.ColorUtils.setAlphaComponent(
                    if (segment.fraction > 0f) accent else track, alpha
                )
            )
            val params = LinearLayout.LayoutParams(0, dp(6), segment.weight)
            if (index < segments.size - 1) params.marginEnd = dp(1)
            map.addView(cell, params)
        }
    }

    private inner class JobAdapter(val rows: ArrayList<Job>) : BaseAdapter() {

        fun setRows(newRows: List<Job>) {
            rows.clear()
            rows.addAll(newRows)
            notifyDataSetChanged()
        }

        override fun getCount(): Int = rows.size

        override fun getItem(position: Int): Job? = rows.getOrNull(position)

        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val row = convertView ?: try {
                layoutInflater.inflate(R.layout.row_job, parent, false)
            } catch (e: Throwable) {
                CrashLog.record(this@DownloadsActivity, "building a download row", e)
                return TextView(this@DownloadsActivity)
            }
            try {
                val job = rows.getOrNull(position) ?: return row
                row.findViewById<TextView>(R.id.rowTitle)?.apply {
                    text = Urls.displayName(job.name, Urls.host(job.url))
                    textDirection = View.TEXT_DIRECTION_FIRST_STRONG
                    textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                }
                row.findViewById<TextView>(R.id.rowSubtitle)?.text =
                    JobText.state(job, DownloadService.connectionsFor(job.id), aheadOf(job), DownloadService.whyOne(job.id))
                row.findViewById<ImageView>(R.id.rowMore)?.setOnClickListener { showRowMenu(job) }
                val chosen = selection.contains(job.id)
                row.setBackgroundResource(if (chosen) R.drawable.bg_row_card_selected else R.drawable.bg_row_card)
                val typeIcon = row.findViewById<ImageView>(R.id.rowType)
                typeIcon?.setImageResource(if (chosen) R.drawable.ic_check else JobText.iconFor(job))
                (typeIcon?.parent as? View)?.setBackgroundResource(
                    if (chosen) R.drawable.bg_icon_tile_on else R.drawable.bg_icon_tile
                )
                typeIcon?.imageTintList = android.content.res.ColorStateList.valueOf(
                    getColor(if (chosen) android.R.color.white else R.color.accent)
                )
                row.findViewById<TextView>(R.id.rowState)?.text = JobText.stateWord(job)
                row.findViewById<TextView>(R.id.rowTime)?.text = JobText.timeText(job)
                val action = row.findViewById<ImageView>(R.id.rowAction)
                if (action != null) {
                    when (job.status) {
                        Jobs.RUNNING -> {
                            action.visibility = View.VISIBLE
                            action.setImageResource(R.drawable.ic_pause)
                            action.contentDescription = "Pause"
                            action.setOnClickListener {
                                DownloadService.pause(this@DownloadsActivity, job.id)
                                reload()
                            }
                        }
                        Jobs.PAUSED, Jobs.FAILED, Jobs.QUEUED -> {
                            action.visibility = View.VISIBLE
                            action.setImageResource(R.drawable.ic_play)
                            action.contentDescription = "Resume"
                            action.setOnClickListener {
                                DownloadService.resume(this@DownloadsActivity, job.id)
                                reload()
                            }
                        }
                        else -> action.visibility = View.GONE
                    }
                }
                val bar = row.findViewById<ProgressBar>(R.id.rowProgress)
                if (bar != null) {
                    // The download's own colour, as beside the prism and in the shade.
                    bar.progressTintList = android.content.res.ColorStateList.valueOf(
                        if (job.status == Jobs.RUNNING) Beams.color(job.id) else getColor(R.color.accent)
                    )
                    if (job.status == Jobs.RUNNING && job.total > 0) {
                        bar.visibility = View.VISIBLE
                        bar.isIndeterminate = false
                        bar.progress = ((job.done * 100) / job.total).toInt()
                    } else if (job.status == Jobs.RUNNING) {
                        bar.visibility = View.VISIBLE
                        bar.isIndeterminate = true
                    } else if (job.status == Jobs.DONE) {
                        bar.visibility = View.GONE
                    } else {
                        bar.visibility = View.VISIBLE
                        bar.isIndeterminate = false
                        bar.progress = if (job.total > 0) ((job.done * 100) / job.total).toInt() else 0
                    }
                }
                drawPieceMap(row, job)
            } catch (e: Throwable) {
                CrashLog.record(this@DownloadsActivity, "drawing a download row", e)
            }
            return row
        }
    }
}
