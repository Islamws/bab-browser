package com.islamws.bab

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.PixelCopy
import android.webkit.WebView
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale

/**
 * Things done to the page he is on: keep it for reading with no connection,
 * take a picture of all of it from top to bottom, and read it out loud.
 */
object PageTools {

    // ---- Offline pages ------------------------------------------------------

    class Offline(val file: File, val title: String, val savedAt: Long)

    fun offlineDir(ctx: Context): File = File(ctx.filesDir, "offline").apply { mkdirs() }

    /** A file name made from the title: letters, digits and spaces, short. */
    fun fileName(title: String, now: Long): String {
        val clean = title.replace(Regex("[^\\p{L}\\p{N} ._-]"), " ").replace(Regex("\\s+"), " ").trim().take(60)
        return now.toString() + "_" + clean.ifEmpty { "page" } + ".mht"
    }

    fun titleOf(file: File): String =
        file.name.removeSuffix(".mht").substringAfter('_').ifEmpty { "Saved page" }

    fun offlinePages(ctx: Context): List<Offline> =
        (offlineDir(ctx).listFiles() ?: emptyArray())
            .filter { it.isFile && it.name.endsWith(".mht") && it.length() > 0 }
            .map { Offline(it, titleOf(it), it.name.substringBefore('_').toLongOrNull() ?: it.lastModified()) }
            .sortedByDescending { it.savedAt }

    /** True for a page Bab kept, which is the only file:// a tab may open. */
    fun isOffline(ctx: Context, url: String?): Boolean {
        if (url == null || !url.startsWith("file://")) return false
        return try {
            val path = File(android.net.Uri.parse(url).path ?: return false).canonicalPath
            path.startsWith(offlineDir(ctx).canonicalPath + File.separator)
        } catch (e: Throwable) {
            false
        }
    }

    /** The whole page, pictures and all, in one file. Done answers the file or null. */
    fun saveOffline(ctx: Context, web: WebView, title: String, done: (File?) -> Unit) {
        val target = File(offlineDir(ctx), fileName(title, System.currentTimeMillis()))
        try {
            web.saveWebArchive(target.absolutePath, false) { saved ->
                val file = saved?.let { File(it) }?.takeIf { it.exists() && it.length() > 0 }
                done(file)
            }
        } catch (e: Throwable) {
            done(null)
        }
    }

    // ---- Waiting for the page to settle -----------------------------------

    /**
     * How busy the page is: how many files it has fetched so far, how many of
     * its pictures are still coming, and whether the document says it is done.
     */
    const val SETTLE_JS =
        "(function(){var r=0;try{r=performance.getEntriesByType('resource').length}catch(e){}" +
            "var p=0,im=document.images;for(var i=0;i<im.length;i++){var x=im[i];" +
            "if((x.currentSrc||x.src)&&!x.complete)p++;}" +
            "return [r,p,document.readyState==='complete'?1:0].join(',')})()"

    /** One reading of [SETTLE_JS]. */
    data class Busy(val fetched: Int, val picturesComing: Int, val loaded: Boolean)

    fun parseBusy(answer: String?): Busy? {
        val parts = (answer ?: return null).trim('"').split(',')
        if (parts.size != 3) return null
        val fetched = parts[0].toIntOrNull() ?: return null
        val coming = parts[1].toIntOrNull() ?: return null
        return Busy(fetched, coming, parts[2] == "1")
    }

    /**
     * Quiet means loaded, no picture still coming, and nothing new fetched
     * since the last look: the same idea as "network idle" in headless
     * browsers, read from inside the page.
     */
    fun quiet(before: Busy?, now: Busy): Boolean =
        now.loaded && now.picturesComing == 0 && before != null && before.fetched == now.fetched

