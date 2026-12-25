package com.islamws.bab

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

/**
 * A site from the Home screen, as an app: the page fills the screen, the
 * status bar takes the site's colour, and there is no address bar. Links to
 * the same site stay here; anything else opens in Bab. A small button in the
 * corner has Reload, Open in Bab, Copy link and Share.
 */
class WebAppActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_ID = "webapp_id"
    }

    private lateinit var web: WebView
    private lateinit var progress: ProgressBar
    private var app: WebApps.App? = null
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var fullView: View? = null
    private lateinit var root: FrameLayout

    private val pickFiles = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val callback = fileCallback ?: return@registerForActivityResult
        fileCallback = null
        callback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data))
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        val found = WebApps.find(this, intent?.getStringExtra(EXTRA_ID) ?: intent?.data?.host)
        if (found == null) {
            Toast.makeText(this, Lang.t("This app was removed from Bab"), Toast.LENGTH_LONG).show()
            finish()
            return
        }
        app = found

        root = FrameLayout(this)
        root.setBackgroundColor(if (Night.isOn()) Color.parseColor("#121216") else Color.WHITE)
        web = WebView(this)
        root.addView(web, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        progress.isIndeterminate = true
        progress.visibility = View.GONE
        root.addView(progress, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3), Gravity.TOP))
        root.addView(menuButton(), FrameLayout.LayoutParams(dp(36), dp(36), Gravity.TOP or Gravity.END).also {
            it.topMargin = dp(6)
            it.marginEnd = dp(6)
        })
        setContentView(root)
        root.setOnApplyWindowInsetsListener { v, insets ->
            @Suppress("DEPRECATION")
            v.setPadding(0, insets.systemWindowInsetTop, 0, insets.systemWindowInsetBottom)
            insets
        }

        window.statusBarColor = found.colour
        window.navigationBarColor = if (Night.isOn()) Color.parseColor("#121216") else Color.WHITE
        // His own card in Recents, with the site's name and picture.
        try {
            val file = WebApps.iconFile(this, found.id)
            val icon = if (file.exists()) BitmapFactory.decodeFile(file.path) else null
            @Suppress("DEPRECATION")
            setTaskDescription(ActivityManager.TaskDescription(found.name, icon, found.colour or 0xFF000000.toInt()))
        } catch (e: Throwable) {
        }

        val s = web.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.useWideViewPort = true
        s.loadWithOverviewMode = true
        s.builtInZoomControls = true
        s.displayZoomControls = false
        s.mediaPlaybackRequiresUserGesture = false
        s.cacheMode = WebSettings.LOAD_DEFAULT
        s.textZoom = SiteText.zoomFor(Urls.host(found.start))
        // The same name Bab's tabs send, so the site sees the same browser.
        val systemUa = WebSettings.getDefaultUserAgent(this)
        s.userAgentString = if (Prefs.googleInside) UserAgents.plainBrowser(systemUa) else systemUa
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)

        WebEngine.enablePasskeys(web)
        web.webViewClient = object : WebViewClient() {
            override fun onRenderProcessGone(
                view: WebView,
                detail: android.webkit.RenderProcessGoneDetail?
            ): Boolean {
                // The engine died under the app: it restarts on its own
                // address instead of taking Bab down with it.
                WebEngine.rendererGone(view, detail)
                val again = Intent(this@WebAppActivity, WebAppActivity::class.java)
                again.putExtra(EXTRA_ID, app?.id)
                startActivity(again)
                finish()
                return true
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                val scheme = request.url.scheme?.lowercase()
                if (scheme != "http" && scheme != "https") {
                    // tel:, mailto:, intent: and the like go to the phone.
                    return try {
                        startActivity(Intent(Intent.ACTION_VIEW, request.url))
                        true
                    } catch (e: Throwable) {
                        true
                    }
                }
                if (!request.isForMainFrame) return false
                if (inScope(url)) return false
                openInBab(url)
                return true
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                progress.visibility = View.VISIBLE
            }

            override fun onPageFinished(view: WebView, url: String?) {
                progress.visibility = View.GONE
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                view: WebView,
                callback: ValueCallback<Array<Uri>>,
                params: FileChooserParams
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = callback
                return try {
                    pickFiles.launch(params.createIntent())
                    true
                } catch (e: Throwable) {
                    fileCallback = null
                    false
                }
            }

            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                fullView?.let { root.removeView(it) }
                fullView = view
                root.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }

            override fun onHideCustomView() {
                fullView?.let { root.removeView(it) }
                fullView = null
            }
        }
        // A download is Bab's job: it has the queue, the resume and the folder.
        web.setDownloadListener { url, _, _, _, _ -> openInBab(url) }

        val state = savedInstanceState?.getBundle("web")
        if (state != null) web.restoreState(state) else web.loadUrl(found.start)
    }

    private fun inScope(url: String): Boolean {
        val here = app ?: return true
        return DesktopSite.key(Urls.host(url)) == here.scope
    }

    private fun openInBab(url: String) {
        try {
            startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .setClass(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Throwable) {
            Toast.makeText(this, Lang.t("Bab could not open that link"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun menuButton(): View {
        val button = ImageView(this)
        button.setImageResource(R.drawable.ic_more)
        button.setColorFilter(Color.WHITE)
        button.setPadding(dp(8), dp(8), dp(8), dp(8))
        val shape = android.graphics.drawable.GradientDrawable()
        shape.shape = android.graphics.drawable.GradientDrawable.OVAL
        shape.setColor(0x55000000)
        button.background = shape
        button.alpha = 0.75f
        button.contentDescription = "App menu"
        button.setOnClickListener { showMenu() }
        return button
    }

    private fun showMenu() {
        val url = web.url ?: app?.start ?: return
        val sheet = Panel.sheet(this)
        sheet.title(app?.name ?: "App")
        sheet.row("Reload") { web.reload() }
        sheet.row("Open in Bab", sub = "With the address bar and your tabs") { openInBab(url) }
        sheet.row("Copy link") {
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                .setPrimaryClip(ClipData.newPlainText("Bab", LinkCleaner.forSharing(url)))
            Toast.makeText(this, Lang.t("Copied"), Toast.LENGTH_SHORT).show()
        }
        sheet.row("Share") {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, LinkCleaner.forSharing(url)), null))
        }
        sheet.show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::web.isInitialized) {
            val b = Bundle()
            web.saveState(b)
            outState.putBundle("web", b)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (fullView != null) {
            (web.webChromeClient as? WebChromeClient)?.onHideCustomView()
            return
        }
        if (::web.isInitialized && web.canGoBack()) {
            web.goBack()
            return
        }
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
    }

    override fun onDestroy() {
        if (::web.isInitialized) {
            (web.parent as? ViewGroup)?.removeView(web)
            web.destroy()
        }
        super.onDestroy()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
