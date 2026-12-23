package com.islamws.bab

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * A private tab that is actually private. It runs in its own process, and that
 * process has its own WebView data directory, so its cookies, its cache and its
 * storage are not the ones the normal browser uses and cannot be read from it.
 * Nothing is written to history, form data or titles, and when the last private
 * tab closes everything this process kept is wiped.
 *
 * This is the route Android 9 and later supports: WebView keeps one data
 * directory per process, so a separate process is what a separate store means
 * on those phones.
 */
class PrivateActivity : AppCompatActivity() {

    private lateinit var web: WebView
    private lateinit var address: EditText
    private lateinit var progress: ProgressBar
    private lateinit var hint: TextView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        // Before this session shows anything, take away whatever an earlier one
        // may have left: a killed process never ran its own clean-up.
        PrivateSession.wipe(this)
        setContentView(buildScreen())
        Night.applyBars(this)
        lockIfAsked()

        val settings = web.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.saveFormData = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.mediaPlaybackRequiresUserGesture = true
        settings.cacheMode = WebSettings.LOAD_NO_CACHE
        // The size he picked holds in a private tab too.
        settings.textZoom = Prefs.textZoom
        web.setBackgroundColor(Color.parseColor("#121216"))

        WebEngine.enablePasskeys(web)
        web.webViewClient = object : WebViewClient() {
            override fun onRenderProcessGone(
                view: WebView,
                detail: android.webkit.RenderProcessGoneDetail?
            ): Boolean {
                // The engine died, not the private tab: it comes back on the
                // same address, still in its own process, nothing recorded.
                val address = view.url
                WebEngine.rendererGone(view, detail)
                val again = android.content.Intent(this@PrivateActivity, PrivateActivity::class.java)
                if (!address.isNullOrBlank() && address != "about:blank") {
                    again.putExtra("url", address)
                }
                startActivity(again)
                finish()
                return true
            }

            override fun onPageFinished(view: WebView, url: String?) {
                super.onPageFinished(view, url)
                progress.visibility = View.GONE
                if (!url.isNullOrBlank()) address.setText(Urls.prettyReadable(url))
                // The hiding rules for this site, for the ones the start of the
                // page was too early for.
                hideHere(view, url)
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(view, url, favicon)
                progress.visibility = View.VISIBLE
                pageHost = Urls.host(url)
            }

            /**
             * The same shield as the rest of Bab: the same lists, the same
             * sites he switched it off for. A private tab is not a way round a
             * choice he made about a site.
             */
            override fun shouldInterceptRequest(
                view: WebView,
                request: android.webkit.WebResourceRequest
            ): android.webkit.WebResourceResponse? {
                try {
                    if (!Prefs.adsEnabled || request.isForMainFrame) return null
                    val host = pageHost
                    if (host.isEmpty() || Prefs.adsOffFor(host)) return null
                    val engine = Ads.engine(this@PrivateActivity)
                    if (engine.size == 0) return null
                    val url = request.url.toString()
                    val kind = Ads.kindOf(request.requestHeaders?.get("Accept"))
                    if (engine.blocks(url, host, kind)) {
                        Ads.noteBlocked(host)
                        return android.webkit.WebResourceResponse(
                            "text/plain", "utf-8", java.io.ByteArrayInputStream(ByteArray(0))
                        )
                    }
                } catch (e: Throwable) {
                    // A page must never fail because the shield did.
                }
                return null
            }
        }
        startShield()