    /**
     * Calls [then] once the page has been quiet for two looks in a row
     * (about half a second), or after [mostMs] whatever it is doing, so a page
     * that never stops (a live feed, an ad that keeps polling) still goes.
     */
    fun whenSettled(web: WebView, mostMs: Long = 6000L, then: () -> Unit) {
        val main = Handler(Looper.getMainLooper())
        val started = System.currentTimeMillis()
        var last: Busy? = null
        var quietLooks = 0
        var called = false
        fun go() {
            if (called) return
            called = true
            then()
        }
        fun look() {
            if (System.currentTimeMillis() - started > mostMs) {
                go()
                return
            }
            try {
                web.evaluateJavascript(SETTLE_JS) { answer ->
                    val now = parseBusy(answer)
                    if (now == null) {
                        go()
                        return@evaluateJavascript
                    }
                    quietLooks = if (quiet(last, now)) quietLooks + 1 else 0
                    last = now
                    if (quietLooks >= 2) go() else main.postDelayed({ look() }, 250)
                }
            } catch (e: Throwable) {
                go()
            }
        }
        look()
    }

    /** Walks the page once so what loads on sight loads, then waits for it to settle. */
    fun warmThenSettle(web: WebView, then: () -> Unit) {
        val main = Handler(Looper.getMainLooper())
        web.evaluateJavascript(WARM_UP, null)
        var waited = 0
        fun waitWarm() {
            web.evaluateJavascript("window.__babWarm===true") { ready ->
                waited++
                if (ready == "true" || waited > 90) whenSettled(web) { then() }
                else main.postDelayed({ waitWarm() }, 300)
            }
        }
        main.postDelayed({ waitWarm() }, 300)
    }

    // ---- Full-page screenshot ---------------------------------------------

    /** The most screens one picture takes, so a never-ending page still ends. */
    const val MOST_SCREENS = 40

    /** How much smaller the picture is drawn so it fits in memory. */
    fun shrinkFor(width: Int, height: Int, maxBytes: Long = 120L * 1024 * 1024): Float {
        val bytes = width.toLong() * height.toLong() * 4L
        if (bytes <= maxBytes) return 1f
        return kotlin.math.sqrt(maxBytes.toDouble() / bytes.toDouble()).toFloat().coerceAtLeast(0.2f)
    }

    /** Where each screen is scrolled to, in page pixels: the last one meets the bottom. */
    fun stops(total: Int, view: Int): List<Int> {
        if (total <= view || view <= 0) return listOf(0)
        val out = ArrayList<Int>()
        var y = 0
        while (y + view < total && out.size < MOST_SCREENS - 1) {
            out.add(y)
            y += view
        }
        out.add(total - view)
        return out.distinct()
    }

