package com.islamws.bab

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PromptDelegate
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebResponse

/**
 * The Google tab: Google and YouTube in Firefox's engine (GeckoView).
 *
 * Google refuses to let anyone sign in inside an Android WebView, which is
 * what every Bab tab is. It does allow Firefox's engine, so his account lives
 * here: he signs in once, and YouTube with his subscriptions, playlists and
 * saved videos opens signed in from then on. Nothing here pretends to be
 * another browser; it is a real one.
 *
 * Only Google's and YouTube's pages stay in this tab. A link to any other
 * site goes back to Bab.
 */
class GeckoActivity : AppCompatActivity() {

    private var session: GeckoSession? = null
    private lateinit var view: GeckoView
    private lateinit var bar: View
    private lateinit var title: TextView
    private lateinit var host: TextView
    private lateinit var progress: ProgressBar
    private var canGoBack = false
    private var fullScreen = false
    private var currentUrl: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val runtime = Gecko.runtime(this)
        if (runtime == null) {
            Toast.makeText(this, "The Google tab needs a 64-bit phone", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        buildViews()
        Night.applyBars(this)
        val opened = GeckoSession()
        wire(opened)
        opened.open(runtime)
        view.setSession(opened)
        session = opened
        opened.loadUri(startUrl(intent))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        session?.loadUri(startUrl(intent))
    }

    private fun startUrl(intent: Intent?): String =
        intent?.dataString?.takeIf { it.startsWith("http") } ?: "https://m.youtube.com/"

    /**
     * The same face as every Bab page: the page fills the screen, a thin
     * progress line at the top, and Bab's own pill at the bottom - back,
     * search, the site, and the tab count that leads back to his tabs.
     */
    private fun buildViews() {
        val root = android.widget.FrameLayout(this)
        root.fitsSystemWindows = true
        root.setBackgroundColor(getColor(R.color.bg_default))

        view = GeckoView(this)
        root.addView(view, android.widget.FrameLayout.LayoutParams(MATCH, MATCH))

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        progress.max = 100
        progress.progressTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.accent))
        progress.visibility = View.GONE
        root.addView(progress, android.widget.FrameLayout.LayoutParams(MATCH, dp(3), Gravity.TOP))

        // Kept for the page's name; the pill shows the site, as Bab's does.
        title = TextView(this)

