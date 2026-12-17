package com.islamws.bab

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * Reads a TikTok post out of a page Bab itself loads.
 *
 * TikTok answers a plain HTTP client with its own wall, so the post is read the
 * way he reads it: a real Chromium page, with the browser's own cookies, its own
 * JavaScript and its own fingerprint. The post is then taken from the page's own
 * data rather than from a raw response.
 *
 * The page is loaded with a desktop name because TikTok's mobile page carries no
 * post at all: its data is fetched afterwards by its own scripts. Nothing else
 * about the browser changes.
 *
 * The view is never seen. It is attached to the window for the length of one
 * read - a detached WebView does not reliably run scripts - and thrown away
 * afterwards.
 */
object TikTokWeb {

    /** How long one read may take before it is called off. */
    private const val LIMIT = 20000L

    /**
     * When to look again: the post's data is in the page's first HTML, but a
     * check page can clear itself and reload once.
     */
    private val AGAIN = longArrayOf(1500L, 4000L)

    /** What a look at the page found. */
    class Look(val url: String, val title: String, val body: String, val post: Map<String, Any?>?)

    /**
     * Reads the post at this address. The answer arrives on the main thread and
     * is null when nothing could be loaded at all.
     */
    fun read(activity: Activity, url: String, onDone: (TikTok.Seen?, TikTok.Read?) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        var finished = false
        var view: WebView? = null
        val started = System.currentTimeMillis()

        fun finish(seen: TikTok.Seen?, read: TikTok.Read?) {
            if (finished) return
            finished = true
            main.removeCallbacksAndMessages(null)
            try {
                (view?.parent as? ViewGroup)?.removeView(view)
                view?.stopLoading()
                view?.destroy()
            } catch (e: Throwable) {
                // It is going anyway.
            }
            view = null
            onDone(seen, read)
        }

        /** The cookies the browser holds now, as a request would send them. */
        fun jar(address: String): String {
            val manager = CookieManager.getInstance()
            return listOfNotNull(manager.getCookie(TikTok.HOME), manager.getCookie(address))
                .joinToString("; ")
                .split("; ")
                .filter { it.isNotBlank() }
                .distinctBy { it.substringBefore('=') }
                .joinToString("; ")
        }

        fun names(header: String): String =
            header.split("; ").filter { it.isNotBlank() }.joinToString(", ") { it.substringBefore('=') }

        fun seenOf(look: Look, read: TikTok.Read?, elapsed: Long): TikTok.Seen {
            val has = look.post != null
            val cookies = names(jar(look.url))
            val record = StringBuilder()
            record.append("page: loaded in ").append(elapsed).append(" ms\n")
            record.append("post: ")
                .append(if (has) "the page carried it" else "none in the page")
                .append('\n')
            record.append("cookies: ").append(if (cookies.isEmpty()) "none" else cookies).append('\n')
            record.append("title: ").append(look.title.take(120)).append('\n')
            record.append("answer: ").append(
                when {
                    read is TikTok.Read.Found -> look.post.toString().take(160).replace(Regex("\\s+"), " ")
                    look.body.isNotBlank() -> look.body.replace(Regex("\\s+"), " ")
                    else -> "(the page said nothing readable)"
                }
            )
            return TikTok.Seen(look.url, look.title, has, 0, look.body, record.toString())
        }

        main.post {
            try {
                val web = WebView(activity)
                view = web
                @SuppressLint("SetJavaScriptEnabled")
                val settings = web.settings
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.userAgentString = TikTok.DESKTOP
                settings.mediaPlaybackRequiresUserGesture = true
                settings.setSupportMultipleWindows(false)
                settings.blockNetworkImage = true
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)

                var looks = 0

                fun look(address: String) {
                    val target = view ?: return
                    if (finished) return
                    target.evaluateJavascript(SCRIPT) { raw ->
                        if (finished) return@evaluateJavascript
                        val text = MiniJson.text(MiniJson.parse(raw ?: ""))
                        val parsed = text?.let { MiniJson.parse(it) } as? Map<*, *>
                        val found = Look(
                            address,
                            MiniJson.text(parsed?.get("title")).orEmpty(),
                            MiniJson.text(parsed?.get("body")).orEmpty(),
                            parsed?.get("post") as? Map<String, Any?>
                        )
                        val read = found.post?.let { TikTok.readData(it, found.url) }
                        if (found.post != null) {
                            finish(seenOf(found, read, System.currentTimeMillis() - started), read)
                            return@evaluateJavascript
                        }
                        looks++
                        if (looks <= AGAIN.size) {
                            main.postDelayed({ look(address) }, AGAIN[looks - 1])
                            return@evaluateJavascript
                        }
                        finish(seenOf(found, null, System.currentTimeMillis() - started), null)
                    }
                }

                web.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(target: WebView?, address: String?) {
                        look(address ?: url)
                    }

                    override fun onReceivedError(
                        target: WebView?,
                        request: android.webkit.WebResourceRequest?,
                        error: android.webkit.WebResourceError?
                    ) {
                        if (request?.isForMainFrame == true) finish(null, null)
                    }
                }

                val host = activity.findViewById<ViewGroup>(android.R.id.content)
                    ?: (activity.window?.decorView as? ViewGroup)
                if (host == null) {
                    finish(null, null)
                    return@post
                }
                web.alpha = 0f
                web.visibility = View.INVISIBLE
                host.addView(web, ViewGroup.LayoutParams(1, 1))
                main.postDelayed({ finish(null, null) }, LIMIT)
                web.loadUrl(url)
            } catch (e: Throwable) {
                CrashLog.record(activity, "reading a TikTok post in the browser", e)
                finish(null, null)
            }
        }
    }

    /**
     * The page's own post data, as JSON, with the page's title and first words
     * alongside it so a page without a post can be described in the record.
     */
    private const val SCRIPT = "(function(){try{" +
        "var s=document.querySelector('script#__UNIVERSAL_DATA_FOR_REHYDRATION__');" +
        "var out={title:document.title||'',body:(document.body?document.body.innerText:'').slice(0,300),post:null};" +
        "if(s&&s.textContent){var d=JSON.parse(s.textContent);" +
        "var vd=(d.__DEFAULT_SCOPE__||{})['webapp.video-detail'];" +
        "if(vd){out.post={__DEFAULT_SCOPE__:{'webapp.video-detail':vd}};}}" +
        "return JSON.stringify(out);" +
        "}catch(e){return JSON.stringify({title:document.title||'',body:'',post:null});}})()"
}