        val start = intent?.getStringExtra("url")
        web.loadUrl(if (start.isNullOrBlank()) "about:blank" else start)
    }

    /** The site the page in this tab is on, read before any request goes out. */
    @Volatile
    private var pageHost: String = ""

    /**
     * Reads the lists off the main thread, then puts the hiding rules in place
     * for the page at its very start. A page that loads before they are ready
     * still gets them when it finishes.
     */
    private fun startShield() {
        if (!Prefs.adsEnabled) return
        Thread {
            try {
                Ads.engine(this)
                val cosmetic = Ads.cosmetic(this)
                val code = cosmetic.documentStartScript(Prefs.adsOffForSet())
                runOnUiThread {
                    try {
                        if (code != null && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                            shieldScript = WebViewCompat.addDocumentStartJavaScript(web, code, setOf("*"))
                        }
                        hideHere(web, web.url)
                    } catch (e: Throwable) {
                        CrashLog.record(this, "putting the shield on a private tab", e)
                    }
                }
            } catch (e: Throwable) {
                CrashLog.record(this, "getting the shield ready in a private tab", e)
            }
        }.start()
    }

    private var shieldScript: ScriptHandler? = null

    /** This site's own hiding rules, once the page is there. */
    private fun hideHere(view: WebView, url: String?) {
        try {
            if (!Prefs.adsEnabled) return
            val host = Urls.host(url)
            if (host.isEmpty() || Prefs.adsOffFor(host)) return
            val cosmetic = Ads.cosmeticIfLoaded() ?: return
            val code = cosmetic.pageScript(host, withGeneric = true) ?: return
            view.evaluateJavascript(code, null)
        } catch (e: Throwable) {
            CrashLog.record(this, "hiding ads in a private tab", e)
        }
    }

    /** The screen, in the app's own shapes, with a plain marker that it is private. */
    private fun buildScreen(): View {
        val root = FrameLayout(this)
        val backdrop = BackdropView(this)
        root.addView(
            backdrop,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        val column = LinearLayout(this)
        column.orientation = LinearLayout.VERTICAL
        column.fitsSystemWindows = true

        val header = LinearLayout(this)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        header.setPadding(dp(6), dp(8), dp(12), dp(6))

        val close = ImageView(this)
        close.setImageResource(R.drawable.ic_close)
        close.setColorFilter(getColor(R.color.text_primary))
        close.setPadding(dp(10), dp(10), dp(10), dp(10))
        close.contentDescription = "Close the private tab"
        close.setOnClickListener { finish() }
        header.addView(close, LinearLayout.LayoutParams(dp(40), dp(40)))

        val title = TextView(this)
        title.text = "Private tab"
        title.setTextColor(getColor(R.color.text_primary))
        title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16f)
        title.setPadding(dp(6), 0, 0, 0)
        header.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val marker = TextView(this)
        marker.text = "Not saved"
        marker.setTextColor(getColor(R.color.accent))
        marker.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
        header.addView(marker)

        column.addView(header)

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setBackgroundResource(R.drawable.bg_find)
        val barParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46))
        barParams.setMargins(dp(10), 0, dp(10), dp(8))
        bar.layoutParams = barParams
        bar.setPadding(dp(14), 0, dp(4), 0)

        address = EditText(this)
        address.hint = "Search or enter address"
        address.setSingleLine(true)
        address.setTextColor(getColor(R.color.text_primary))
        address.setHintTextColor(getColor(R.color.text_secondary))
        address.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f)
        address.setBackgroundColor(Color.TRANSPARENT)
        address.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_GO
        address.setOnEditorActionListener { _, _, _ ->
            go()
            true
        }
        bar.addView(address, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))

        val goButton = TextView(this)
        goButton.text = "Go"
        goButton.setTextColor(getColor(R.color.accent))
        goButton.setPadding(dp(14), 0, dp(14), 0)
        goButton.gravity = Gravity.CENTER
        goButton.setOnClickListener { go() }
        bar.addView(
            goButton,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        column.addView(bar)

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        progress.isIndeterminate = false
        progress.visibility = View.GONE
        column.addView(progress, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2)))

        val webHolder = FrameLayout(this)
        web = WebView(this)
        webHolder.addView(
            web,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        column.addView(webHolder, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        hint = TextView(this)
        hint.text = "Private tab   ·   a new private tab never sees an old one"
        hint.setTextColor(getColor(R.color.text_secondary))
        hint.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11f)
        hint.gravity = Gravity.CENTER
        hint.setPadding(0, dp(8), 0, dp(10))
        column.addView(hint)

        root.addView(
            column,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        return root
    }

    private fun go() {
        val typed = address.text?.toString().orEmpty().trim()
        if (typed.isEmpty()) return
        val target = if (Urls.looksLikeUrl(typed)) Urls.normalize(typed, Prefs.engine)
        else Urls.searchUrl(typed, Prefs.engine)
        web.loadUrl(target)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) {
            web.goBack()
            return
        }
        super.onBackPressed()
    }

    /**
     * Everything this process kept goes with it: cookies, site storage and the
     * cache. The data directory belongs to the private process alone, so the
     * normal browser is untouched by this.
     */
    /** Hidden while it waits for the phone's lock, when he asked for that. */
    private var unlocking = false
    private var wentAway = false

    private fun lockIfAsked() {
        if (!Prefs.lockPrivate || unlocking) return
        val content = findViewById<View>(android.R.id.content) ?: return
        unlocking = true
        content.visibility = View.INVISIBLE
        BabLock.ask(this, "Unlock private tab", ok = {
            unlocking = false
            content.visibility = View.VISIBLE
        }, no = {
            unlocking = false
            finish()
        })
    }

    override fun onStop() {
        super.onStop()
        // Gone from the screen (not just turned): it asks again on the way back.
        if (!isChangingConfigurations) wentAway = true
    }

    override fun onRestart() {
        super.onRestart()
        if (wentAway) {
            wentAway = false
            lockIfAsked()
        }
    }

    override fun onDestroy() {
        try {
            PrivateSession.wipe(this, web)
            web.destroy()
        } catch (e: Throwable) {
            CrashLog.record(this, "clearing a private tab", e)
        }
        super.onDestroy()
    }
}