    /**
     * True when a copied screen is still one flat colour below its top bar:
     * the page has not drawn that part yet (a jump far down shows blank tiles
     * for a moment on heavy pages), so it is copied again a little later.
     */
    fun looksUndrawn(bitmap: Bitmap): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 4 || h < 4) return false
        val pixels = IntArray(24 * 24)
        var n = 0
        for (gy in 0 until 24) for (gx in 0 until 24) {
            val x = (w * (gx + 0.5f) / 24f).toInt()
            val y = (h * (0.25f + 0.75f * (gy + 0.5f) / 24f)).toInt().coerceAtMost(h - 1)
            pixels[n++] = bitmap.getPixel(x, y)
        }
        return flatShare(pixels) >= 0.985f
    }

    /**
     * Where the picture's real content ends: rows at the bottom that are one
     * flat colour (a list that emptied itself while it was being taken) are
     * cut off, keeping a small margin. Returns the height to keep.
     */
    fun contentBottom(bitmap: Bitmap): Int {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 4 || h < 4) return h
        val row = IntArray(48)
        var y = h - 1
        val step = maxOf(1, h / 2000)
        while (y > 0) {
            for (i in row.indices) row[i] = bitmap.getPixel((w * (i + 0.5f) / row.size).toInt(), y)
            if (flatShare(row) < 0.97f) break
            y -= step
        }
        val margin = maxOf(16, w / 20)
        return (y + margin).coerceIn(minOf(h, margin * 4), h)
    }

    /** How much of the samples is the same colour as the commonest one, near enough. */
    fun flatShare(pixels: IntArray): Float {
        if (pixels.isEmpty()) return 0f
        val counts = HashMap<Int, Int>()
        for (p in pixels) {
            val key = ((p shr 18) and 0x3F shl 12) or ((p shr 10) and 0x3F shl 6) or ((p shr 2) and 0x3F)
            counts[key] = (counts[key] ?: 0) + 1
        }
        return (counts.values.maxOrNull() ?: 0).toFloat() / pixels.size
    }

    /** Hides the bars a page pins to the screen, so they show once, at the top. */
    const val HIDE_PINNED =
        "(function(){var all=document.querySelectorAll('body *');for(var i=0;i<all.length;i++){var e=all[i];" +
            "var p=getComputedStyle(e).position;if((p=='fixed'||p=='sticky')&&e.offsetHeight<innerHeight*0.6){" +
            "e.setAttribute('data-bab-hid',e.style.visibility||'-');e.style.visibility='hidden';}}})()"

    const val SHOW_PINNED =
        "(function(){var all=document.querySelectorAll('[data-bab-hid]');for(var i=0;i<all.length;i++){var e=all[i];" +
            "var v=e.getAttribute('data-bab-hid');e.style.visibility=v=='-'?'':v;e.removeAttribute('data-bab-hid');}})()"

    /**
     * Where to scroll next, from where the page really stopped: right under
     * the screen just taken, so nothing is skipped. Null when it is done: the
     * bottom is reached, or the page would not scroll any further.
     */
    fun nextStop(real: Int, view: Int, total: Int, lastReal: Int?): Int? {
        if (real + view >= total) return null
        if (lastReal != null && real <= lastReal) return null
        // A little overlap, so a part drawn late at a screen's edge is covered twice.
        return real + view - view / 8
    }

    /**
     * Scrolls the page one screen at a time and copies what is on the screen,
     * the way a person would, then sews the screens into one tall picture.
     * Copying the screen catches video frames and anything the graphics card
     * drew, which drawing the WebView by hand misses.
     *
     * Each screen is placed where the page really is when it is copied, and
     * the next one starts right under it, so a page that scrolls smoothly, or
     * grows and shrinks as it loads, leaves no empty bands and no repeats.
     */
    fun fullScreenshot(activity: Activity, web: WebView, done: (Bitmap?) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        // First walk down the page slowly, the way a person scrolls, so every
        // part that loads or draws only when it comes into view is ready.
        web.evaluateJavascript(WARM_UP, null)
        var waited = 0
        fun waitWarm() {
            web.evaluateJavascript("window.__babWarm===true") { ready ->
                waited++
                if (ready == "true" || waited > 90) {
                    // Back at the top: once nothing is loading any more (or six
                    // seconds at most), a short beat for the scroll, then the pictures.
                    whenSettled(web) { main.postDelayed({ capture(activity, web, main, done) }, 300) }
                } else main.postDelayed({ waitWarm() }, 300)
            }
        }
        main.postDelayed({ waitWarm() }, 300)
    }

    /** Scrolls down half a screen at a time, then back to the top; sets __babWarm when done. */
    const val WARM_UP =
        "(function(){window.__babWarm=false;var d=document.documentElement;d.style.scrollBehavior='auto';" +
            "var n=0,last=-1;function step(){var max=Math.max(d.scrollHeight,document.body?document.body.scrollHeight:0)-innerHeight;" +
            "if(scrollY>=max-2||scrollY==last||n>=${MOST_SCREENS * 2}){scrollTo(0,0);window.__babWarm=true;return;}" +
            "last=scrollY;n++;scrollBy(0,Math.round(innerHeight/2));setTimeout(step,260);}step();})()"

    private fun capture(activity: Activity, web: WebView, main: Handler, done: (Bitmap?) -> Unit) {
        web.evaluateJavascript(
            "(function(){var d=document.documentElement,b=document.body;" +
                "window.__babSB=d.style.scrollBehavior;d.style.scrollBehavior='auto';" +
                "if(b){window.__babBSB=b.style.scrollBehavior;b.style.scrollBehavior='auto';}" +
                "return [Math.max(d.scrollHeight,b?b.scrollHeight:0),window.innerHeight,window.scrollY].join(',')})()"
        ) { answer ->
            try {
                val parts = answer.trim('"').split(',').map { it.toDouble() }
                val totalCss = parts[0]
                val viewCss = parts[1]
                val backTo = parts[2]
                if (viewCss <= 0 || web.width <= 0 || web.height <= 0) {
                    done(null)
                    return@evaluateJavascript
                }
                val pxPerCss = web.height / viewCss
                val totalPx = (totalCss * pxPerCss).toInt().coerceAtMost(web.height * MOST_SCREENS)
                val shrink = shrinkFor(web.width, totalPx)
                val picture = Bitmap.createBitmap(
                    (web.width * shrink).toInt().coerceAtLeast(1),
                    (totalPx * shrink).toInt().coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888
                )
                val canvas = Canvas(picture)
                // Anything not covered shows as white, not see-through.
                canvas.drawColor(android.graphics.Color.WHITE)
                val screen = Bitmap.createBitmap(web.width, web.height, Bitmap.Config.ARGB_8888)
                var covered = 0
                var shots = 0
                fun finish(ok: Boolean) {
                    web.evaluateJavascript(SHOW_PINNED, null)
                    web.evaluateJavascript(
                        "(function(){var d=document.documentElement,b=document.body;" +
                            "d.style.scrollBehavior=window.__babSB||'';if(b)b.style.scrollBehavior=window.__babBSB||'';" +
                            "window.scrollTo(0,$backTo)})()", null
                    )
                    screen.recycle()
                    if (!ok) {
                        picture.recycle()
                        done(null)
                        return
                    }
                    // A page that ended early is cut where the last screen ends,
                    // and an empty band left at the bottom is cut too.
                    val h = minOf((covered * shrink).toInt(), contentBottom(picture)).coerceIn(1, picture.height)
                    if (h < picture.height) {
                        val cut = Bitmap.createBitmap(picture, 0, 0, picture.width, h)
                        picture.recycle()
                        done(cut)
                    } else done(picture)
                }
                /** Reads where the page is until two reads agree: a smooth scroll has stopped. */
                fun settled(tries: Int, last: Double?, then: (Double) -> Unit) {
                    web.evaluateJavascript("window.scrollY") { raw ->
                        val now = raw.toDoubleOrNull() ?: 0.0
                        if ((last != null && kotlin.math.abs(now - last) < 1) || tries >= 8) then(now)
                        else main.postDelayed({ settled(tries + 1, now, then) }, 90)
                    }
                }
                fun shoot(target: Int, lastReal: Int?) {
                    web.evaluateJavascript("window.scrollTo(0," + (target / pxPerCss) + ")", null)
                    // Pictures that load as they come into view get a moment.
                    main.postDelayed({
                        settled(0, null) { realCss ->
                            val real = (realCss * pxPerCss).toInt()
                            val at = IntArray(2)
                            web.getLocationInWindow(at)
                            val rect = Rect(at[0], at[1], at[0] + web.width, at[1] + web.height)
                            fun copy(tries: Int) {
                                try {
                                    PixelCopy.request(activity.window, rect, screen, { result ->
                                        if (result != PixelCopy.SUCCESS) {
                                            finish(false)
                                            return@request
                                        }
                                        // Not drawn yet: give the page more time, a few times.
                                        if (tries < 10 && looksUndrawn(screen)) {
                                            main.postDelayed({ copy(tries + 1) }, 400)
                                            return@request
                                        }
                                        if (real < totalPx) {
                                            canvas.save()
                                            canvas.scale(shrink, shrink)
                                            canvas.drawBitmap(screen, 0f, real.toFloat(), null)
                                            canvas.restore()
                                            covered = maxOf(covered, minOf(totalPx, real + web.height))
                                        }
                                        shots++
                                        // The pinned bars were taken once with the top; not again.
                                        if (shots == 1) web.evaluateJavascript(HIDE_PINNED, null)
                                        val next = nextStop(real, web.height, totalPx, lastReal)
                                        if (next == null || shots >= MOST_SCREENS) finish(true)
                                        else shoot(next, real)
                                    }, main)
                                } catch (e: Throwable) {
                                    finish(false)
                                }
                            }
                            copy(0)
                        }
                    }, 650)
                }
                shoot(0, null)
            } catch (e: Throwable) {
                done(null)
            }
        }
    }

    fun png(bitmap: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    // ---- Read aloud -------------------------------------------------------

    /** The page's words, the article if it has one: from the page itself. */
    const val TEXT_SCRIPT =
        "(function(){var n=document.querySelector('article')||document.querySelector('main')||document.body;" +
            "return n?n.innerText.slice(0,120000):''})()"

    /** Arabic when most of the letters are Arabic. */
    fun isArabic(text: String): Boolean {
        var arabic = 0
        var latin = 0
        for (c in text.take(4000)) {
            if (c in '\u0600'..'\u06FF' || c in '\u0750'..'\u077F') arabic++
            else if (c in 'a'..'z' || c in 'A'..'Z') latin++
        }
        return arabic > latin
    }

    /**
     * The words in pieces the speech engine takes (it refuses one over about
     * 4000 characters), cut at the end of a sentence or a paragraph.
     */
    fun pieces(text: String, most: Int = 3500): List<String> {
        val out = ArrayList<String>()
        var rest = text.replace(Regex("[ \\t]+"), " ").replace(Regex("\\n{2,}"), "\n").trim()
        while (rest.isNotEmpty()) {
            if (rest.length <= most) {
                out.add(rest)
                break
            }
            val window = rest.substring(0, most)
            val cut = listOf(window.lastIndexOf('\n'), window.lastIndexOf(". "), window.lastIndexOf("。"),
                window.lastIndexOf("؟"), window.lastIndexOf("? "), window.lastIndexOf("! "), window.lastIndexOf(' '))
                .maxOrNull()?.takeIf { it > most / 3 } ?: most
            out.add(rest.substring(0, cut + 1).trim())
            rest = rest.substring(cut + 1).trim()
        }
        return out.filter { it.isNotBlank() }
    }

    private var tts: TextToSpeech? = null
    private var ready = false
    @Volatile var speaking = false
        private set
    private var onEnd: (() -> Unit)? = null

    /** Reads the words out loud; carries on in the background until the end or Stop. */
    fun speak(ctx: Context, text: String, ended: () -> Unit, failed: (String) -> Unit) {
        stop()
        val parts = pieces(text)
        if (parts.isEmpty()) {
            failed("There are no words on this page to read")
            return
        }
        onEnd = ended
        val start = start@{
            val engine = tts ?: return@start
            val locale = if (isArabic(text)) Locale("ar") else Locale.getDefault()
            val ok = engine.setLanguage(locale)
            if (ok == TextToSpeech.LANG_MISSING_DATA || ok == TextToSpeech.LANG_NOT_SUPPORTED) {
                if (locale.language == "ar") {
                    failed("The phone's voice has no Arabic. Add it in Settings › Text-to-speech")
                    return@start
                }
                engine.setLanguage(Locale.ENGLISH)
            }
            speaking = true
            parts.forEachIndexed { i, part ->
                engine.speak(part, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "bab_$i" + if (i == parts.size - 1) "_end" else "")
            }
        }
        if (tts != null && ready) {
            start()
            return
        }
        tts = TextToSpeech(ctx.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (!ready) {
                failed("The phone has no voice to read with")
                return@TextToSpeech
            }
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) = Unit
                override fun onDone(id: String?) {
                    if (id?.endsWith("_end") == true) {
                        speaking = false
                        Handler(Looper.getMainLooper()).post { onEnd?.invoke() }
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    speaking = false
                }
            })
            start()
        }
    }

    fun stop() {
        speaking = false
        try {
            tts?.stop()
        } catch (e: Throwable) {
        }
    }

    fun shutdown() {
        stop()
        try {
            tts?.shutdown()
        } catch (e: Throwable) {
        }
        tts = null
        ready = false
    }
}
