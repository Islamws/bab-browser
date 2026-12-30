package com.islamws.bab

import android.app.Activity
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.net.HttpURLConnection

/**
 * "Grab files from a site": walks a site's pages from one address, as far as
 * he says, and lists the files they point to, so he ticks what he wants and
 * it all goes to Downloads. Pages are asked for one at a time, slowly, with
 * the browser's own cookies, the way he would open them himself.
 */
class GrabberActivity : Activity() {

    private lateinit var container: LinearLayout
    private var card: Grouped.Card? = null

    private var address = ""
    private var depth = 1
    private val kinds = LinkedHashSet(Crawler.KINDS)
    private var typed = ""
    private var otherSites = false

    @Volatile private var running = false
    @Volatile private var stopAsked = false
    private var pagesSeen = 0
    private val found = LinkedHashMap<String, String>()
    private val picked = LinkedHashSet<String>()
    private var statusLine: TextView? = null
    private var addressBox: EditText? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        setContentView(R.layout.activity_settings)
        container = findViewById(R.id.settingsList)
        findViewById<ImageView>(R.id.back)?.setOnClickListener { finish() }
        findViewById<TextView>(R.id.screenTitle)?.let {
            it.text = "Grab files from a site"
            it.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            Grouped.bigTitle(this, it)
        }
        findViewById<BackdropView>(R.id.backdrop)?.refresh()
        Night.applyBars(this)
        address = intent?.getStringExtra(EXTRA_URL).orEmpty().ifEmpty { clipLink() }
        build()
    }

    override fun onDestroy() {
        stopAsked = true
        super.onDestroy()
    }

    private fun clipLink(): String = try {
        getSystemService(android.content.ClipboardManager::class.java)
            ?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()?.trim()
            ?.takeIf { it.startsWith("http://") || it.startsWith("https://") } ?: ""
    } catch (e: Throwable) {
        ""
    }

    // ---- The page -------------------------------------------------------------

    private fun build() {
        addressBox?.text?.toString()?.let { address = it.trim() }
        container.removeAllViews()
        card = null

        section("Site")
        val box = EditText(this)
        box.hint = "https://example.com/files/"
        box.setText(address)
        box.setSingleLine(true)
        box.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        box.setTextColor(getColor(R.color.text_primary))
        box.setHintTextColor(getColor(R.color.text_secondary))
        box.background = null
        box.setPadding(dp(16), dp(14), dp(16), dp(14))
        box.isEnabled = !running
        addressBox = box
        currentCard().add(box)

        section("How far")
        row(R.drawable.ic_globe, "Pages to walk", null, depthLabel(depth)) { if (!running) chooseDepth() }
        switchRow(R.drawable.ic_link, "Files on other sites too", "Off: only files on the same site", otherSites) { otherSites = it }

        section("What to look for")
        Crawler.KINDS.forEach { kind ->
            switchRow(R.drawable.ic_file, Crawler.LABELS[kind] ?: kind, null, kind in kinds) { on ->
                if (on) kinds.add(kind) else kinds.remove(kind)
            }
        }
        row(R.drawable.ic_find, "Only these endings", if (typed.isBlank()) "Any of the kinds above" else typed, null) {
            if (!running) chooseEndings()
        }

        section("")
        if (running) {
            row(R.drawable.ic_close, "Stop", statusText(), null) { stopAsked = true }
        } else {
            row(R.drawable.ic_play, "Start", if (pagesSeen > 0) statusText() else "Bab opens the pages one by one, slowly", null) { start() }
        }
        statusLine = (currentCard().view.getChildAt(currentCard().view.childCount - 1) as? LinearLayout)?.let { findSub(it) }

        if (found.isNotEmpty()) {
            section("Found  ·  " + found.size + if (found.size >= Crawler.MAX_FILES) " (the most one grab lists)" else "")
            row(R.drawable.ic_check, if (picked.size == found.size) "Tick none" else "Tick all", null, picked.size.toString() + " of " + found.size) {
                if (picked.size == found.size) picked.clear() else picked.addAll(found.keys)
                build()
            }
            row(R.drawable.ic_download, "Download " + picked.size + if (picked.size == 1) " file" else " files", "They go to Downloads, like any other", null) {
                downloadPicked()
            }
            found.keys.take(SHOWN).forEach { url ->
                val on = url in picked
                row(
                    iconFor(url),
                    Urls.fileNameFrom(url, null, null),
                    Urls.pretty(url),
                    if (on) "✓" else null
                ) {
                    if (on) picked.remove(url) else picked.add(url)
                    build()
                }
            }
            if (found.size > SHOWN) {
                row(R.drawable.ic_more, (found.size - SHOWN).toString() + " more", "Tick all includes them", null) {}
            }
        }
    }

    /** The second line of a row, which the progress is written into while the grab runs. */
    private fun findSub(row: LinearLayout): TextView? {
        val texts = (0 until row.childCount).map { row.getChildAt(it) }.firstOrNull { it is LinearLayout && it.childCount >= 2 } as? LinearLayout
        return texts?.getChildAt(1) as? TextView
    }

    private fun statusText(): String =
        "Looked at " + pagesSeen + (if (pagesSeen == 1) " page" else " pages") + "  ·  found " + found.size +
            (if (found.size == 1) " file" else " files")

    private fun depthLabel(d: Int): String = when (d) {
        0 -> "This page only"
        1 -> "This page and the pages it links to"
        else -> "$d links away"
    }

    private fun chooseDepth() {
        val sheet = Panel.sheet(this).title("Pages to walk")
        listOf(0, 1, 2, 3).forEach { d ->
            sheet.row(depthLabel(d), trailing = if (d == depth) "Used" else null) {
                depth = d
                build()
            }
        }
        sheet.show()
    }

    private fun chooseEndings() {
        val sheet = Panel.sheet(this).title("Only these endings")
        sheet.row("For example: pdf, zip, mp3", sub = "Empty means the kinds you ticked")
        sheet.input("pdf, zip", typed) {
            typed = Crawler.endings(it).joinToString(", ")
            build()
        }
        sheet.show()
    }

    private fun iconFor(url: String): Int = when (Crawler.kind(url)) {
        Crawler.IMAGES -> R.drawable.ic_screenshot
        Crawler.VIDEOS -> R.drawable.ic_play
        Crawler.AUDIO -> R.drawable.ic_speaker
        Crawler.ARCHIVES -> R.drawable.ic_folder
        else -> R.drawable.ic_file
    }

    // ---- The walk ---------------------------------------------------------------

    private fun start() {
        addressBox?.text?.toString()?.let { address = it.trim() }
        val root = address.let { if (it.isNotEmpty() && !it.contains("://")) "https://$it" else it }
        if (!root.startsWith("http://") && !root.startsWith("https://")) {
            toast("Type the address of a site first")
            return
        }
        val endings = Crawler.endings(typed)
        if (kinds.isEmpty() && endings.isEmpty()) {
            toast("Tick at least one kind of file")
            return
        }
        address = root
        found.clear()
        picked.clear()
        pagesSeen = 0
        running = true
        stopAsked = false
        build()
        val agent = try {
            android.webkit.WebSettings.getDefaultUserAgent(this)
        } catch (e: Throwable) {
            null
        }
        val wantedKinds = HashSet(kinds)
        val walkOther = otherSites
        val most = depth
        Thread {
            try {
                walk(root, most, wantedKinds, endings, walkOther, agent)
            } catch (e: Throwable) {
                CrashLog.record(applicationContext, "grabbing files from a site", e)
            }
            runOnUiThread {
                running = false
                picked.addAll(found.keys)
                if (!isFinishing) {
                    build()
                    toast(if (found.isEmpty()) "No files of those kinds were found" else "Found " + found.size + " files")
                }
            }
        }.start()
    }

    private fun walk(root: String, most: Int, wantedKinds: Set<String>, endings: Set<String>, walkOther: Boolean, agent: String?) {
        if (Crawler.wanted(root, wantedKinds, endings)) {
            synchronized(found) { found[root] = root }
            return
        }
        val queue = ArrayDeque<Pair<String, Int>>()
        val seen = HashSet<String>()
        queue.add(root to 0)
        seen.add(root)
        while (queue.isNotEmpty() && !stopAsked && pagesSeen < Crawler.MAX_PAGES && found.size < Crawler.MAX_FILES) {
            val (page, d) = queue.removeFirst()
            val got = fetch(page, agent) ?: continue
            val (where, html) = got
            pagesSeen++
            for (link in Crawler.links(html, where)) {
                if (Crawler.wanted(link, wantedKinds, endings)) {
                    if (walkOther || Crawler.sameSite(link, root)) {
                        synchronized(found) { if (found.size < Crawler.MAX_FILES) found.putIfAbsent(link, where) }
                    }
                } else if (d < most && Crawler.isPage(link) && Crawler.sameSite(link, root) && seen.add(link)) {
                    queue.add(link to d + 1)
                }
            }
            runOnUiThread { statusLine?.text = statusText() }
            try {
                Thread.sleep(PAUSE_MS)
            } catch (e: InterruptedException) {
                return
            }
        }
    }

    /** One page as text, with the address it ended up at, or null when it is not a page. */
    private fun fetch(url: String, agent: String?): Pair<String, String>? {
        var c: HttpURLConnection? = null
        return try {
            c = Net.open(Urls.encodedRequest(url))
            c.connectTimeout = 15000
            c.readTimeout = 15000
            c.instanceFollowRedirects = true
            agent?.let { c.setRequestProperty("User-Agent", it) }
            c.setRequestProperty("Accept", "text/html,application/xhtml+xml")
            cookies(url)?.let { c.setRequestProperty("Cookie", it) }
            if (c.responseCode !in 200..299) return null
            val type = c.contentType?.lowercase().orEmpty()
            if (!type.contains("html")) return null
            val charset = Regex("charset=([\\w-]+)").find(type)?.groupValues?.get(1)
            val bytes = c.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                while (out.size() < MAX_PAGE_BYTES) {
                    val n = input.read(buffer)
                    if (n <= 0) break
                    out.write(buffer, 0, n)
                }
                out.toByteArray()
            }
            val text = try {
                String(bytes, charset(charset ?: "UTF-8"))
            } catch (e: Exception) {
                String(bytes, Charsets.UTF_8)
            }
            c.url.toString() to text
        } catch (e: Throwable) {
            null
        } finally {
            try {
                c?.disconnect()
            } catch (ignored: Throwable) {
                // gone
            }
        }
    }

    private fun cookies(url: String): String? = try {
        android.webkit.CookieManager.getInstance().getCookie(url)?.takeIf { it.isNotBlank() }
    } catch (e: Throwable) {
        null
    }

    private fun downloadPicked() {
        if (picked.isEmpty()) {
            toast("Tick the files you want first")
            return
        }
        val agent = try {
            android.webkit.WebSettings.getDefaultUserAgent(this)
        } catch (e: Throwable) {
            Prefs.pageAgent
        }
        var added = 0
        var trouble: String? = null
        picked.toList().forEach { url ->
            val problem = DownloadService.enqueue(
                this, url, Urls.fileNameFrom(url, null, null), null, 0,
                referer = found[url], agent = agent, cookie = cookies(url)
            )
            if (problem == null) added++ else trouble = problem
        }
        toast(trouble ?: ("Added $added to Downloads"))
        if (added > 0) {
            startActivity(android.content.Intent(this, DownloadsActivity::class.java))
        }
    }

    // ---- Rows ---------------------------------------------------------------------

    private fun section(title: String) {
        if (title.isNotEmpty()) container.addView(Grouped.label(this, title))
        val next = Grouped.Card(this)
        container.addView(next.view, next.params())
        card = next
    }

    private fun currentCard(): Grouped.Card = card ?: Grouped.Card(this).also { made ->
        container.addView(made.view, made.params())
        card = made
    }

    private fun row(icon: Int, title: String, sub: String?, value: String?, onClick: () -> Unit) {
        currentCard().add(Grouped.row(this, icon, title, sub = sub, value = value, onClick = onClick))
    }

    private fun switchRow(icon: Int, title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
        currentCard().add(Grouped.switchRow(this, icon, title, sub, checked, onChange))
    }

    private fun toast(text: String) = Toast.makeText(this, Lang.t(text), Toast.LENGTH_SHORT).show()

    private fun dp(value: Int): Int = Grouped.dp(this, value)

    companion object {
        const val EXTRA_URL = "url"
        private const val PAUSE_MS = 300L
        private const val MAX_PAGE_BYTES = 2 * 1024 * 1024
        private const val SHOWN = 400
    }
}