        val pill = LinearLayout(this)
        pill.orientation = LinearLayout.HORIZONTAL
        pill.gravity = Gravity.CENTER_VERTICAL
        pill.setBackgroundResource(R.drawable.bg_pill)
        pill.setPadding(dp(2), 0, dp(6), 0)
        pill.elevation = dp(4).toFloat()
        pill.addView(pillIcon(R.drawable.ic_back, "Back", 40, 10, R.color.text_primary) { goBack() })
        pill.addView(pillIcon(R.drawable.ic_search, "Search", 34, 7, R.color.text_secondary) { showAddress() })
        host = TextView(this)
        host.setTextColor(getColor(R.color.text_primary))
        host.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        host.maxLines = 1
        host.ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
        host.maxWidth = dp(200)
        host.minWidth = dp(60)
        host.gravity = Gravity.CENTER_VERTICAL
        host.setPadding(dp(2), 0, dp(6), 0)
        host.text = "YouTube"
        host.setOnClickListener { showAddress() }
        host.setOnLongClickListener { showMenu(); true }
        pill.addView(host, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, MATCH))
        val count = TextView(this)
        count.setBackgroundResource(R.drawable.bg_chip)
        count.gravity = Gravity.CENTER
        count.setTextColor(getColor(R.color.text_primary))
        count.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        count.contentDescription = "Tabs"
        count.text = babTabCount().toString()
        count.setOnClickListener { showBabTabs() }
        count.setOnLongClickListener { showMenu(); true }
        pill.addView(count, LinearLayout.LayoutParams(dp(34), dp(26)))
        val pillParams = android.widget.FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(50), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        )
        pillParams.bottomMargin = dp(10)
        root.addView(pill, pillParams)
        bar = pill
        setContentView(root)
    }

    private fun pillIcon(icon: Int, label: String, width: Int, pad: Int, tint: Int, onClick: () -> Unit): ImageView {
        val image = ImageView(this)
        image.setImageResource(icon)
        image.contentDescription = label
        image.imageTintList = android.content.res.ColorStateList.valueOf(getColor(tint))
        image.setPadding(dp(pad), dp(pad), dp(pad), dp(pad))
        val touch = TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, touch, true)
        image.setBackgroundResource(touch.resourceId)
        image.setOnClickListener { onClick() }
        image.setOnLongClickListener { showMenu(); true }
        image.layoutParams = LinearLayout.LayoutParams(dp(width), dp(40))
        return image
    }

    /** The tabs he has in Bab, as the pill there counts them. */
    private fun babTabCount(): Int = try {
        Prefs.lastTabs.split("\n").count { it.isNotBlank() }.coerceAtLeast(1)
    } catch (e: Throwable) {
        1
    }

    /** The tab count goes back to Bab, with its tabs open. */
    private fun showBabTabs() {
        try {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_OPEN_TABS, true)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            )
        } catch (e: Throwable) {
            finish()
        }
    }

    /**
     * The address, as Bab's pill opens it: type a site or a search, or pick one
     * of the Google tab's own places.
     */
    private fun showAddress() {
        val sheet = Panel.sheet(this)
        sheet.title("Search or type an address")
        sheet.input("Search or type an address", currentUrl) { typed -> go(typed); sheet.dismiss() }
        sheet.rowIcon("Reload", null, R.drawable.ic_refresh) { session?.reload() }
        sheet.rowIcon("YouTube", "Your subscriptions, playlists and saved videos", R.drawable.ic_video) {
            session?.loadUri("https://m.youtube.com/")
        }
        sheet.rowIcon("Your Google account", "Sign in or out, and manage the account", R.drawable.ic_key) {
            session?.loadUri("https://myaccount.google.com/")
        }
        sheet.rowIcon("More", null, R.drawable.ic_more) { showMenu() }
        sheet.show()
    }

    /** What he typed: Google's and YouTube's pages stay here, anything else opens in Bab. */
    private fun go(typed: String) {
        val url = Urls.normalize(typed, Prefs.engine)
        if (url.isBlank()) return
        if (GeckoHosts.staysInGoogleTab(url)) session?.loadUri(url) else openInBab(url)
    }

    private fun showMenu() {
        val sheet = Panel.sheet(this)
        sheet.title("Google tab")
        sheet.rowIcon("YouTube", "Your subscriptions, playlists and saved videos", R.drawable.ic_video) {
            session?.loadUri("https://m.youtube.com/")
        }
        sheet.rowIcon("Your Google account", "Sign in or out, and manage the account", R.drawable.ic_key) {
            session?.loadUri("https://myaccount.google.com/")
        }
        sheet.rowIcon("Open this page in Bab", null, R.drawable.ic_open_tab) {
            if (currentUrl.startsWith("http")) openInBab(currentUrl)
        }
        sheet.rowIcon("Close the Google tab", "Back to Bab; you stay signed in", R.drawable.ic_close) { finish() }
        sheet.rowIcon("Copy the address", null, R.drawable.ic_copy) {
            try {
                getSystemService(android.content.ClipboardManager::class.java)
                    ?.setPrimaryClip(android.content.ClipData.newPlainText("link", currentUrl))
                toast("Copied")
            } catch (e: Throwable) {
                toast("Could not copy")
            }
        }
        sheet.row(
            "Why this tab",
            sub = "Google allows signing in to Firefox's engine but not to the one Bab's other tabs use"
        ) {}
        sheet.show()
    }

    private fun wire(s: GeckoSession) {
        s.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                currentUrl = url ?: ""
                host.text = Urls.host(url).ifEmpty { "YouTube" }
            }

            override fun onCanGoBack(session: GeckoSession, can: Boolean) {
                canGoBack = can
            }

            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny> {
                if (GeckoHosts.staysInGoogleTab(request.uri)) return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                // Another site: it opens in Bab, where the shield and the rest are.
                openInBab(request.uri)
                return GeckoResult.fromValue(AllowOrDeny.DENY)
            }

            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                // A page asking for a new window: Google's own pages stay here,
                // the rest go to Bab.
                if (GeckoHosts.staysInGoogleTab(uri)) session.loadUri(uri) else openInBab(uri)
                return null
            }
        }
        s.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, newTitle: String?) {
                title.text = newTitle?.takeIf { it.isNotBlank() } ?: "Google"
            }

            override fun onFullScreen(session: GeckoSession, full: Boolean) {
                setFullScreen(full)
            }

            override fun onCloseRequest(session: GeckoSession) {
                finish()
            }

            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                // A file: Bab's own downloader takes it.
                try {
                    val name = Urls.fileNameFrom(
                        response.uri, response.headers["Content-Disposition"], response.headers["Content-Type"]
                    )
                    DownloadService.enqueue(this@GeckoActivity, response.uri, name, response.headers["Content-Type"], 0)
                    toast("Saving $name")
                } catch (e: Throwable) {
                    CrashLog.record(this@GeckoActivity, "a download from the Google tab", e)
                }
            }

            override fun onCrash(session: GeckoSession) {
                toast("The page stopped; reloading")
                restart()
            }

            override fun onKill(session: GeckoSession) {
                restart()
            }
        }
        s.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onProgressChange(session: GeckoSession, value: Int) {
                progress.progress = value
                progress.visibility = if (value in 1..99) View.VISIBLE else View.GONE
            }
        }
        s.promptDelegate = Prompts()
    }

    /** The engine's page process went away: a fresh session on the same address. */
    private fun restart() {
        val runtime = Gecko.runtime(this) ?: return
        val url = currentUrl.ifEmpty { startUrl(intent) }
        session?.close()
        val fresh = GeckoSession()
        wire(fresh)
        fresh.open(runtime)
        view.setSession(fresh)
        session = fresh
        fresh.loadUri(url)
    }

    /** The page's alerts, questions and drop-down lists, as the app's own dialogs. */
    private inner class Prompts : PromptDelegate {
        override fun onAlertPrompt(
            session: GeckoSession,
            prompt: PromptDelegate.AlertPrompt
        ): GeckoResult<PromptResponse> {
            val result = GeckoResult<PromptResponse>()
            AlertDialog.Builder(this@GeckoActivity)
                .setTitle(prompt.title)
                .setMessage(prompt.message)
                .setPositiveButton("OK") { _, _ -> result.complete(prompt.dismiss()) }
                .setOnCancelListener { result.complete(prompt.dismiss()) }
                .show()
            return result
        }

        override fun onButtonPrompt(
            session: GeckoSession,
            prompt: PromptDelegate.ButtonPrompt
        ): GeckoResult<PromptResponse> {
            val result = GeckoResult<PromptResponse>()
            AlertDialog.Builder(this@GeckoActivity)
                .setTitle(prompt.title)
                .setMessage(prompt.message)
                .setPositiveButton("OK") { _, _ ->
                    result.complete(prompt.confirm(PromptDelegate.ButtonPrompt.Type.POSITIVE))
                }
                .setNegativeButton("Cancel") { _, _ ->
                    result.complete(prompt.confirm(PromptDelegate.ButtonPrompt.Type.NEGATIVE))
                }
                .setOnCancelListener { result.complete(prompt.dismiss()) }
                .show()
            return result
        }

        override fun onTextPrompt(
            session: GeckoSession,
            prompt: PromptDelegate.TextPrompt
        ): GeckoResult<PromptResponse> {
            val result = GeckoResult<PromptResponse>()
            val input = EditText(this@GeckoActivity)
            input.setText(prompt.defaultValue ?: "")
            AlertDialog.Builder(this@GeckoActivity)
                .setTitle(prompt.title)
                .setMessage(prompt.message)
                .setView(input)
                .setPositiveButton("OK") { _, _ -> result.complete(prompt.confirm(input.text.toString())) }
                .setNegativeButton("Cancel") { _, _ -> result.complete(prompt.dismiss()) }
                .setOnCancelListener { result.complete(prompt.dismiss()) }
                .show()
            return result
        }

        override fun onChoicePrompt(
            session: GeckoSession,
            prompt: PromptDelegate.ChoicePrompt
        ): GeckoResult<PromptResponse> {
            val result = GeckoResult<PromptResponse>()
            // Groups are read flat: a heading is shown but cannot be picked.
            val flat = ArrayList<PromptDelegate.ChoicePrompt.Choice>()
            fun walk(items: Array<PromptDelegate.ChoicePrompt.Choice>?) {
                items?.forEach { choice ->
                    if (choice.separator) return@forEach
                    if (choice.items != null) walk(choice.items) else flat.add(choice)
                }
            }
            walk(prompt.choices)
            val labels = flat.map { it.label ?: "" }.toTypedArray()
            var answered = false
            fun answer(response: PromptResponse) {
                if (answered) return
                answered = true
                result.complete(response)
            }
            val builder = AlertDialog.Builder(this@GeckoActivity).setTitle(prompt.title)
            if (prompt.type == PromptDelegate.ChoicePrompt.Type.MULTIPLE) {
                val picked = BooleanArray(flat.size) { flat[it].selected }
                builder.setMultiChoiceItems(labels, picked) { _, which, on -> picked[which] = on }
                builder.setPositiveButton("OK") { _, _ ->
                    answer(prompt.confirm(flat.filterIndexed { i, _ -> picked[i] }.toTypedArray()))
                }
            } else {
                val current = flat.indexOfFirst { it.selected }
                builder.setSingleChoiceItems(labels, current) { dialog, which ->
                    answer(prompt.confirm(flat[which]))
                    dialog.dismiss()
                }
            }
            builder.setOnDismissListener { answer(prompt.dismiss()) }
            builder.show()
            return result
        }
    }

    private fun setFullScreen(full: Boolean) {
        fullScreen = full
        bar.visibility = if (full) View.GONE else View.VISIBLE
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.let { c ->
                if (full) {
                    c.hide(WindowInsets.Type.systemBars())
                    c.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                } else {
                    c.show(WindowInsets.Type.systemBars())
                }
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = if (full) {
                View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            } else {
                0
            }
        }
    }

    private fun goBack() {
        when {
            fullScreen -> session?.exitFullScreen()
            canGoBack -> session?.goBack()
            else -> finish()
        }
    }

    @Deprecated("Back is handled here for every Android version Bab runs on")
    override fun onBackPressed() {
        if (fullScreen || canGoBack) {
            goBack()
            return
        }
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    private fun openInBab(url: String) {
        try {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .setAction(Intent.ACTION_VIEW)
                    .setData(Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        } catch (e: Throwable) {
            toast("Bab could not open that link")
        }
    }

    override fun onDestroy() {
        try {
            session?.close()
        } catch (e: Throwable) {
            // Already gone.
        }
        session = null
        super.onDestroy()
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT

        fun open(context: Context, url: String) {
            context.startActivity(
                Intent(context, GeckoActivity::class.java)
                    .setData(Uri.parse(url))
            )
        }
    }
}

/** Firefox's engine: one per app, started the first time the Google tab opens. */
object Gecko {

    /** Bab carries the engine for 64-bit ARM, which nearly every phone is. */
    fun available(): Boolean = Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }

    @Volatile
    private var failed = false

    @Volatile
    private var shieldAsked = false

    fun runtime(context: Context): GeckoRuntime? {
        if (!available() || failed) return null
        return try {
            val runtime = GeckoRuntime.getDefault(context.applicationContext)
            if (!shieldAsked) {
                shieldAsked = true
                addShield(context.applicationContext, runtime)
            }
            runtime
        } catch (e: Throwable) {
            failed = true
            CrashLog.record(context, "starting the Google tab's engine", e)
            null
        }
    }

    /** uBlock Origin's own id; only it is ever approved without a question. */
    private const val UBLOCK_ID = "uBlock0@raymondhill.net"
    private const val UBLOCK_XPI = "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi"

    /**
     * The Google tab's ad blocker: Bab's shield lives in WebView, so this tab
     * gets uBlock Origin from Mozilla's add-on store, signed by Mozilla. It is
     * fetched once, while the shield is on, and kept up to date by the engine.
     */
    private fun addShield(context: Context, runtime: GeckoRuntime) {
        try {
            val controller = runtime.webExtensionController
            controller.promptDelegate = object : org.mozilla.geckoview.WebExtensionController.PromptDelegate {
                override fun onInstallPromptRequest(
                    extension: org.mozilla.geckoview.WebExtension,
                    permissions: Array<String>,
                    origins: Array<String>,
                    dataCollection: Array<String>
                ): GeckoResult<org.mozilla.geckoview.WebExtension.PermissionPromptResponse> {
                    val ours = extension.id == UBLOCK_ID
                    return GeckoResult.fromValue(
                        org.mozilla.geckoview.WebExtension.PermissionPromptResponse(ours, false, false)
                    )
                }

                override fun onUpdatePrompt(
                    extension: org.mozilla.geckoview.WebExtension,
                    permissions: Array<String>,
                    origins: Array<String>,
                    dataCollection: Array<String>
                ): GeckoResult<AllowOrDeny> = GeckoResult.fromValue(
                    if (extension.id == UBLOCK_ID) AllowOrDeny.ALLOW else AllowOrDeny.DENY
                )
            }
            if (!Prefs.adsEnabled) return
            controller.list().accept({ installed ->
                if (installed?.any { it.id == UBLOCK_ID } == true) return@accept
                controller.install(UBLOCK_XPI).accept(
                    { /* in place from now on */ },
                    { e -> CrashLog.record(context, "adding uBlock Origin to the Google tab", e ?: Exception("no reason")) }
                )
            }, { e -> CrashLog.record(context, "listing the Google tab's extensions", e ?: Exception("no reason")) })
        } catch (e: Throwable) {
            CrashLog.record(context, "adding the Google tab's ad blocker", e)
        }
    }
}
