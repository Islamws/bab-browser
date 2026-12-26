package com.islamws.bab

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.Button
import android.widget.CheckBox
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import java.util.Locale

/**
 * Finds downloadable media, streams, documents, and archives on the current
 * page so he can filter and queue several of them in one tap.
 */
object MediaGrabber {

    enum class Kind(val label: String) {
        STREAM("Streams"),
        VIDEO("Video"),
        AUDIO("Audio"),
        IMAGE("Images"),
        DOCUMENT("Docs"),
        ARCHIVE("Archives")
    }

    data class Item(
        val url: String,
        val name: String,
        val kind: Kind,
        val mime: String? = null
    )

    private val STREAM_EXT = setOf("m3u8", "mpd")
    private val VIDEO_EXT = setOf("mp4", "mkv", "webm", "mov", "avi", "m4v", "3gp", "flv", "ts", "mpeg", "mpg")
    private val AUDIO_EXT = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "wma", "amr")
    private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif")
    private val DOC_EXT = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "epub", "txt", "csv")
    private val ARCHIVE_EXT = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz")

    private val IGNORE_NAME_PARTS = listOf("1x1", "spacer", "blank.gif", "pixel.", "favicon")

    /**
     * Collects candidate addresses from the rendered DOM. Only http(s) and
     * relative links are returned; data:, blob:, and javascript: are ignored.
     */
    const val COLLECT_JS: String = """
        (function(){
          var out = [];
          function add(u, label){
            if (!u || typeof u !== 'string') return;
            u = u.trim();
            if (!u || u.indexOf('data:') === 0 || u.indexOf('blob:') === 0 || u.indexOf('javascript:') === 0) return;
            out.push({u: u, t: (label || '').trim()});
          }
          document.querySelectorAll('video,video source,audio,audio source').forEach(function(el){
            add(el.currentSrc || el.getAttribute('src'), el.getAttribute('title') || el.getAttribute('aria-label') || '');
          });
          document.querySelectorAll('img').forEach(function(el){
            var w = el.naturalWidth || el.width || 0;
            var h = el.naturalHeight || el.height || 0;
            if ((w > 0 && w < 80) || (h > 0 && h < 80)) return;
            add(el.currentSrc || el.getAttribute('src'), el.getAttribute('alt') || '');
          });
          document.querySelectorAll('a[href]').forEach(function(el){
            add(el.getAttribute('href'), el.getAttribute('download') || el.textContent || '');
          });
          return JSON.stringify(out.slice(0, 600));
        })();
    """

    /** Classifies a resolved URL by extension, returning null when not a downloadable kind. */
    fun classify(url: String): Kind? {
        val lower = url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return null
        val filePart = lower.substringAfterLast('/')
        if (IGNORE_NAME_PARTS.any { filePart.contains(it) }) return null
        if (lower.endsWith(".tar.gz")) return Kind.ARCHIVE
        val dot = filePart.lastIndexOf('.')
        if (dot <= 0 || dot == filePart.length - 1) return null
        val ext = filePart.substring(dot + 1)
        return when (ext) {
            in STREAM_EXT -> Kind.STREAM
            in VIDEO_EXT -> Kind.VIDEO
            in AUDIO_EXT -> Kind.AUDIO
            in IMAGE_EXT -> Kind.IMAGE
            in DOC_EXT -> Kind.DOCUMENT
            in ARCHIVE_EXT -> Kind.ARCHIVE
            else -> null
        }
    }

    /** Parses the JSON string returned by [COLLECT_JS] (possibly double-quoted by evaluateJavascript). */
    fun parse(rawJson: String?, pageUrl: String): List<Item> {
        if (rawJson.isNullOrBlank() || rawJson == "null") return emptyList()
        val unwrapped = try {
            if (rawJson.startsWith("\"")) {
                JSONArray("[$rawJson]").getString(0)
            } else {
                rawJson
            }
        } catch (_: Throwable) {
            return emptyList()
        }
        val array = try {
            JSONArray(unwrapped)
        } catch (_: Throwable) {
            return emptyList()
        }
        val seen = LinkedHashSet<String>()
        val items = ArrayList<Item>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val rawUrl = obj.optString("u").trim()
            if (rawUrl.isEmpty()) continue
            val resolved = LinkSniffer.resolveAgainst(pageUrl, rawUrl)
            val kind = classify(resolved) ?: continue
            if (!seen.add(resolved)) continue
            val hint = obj.optString("t").trim().replace(Regex("\\s+"), " ").take(80)
            val fallbackName = Urls.readableName(resolved.substringBefore('?').substringBefore('#').substringAfterLast('/'))
            val display = when {
                fallbackName.isNotBlank() && fallbackName.contains('.') -> fallbackName
                hint.isNotBlank() -> hint
                else -> resolved.substringAfterLast('/').ifBlank { kind.label }
            }
            items.add(Item(url = resolved, name = display, kind = kind, mime = mimeFor(kind, resolved)))
        }
        return items
    }

    private fun mimeFor(kind: Kind, url: String): String? {
        val ext = url.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when (kind) {
            Kind.STREAM -> if (ext == "mpd") "application/dash+xml" else "application/x-mpegURL"
            Kind.VIDEO -> "video/*"
            Kind.AUDIO -> "audio/*"
            Kind.IMAGE -> "image/*"
            Kind.DOCUMENT -> if (ext == "pdf") "application/pdf" else "application/octet-stream"
            Kind.ARCHIVE -> if (ext == "zip") "application/zip" else "application/octet-stream"
        }
    }

    fun filter(items: List<Item>, kind: Kind?): List<Item> =
        if (kind == null) items else items.filter { it.kind == kind }

    /** Evaluates [COLLECT_JS] on [web] and opens the multi-select download sheet. */
    fun open(
        activity: Activity,
        web: WebView,
        pageUrl: String,
        agent: String?,
        cookie: String?,
        notify: (String) -> Unit
    ) {
        if (!pageUrl.startsWith("http://") && !pageUrl.startsWith("https://")) {
            notify("Open a web page first")
            return
        }
        web.evaluateJavascript(COLLECT_JS) { raw ->
            val items = parse(raw, pageUrl)
            if (items.isEmpty()) {
                notify("No downloadable media or links found on this page")
                return@evaluateJavascript
            }
            showSheet(activity, pageUrl, items) { selected ->
                selected.forEach { item ->
                    DownloadService.enqueue(
                        activity,
                        item.url,
                        item.name,
                        item.mime,
                        0,
                        referer = pageUrl,
                        agent = agent,
                        cookie = cookie
                    )
                }
                notify("Queued ${selected.size} download${if (selected.size == 1) "" else "s"}")
            }
        }
    }

    private fun dp(activity: Activity, value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), activity.resources.displayMetrics).toInt()

    private fun showSheet(
        activity: Activity,
        pageUrl: String,
        allItems: List<Item>,
        onDownload: (List<Item>) -> Unit
    ) {
        val selected = LinkedHashSet<String>()
        var activeKind: Kind? = null

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(activity, 16)
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(Color.parseColor("#181A20"))
        }

        val title = TextView(activity).apply {
            text = "Grab media & links (${allItems.size})"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setPadding(0, 0, 0, dp(activity, 4))
        }
        val subtitle = TextView(activity).apply {
            text = Urls.host(pageUrl)
            setTextColor(Color.parseColor("#9AA0AA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, 0, 0, dp(activity, 10))
        }
        root.addView(title)
        root.addView(subtitle)

        val chipRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val chipScroll = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            addView(chipRow)
        }
        root.addView(chipScroll)

        val actionBar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(activity, 8), 0, dp(activity, 8))
        }
        val selectAllBtn = Button(activity).apply { text = "Select all" }
        val clearBtn = Button(activity).apply { text = "Clear" }
        val downloadBtn = Button(activity).apply { text = "Download (0)" }
        actionBar.addView(selectAllBtn)
        actionBar.addView(clearBtn)
        actionBar.addView(downloadBtn)
        root.addView(actionBar)

        val listContainer = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(activity).apply {
            addView(listContainer)
        }
        root.addView(
            scroll,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 340))
        )

        val dialog = android.app.AlertDialog.Builder(activity)
            .setView(root)
            .setNegativeButton("Close", null)
            .create()

        fun refreshDownloadButton() {
            downloadBtn.text = "Download (${selected.size})"
            downloadBtn.isEnabled = selected.isNotEmpty()
        }

        fun renderList() {
            listContainer.removeAllViews()
            val shown = filter(allItems, activeKind)
            for (item in shown) {
                val box = CheckBox(activity).apply {
                    text = "[${item.kind.label}] ${item.name}"
                    setTextColor(Color.WHITE)
                    buttonTintList = ColorStateList.valueOf(Color.parseColor("#8AB4F8"))
                    isChecked = item.url in selected
                    setPadding(dp(activity, 4), dp(activity, 8), dp(activity, 4), dp(activity, 8))
                    setOnCheckedChangeListener { _, checked ->
                        if (checked) selected.add(item.url) else selected.remove(item.url)
                        refreshDownloadButton()
                    }
                }
                listContainer.addView(box)
            }
            refreshDownloadButton()
        }

        fun renderChips() {
            chipRow.removeAllViews()
            val options = mutableListOf<Kind?>(null)
            Kind.values().forEach { k ->
                if (allItems.any { it.kind == k }) options.add(k)
            }
            for (k in options) {
                val count = filter(allItems, k).size
                val btn = Button(activity).apply {
                    text = if (k == null) "All ($count)" else "${k.label} ($count)"
                    alpha = if (k == activeKind) 1.0f else 0.65f
                    setOnClickListener {
                        activeKind = k
                        renderChips()
                        renderList()
                    }
                }
                chipRow.addView(btn)
            }
        }

        selectAllBtn.setOnClickListener {
            filter(allItems, activeKind).forEach { selected.add(it.url) }
            renderList()
        }
        clearBtn.setOnClickListener {
            filter(allItems, activeKind).forEach { selected.remove(it.url) }
            renderList()
        }
        downloadBtn.setOnClickListener {
            val chosen = allItems.filter { it.url in selected }
            if (chosen.isNotEmpty()) {
                onDownload(chosen)
                dialog.dismiss()
            }
        }

        renderChips()
        renderList()
        dialog.show()
    }
}
