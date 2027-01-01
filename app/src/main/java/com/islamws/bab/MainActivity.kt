package com.islamws.bab

import android.annotation.SuppressLint
import android.app.Dialog
import android.app.DownloadManager
import android.print.PrintManager
import android.app.PictureInPictureParams
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Message
import android.util.Rational
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebChromeClient.FileChooserParams
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.ValueCallback
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.ScriptHandler
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/** The card that starts a new tab is not a tab, so it gets an id of its own. */
private const val CARD_NEW_TAB = -1

class MainActivity : AppCompatActivity() {

    private companion object {
        /** Cleared once per run of the app, not on every screen turn. */
        var cleanedThisRun = false
    }

    private lateinit var db: Db
    private lateinit var backdrop: BackdropView
    private lateinit var webContainer: FrameLayout
    private var mini: MiniPlayer? = null
    private lateinit var pullRefresh: androidx.swiperefreshlayout.widget.SwipeRefreshLayout

    /** The QR scanner: a link opens in a new tab, anything else is shown to copy or search. */
    private val qrScan = registerForActivityResult(com.journeyapps.barcodescanner.ScanContract()) { result ->
        val text = result?.contents ?: return@registerForActivityResult
        onQrScanned(text)
    }
    /** What he said into the microphone, searched or opened like typing it. */
    private val voiceSearch = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val said = result.data
            ?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()?.trim()
        if (result.resultCode == RESULT_OK && !said.isNullOrEmpty()) {
            openAddress()
            addressInput.setText(said)
            submitAddress()
        }
    }
    private lateinit var progress: ProgressBar
    private lateinit var pillTitle: TextView
    private lateinit var tabCount: TextView
    private var tabsOverlay: FrameLayout? = null
    private var tabsCards: LinearLayout? = null

    /** The list the cards live in: it owns the touch before the sheet can. */
    private var tabsScroll: ScrollView? = null
    private var tabsCountLine: TextView? = null

    /** The tab whose sound owns the notification, and the ones making any. */
    private var soundOwner: Int = -1
    private val soundTabs = HashSet<Int>()
    private val mediaTicker = android.os.Handler(android.os.Looper.getMainLooper())
    private var mediaWatchOn = false

    /** When a sign-in was last handed to a browser, so a loop cannot storm. */
    private var lastHandoffAt: Long = 0L

    /** True while tabs are being restored, when nothing may open a browser. */
    private var restoringTabs = false

    /** The two ways out of a full switcher: empty tabs, or every tab. */
    private var tabsActions: LinearLayout? = null
    /** The search over his tabs, shown in the list look. */
    private var tabsFilterInput: EditText? = null
    private var tabsFilter = ""
    /** Close all, a new tab and done, along the bottom of the newer looks. */
    private var tabsBottomBar: LinearLayout? = null
    /** The spaces, as chips along the top of the tabs screen. */
    private var spacesRow: LinearLayout? = null

    /** Tabs closed in this session, newest last, so a sweep can be undone. */
    private val closedTabs = ArrayList<String>()
    private var tabsOpen = false

    /** Counts the times the stack was rebuilt, so a late fade cannot rebuild it twice. */
    private var stackGen = 0

    /** Above zero while several tabs change at once and the stack is rebuilt once at the end. */
    private var sheetBatching = 0
    private var pillHidden = false

    /** The address field opens once: a tap and a finished drag both land here. */
    private val addressReveal = Reveal()
    private var quietAddressText = false

    /**
     * The download question, while it is on screen. It is never saved: it lives
     * only as long as he is being asked, and it goes the moment he answers or
     * leaves the page.
     */
    private var prompt: Dialog? = null

    /** When a finger was last on the page: a download right after is his. */
    private var lastTouchAt = 0L

    /** The tabs screen rises once, however the pull ends. */
    private var tabsAnimating = false

    /** The pill's sideways flick, kept so the pull does not overwrite it. */
    private lateinit var pillSwipe: GestureDetector
    private var newTabPage: NewTabPage? = null
    private lateinit var backButton: ImageView
    private lateinit var bottomColumn: LinearLayout
    private lateinit var findWrap: LinearLayout
    private lateinit var findInput: EditText
    private lateinit var findCount: TextView
    private lateinit var fullscreenContainer: FrameLayout
    private lateinit var linkBadge: ImageView
    private lateinit var siteIcon: ImageView
    private lateinit var pill: LinearLayout

    /** The buttons he chose for the bar, in front of the tab count. */
    private var barExtra: LinearLayout? = null
    private var barExtraShown = ""
    private lateinit var pillRow: LinearLayout
    private lateinit var arcPrev: ArcView
    private lateinit var arcNext: ArcView
    private lateinit var readLine: ReadLine
    private lateinit var downloadRing: RingDrawable
    private var navBottom = 0
    private var stripColor: Int? = null
    private val stripCheck = Runnable { checkBottomBar() }
    private val ringReader = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var ringWatching = false
    private var ringTicks = 0

    /**
     * The ring around the download arrow follows the queue while Bab is on
     * screen: the database is read off the main thread every second, and an
     * unsized download's sweep moves in between.
     */
    private val ringTick = object : Runnable {
        override fun run() {
            if (!ringWatching) return
            if (ringTicks % 4 == 0) {
                try {
                    ringReader.execute {
                        val running = try {
                            db.jobs().filter { it.status == Jobs.RUNNING }.map { it.done to it.total }
                        } catch (e: Throwable) {
                            emptyList()
                        }
                        val fraction = DownloadRing.fraction(running)
                        runOnUiThread { downloadRing.fraction = fraction }
                    }
                } catch (e: Throwable) {
                    // A closed reader: nothing to follow.
                }
            }
            ringTicks++
            downloadRing.spin = (downloadRing.spin + 30f) % 360f
            linkBadge.postDelayed(this, 250)
        }
    }
    private lateinit var addressWrap: LinearLayout
    private lateinit var addressInput: EditText
    private lateinit var addressCopy: ImageView
    private lateinit var suggestions: LinearLayout

    private val tabs = java.util.concurrent.CopyOnWriteArrayList<Tab>()

    /** The page the browser is on, kept here so a background thread never has
     *  to ask a WebView anything. */
    @Volatile
    private var pageHost: String = ""

    @Volatile
    private var lastChromeUpdate: Long = 0L
    private var current = -1
    private var nextTabId = 1
    private var inReader = false
    private var readerSource = ""
    private var lastFind = ""
    private var fullscreenView: View? = null
    private var desktopUa: String = ""
    private var mobileUa: String = ""

    /** What the Google switch said when the names above were built. */
    private var uaForGoogleInside: Boolean? = null
    /** Popups and jumps to ad sites the shield stopped on this page. */
    @Volatile private var popupsStopped = 0
    @Volatile private var popupToldHere = false

    /** The card about a page that drew nothing, and the sites it has been shown for. */
    private var blankCard: Panel.Sheet? = null
    private val blankTold = HashSet<String>()
    @Volatile private var lastStoppedPopup: String? = null
    private var shieldScriptKey: String? = null
    private var shieldScriptCode: String? = null
    private var blockedHere = 0

    private inner class Tab(val id: Int) {
        lateinit var web: WebView
        var pinned: Boolean = false
        /** The space this tab is in (see Spaces); Main is "". */
        var space: String = Spaces.MAIN
        var title: String = ""
        var url: String = ""
        /** The address that failed, while its error page is on screen. */
        var failedUrl: String? = null
        /** The error page itself is loading: its start is not a new page. */
        var showingError = false
        var icon: android.graphics.Bitmap? = null

        /**
         * What the page looked like the last time he was on it, taken small, so
         * the switcher shows the page rather than a coloured strip. Null until
         * he has been on the tab once, and null again if the capture came back
         * empty, which is what a page drawn by the graphics card can do.
         */
        var preview: android.graphics.Bitmap? = null
        val links: MutableSet<String> =
            java.util.Collections.synchronizedSet(LinkedHashSet<String>())
        /** True while this tab's page is making sound. */
        var sound: Boolean = false

        fun hasSound(): Boolean = sound

        /** The extensions added at the very start of every page in this tab. */
        var startScript: ScriptHandler? = null
        var extensionsRevision: Int = -1
        /** The shield's hiding rules, added at the start of every page. */
        var shieldScript: ScriptHandler? = null
        /** YouTube's own ads, taken out of its pages from their first line. */
        var youTubeAdsScript: ScriptHandler? = null

        /** YouTube's watch page without comments, and its videos as a grid. */
        var youTubeLayoutScript: ScriptHandler? = null
        var youTubeLayoutOn: Boolean? = null
        var arabicAudioScript: ScriptHandler? = null
        var arabicAudioOn: Boolean? = null
        var shieldKey: String? = null
        /** Dark pages, put on before the page draws anything, so nothing flashes white. */
        var darkScript: ScriptHandler? = null

        /** The desktop width, put in before the page's own scripts run. */
        var desktopScript: ScriptHandler? = null
        var desktopOn: Boolean = false
        var darkOn: Boolean? = null
        /** Cookie boxes hidden from the first line of every page. */
        var cookieScript: ScriptHandler? = null
        var cookiesOn: Boolean? = null
        /** Asleep: the page let go, its address and history kept (see TabSleep). */
        var asleep: Boolean = false
        var sleepState: android.os.Bundle? = null
        var lastSeen: Long = System.currentTimeMillis()
        /** Where the tab is, asleep or awake: a sleeping tab's WebView has loaded nothing. */
        fun address(): String? = if (asleep) url else web.url
        /** The http address an https try stood in for, and for which site, and when. */
        var upgradedFrom: String? = null
        var upgradedHost: String = ""
        var upgradedAt: Long = 0L
        /** Whether his last tap on this page was on a real link, and when. */
        @Volatile var tapOnLink: Boolean = false
        @Volatile var tapAt: Long = 0L
        /** The page his last Back left, and when: how a redirect trap is noticed. */
        var lastBackFrom: String? = null
        var lastBackAt: Long = 0L
    }

    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var cameraUri: Uri? = null
    private var pendingPermission: ((Boolean) -> Unit)? = null

    /** What the page asked for when it opened the file chooser. */
    private val filePicker =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val callback = fileCallback
            fileCallback = null
            if (callback == null) return@registerForActivityResult
            try {
                val picked = ArrayList<Uri>()
                val data = result.data
                if (result.resultCode == RESULT_OK && data != null) {
                    val clip = data.clipData
                    if (clip != null) {
                        for (index in 0 until clip.itemCount) picked.add(clip.getItemAt(index).uri)
                    } else {
                        data.data?.let { picked.add(it) }
                    }
                }
                if (picked.isEmpty() && result.resultCode == RESULT_OK) cameraUri?.let { picked.add(it) }
                callback.onReceiveValue(if (picked.isEmpty()) null else picked.toTypedArray())
            } catch (e: Throwable) {
                CrashLog.record(this, "handing a chosen file to the page", e)
                callback.onReceiveValue(null)
            }
        }

    private val permissionPrompt =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
            val next = pendingPermission
            pendingPermission = null
            next?.invoke(granted.isNotEmpty() && granted.values.all { it })
        }

    private val libraryResult =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val url = result.data?.getStringExtra("url")
            if (!url.isNullOrEmpty()) load(url)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        db = Db.get(this)
        setContentView(R.layout.activity_main)
        // The ad lists are read, and fetched when a week old, away from the
        // screen; tabs pick them up when they are ready.
        warmShield()

        backdrop = findViewById(R.id.backdrop)
        webContainer = findViewById(R.id.webContainer)
        mini = MiniPlayer(this, webContainer) { page ->
            tabOf(page)?.let { back -> tabs.indexOf(back).takeIf { it >= 0 }?.let { selectTab(it) } }
        }
        pullRefresh = findViewById(R.id.pullRefresh)
        setUpPullRefresh()
        progress = findViewById(R.id.progress)
        pillTitle = findViewById(R.id.pillTitle)
        tabCount = findViewById(R.id.tabCount)
        backButton = findViewById(R.id.backButton)
        bottomColumn = findViewById(R.id.bottomColumn)
        findWrap = findViewById(R.id.findWrap)
        findInput = findViewById(R.id.findInput)
        findCount = findViewById(R.id.findCount)
        fullscreenContainer = findViewById(R.id.fullscreenContainer)
        linkBadge = findViewById(R.id.linkBadge)
        siteIcon = findViewById(R.id.siteIcon)
        pill = findViewById(R.id.pill)
        pillRow = findViewById(R.id.pillRow)
        arcPrev = findViewById(R.id.arcPrev)
        arcNext = findViewById(R.id.arcNext)
        arcNext.left = false
        // The arcs and the + take room from the title, so the row still fits
        // the narrowest phone: what is left of the width after the pill's
        // buttons, the arcs, the + and the margins.
        pillTitle.maxWidth = (resources.displayMetrics.widthPixels - dp(268)).coerceIn(dp(60), dp(200))
        downloadRing = RingDrawable(resources.displayMetrics.density)
        downloadRing.setColors(
            (getColor(R.color.text_secondary) and 0x00FFFFFF) or 0x33000000,
            getColor(R.color.accent)
        )
        linkBadge.background = downloadRing
        readLine = ReadLine(resources.displayMetrics.density)
        readLine.setColor(getColor(R.color.accent))
        pill.background = android.graphics.drawable.LayerDrawable(
            arrayOf(pill.background, readLine)
        )
        addressWrap = findViewById(R.id.addressWrap)
        addressInput = findViewById(R.id.addressInput)
        addressCopy = findViewById(R.id.addressCopy)
        suggestions = findViewById(R.id.suggestionList)

        // Chrome's own name, as Osiris and other WebView browsers send it: the
        // "wv" mark and Version/4.0 are what Google's sign-in refuses.
        rebuildUserAgents()
        applyInsets()
        wirePill()
        wireTabsDrag()
        wireFind()
        findViewById<View>(R.id.pipButton).setOnClickListener { enterPip() }
        // The arrow is the door to the download manager; holding it still offers
        // the links on the page he is reading, which is what it used to do on a tap.
        linkBadge.setOnClickListener { startActivity(Intent(this, DownloadsActivity::class.java)) }
        linkBadge.setOnLongClickListener { showLinks(); true }
        findViewById<View>(R.id.addressGo).setOnClickListener { submitAddress() }
        findViewById<View>(R.id.addressMic).setOnClickListener { startVoiceSearch() }
        addressCopy.setOnClickListener { copyAddress() }
        findViewById<View>(R.id.addressClose).setOnClickListener { closeAddress() }
        addressInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(text: android.text.Editable?) {
                val typed = text?.toString().orEmpty()
                suggestions.removeCallbacks(askForSuggestions)
                if (quietAddressText) {
                    // The address is being filled in for him: that is not a search,
                    // and a panel opening under it would move the field twice.
                    return
                }
                suggestions.postDelayed(askForSuggestions.apply { this.typed = typed }, 60)
            }
        })
        addressInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                submitAddress()
                true
            } else {
                false
            }
        }
        findViewById<View>(R.id.findClose).setOnClickListener { closeFind() }
        findViewById<View>(R.id.findNext).setOnClickListener { currentTab()?.web?.findNext(true) }
        findViewById<View>(R.id.findPrev).setOnClickListener { currentTab()?.web?.findNext(false) }

        Spaces.init(this)
        // "Clear when Bab closes": a start from nothing is a close he may never
        // have seen, so it is cleared here as well as on the way out.
        if (savedInstanceState == null && Prefs.clearOnExit && !cleanedThisRun) {
            cleanedThisRun = true
            clearOnExitNow()
        }
        val remembered = savedInstanceState?.getStringArrayList("tabs")
            ?: Prefs.lastTabs.split("\n").filter { it.isNotBlank() }
        val plan = try {
            Startup.plan(remembered, Prefs.crashedLastRun)
        } catch (e: Throwable) {
            Startup.Plan(emptyList(), false)
        }
        // Cleared here: this start got as far as the tabs, so the next one is a
        // normal one unless something crashes again.
        Prefs.crashedLastRun = false
        if (plan.recoveredFromCrash) Prefs.lastTabs = ""
        if (plan.tabs.isEmpty()) {
            newTab(null)
            if (plan.recoveredFromCrash) toast(Startup.RECOVERED)
        } else {
            restoringTabs = true
            val known = Spaces.all().mapTo(HashSet()) { it.id }
            val spaceOf = try {
                Spaces.spacesFor(plan.tabs, savedInstanceState?.getString("tab_spaces") ?: Spaces.lastTabs, known)
            } catch (e: Throwable) {
                plan.tabs.map { Spaces.MAIN }
            }
            plan.tabs.forEachIndexed { index, saved ->
                // A tab left on Google's sign-in comes back as a new tab: inside
                // Bab that page can only be Google's refusal, kept from last time.
                val url = saved.takeUnless { !Prefs.googleInside && GoogleSignIn.isSignIn(it) }
                try {
                    newTab(url, select = false, sleeping = index > 0, inSpace = spaceOf.getOrElse(index) { Spaces.MAIN })
                } catch (e: Throwable) {
                    // One tab that will not open must not stop the rest.
                    CrashLog.record(this, "restoring a tab", e)
                }
            }
            restoringTabs = false
            // When each tab was last opened survives a restart, so Close old
            // tabs can count days rather than starting over at every launch.
            if (savedInstanceState == null) {
                TabAutoClose.parse(Prefs.lastTabsSeen, tabs.size)?.forEachIndexed { i, at ->
                    if (at > 0L) tabs[i].lastSeen = at
                }
            }
            // He comes back to the space he was in, at its first tab.
            val wanted = Spaces.current
            val first = tabs.indexOfFirst { it.space == wanted }.takeIf { it >= 0 } ?: 0
            if (tabs.isNotEmpty()) selectTab(first) else newTab(null)
            closeOldTabs()
        }
        handleIntent(intent)
        Night.watch(nightWatcher)
        applyNightToEverything()
    }

    /** Runs whenever night mode is turned on or off, from here or from Settings. */
    private val nightWatcher: () -> Unit = { applyNightToEverything() }

    /**
     * Night mode, applied to every open tab at once. Turning it on darkens the
     * pages that a site drew light; turning it off gives the site its own
     * colours back. The bars follow, so the switch is visible either way.
     */
    private fun applyNightToEverything() {
        val on = Prefs.nightMode
        tabs.forEach { tab ->
            try {
                if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                    WebSettingsCompat.setAlgorithmicDarkeningAllowed(tab.web.settings, false)
                }
                tab.web.evaluateJavascript(if (on) WebScripts.DARK_JS else WebScripts.UNDARK_JS, null)
                pageBackground(tab.web, tab.address())
            } catch (e: Throwable) {
                CrashLog.record(this, "changing night mode on a tab", e)
            }
        }
        try {
            val light = !on
            WindowInsetsControllerCompat(window, window.decorView).apply {
                isAppearanceLightStatusBars = light
                isAppearanceLightNavigationBars = light
            }
            backdrop.refresh()
            barColors = null to null
            paintBars()
        } catch (e: Throwable) {
            CrashLog.record(this, "changing night mode on the bars", e)
        }
    }

    /**
     * What shows behind a page while it loads. A blank tab is see-through, so
     * the new-tab page and his background show. A website with night mode off
     * gets white behind it, the colour almost every site starts with: see-through
     * there showed the dark background for a moment before each white page,
     * a dark flash on every load. With night mode on the pages are darkened, so
     * the dark background behind them is already the right colour.
     */
    private fun pageBackground(web: WebView, url: String?) {
        try {
            val site = url != null && (url.startsWith("http://") || url.startsWith("https://"))
            web.setBackgroundColor(if (site && !Prefs.nightMode) Color.WHITE else Color.TRANSPARENT)
        } catch (e: Throwable) {
            // The look of the gap is not worth a crash.
        }
    }

    /** The last thing typed, so a slow suggestion cannot overwrite a newer one. */
    private var typedForSuggestions = ""
    private val askForSuggestions = object : Runnable {
        var typed: String = ""
        override fun run() {
            typedForSuggestions = typed
            showSuggestions(typed)
        }
    }

    /**
     * What he has been to before, under the address bar while he types. History
     * and bookmarks first, then the search engine, because searching is always
     * the fallback and it costs nothing to offer.
     */
    private fun showSuggestions(typed: String) {
        try {
            suggestions.removeAllViews()
            val query = typed.trim()
            if (query.isEmpty()) {
                suggestions.visibility = View.GONE
                return
            }
            if (Commands.isCommand(query)) {
                for (command in Commands.matching(query).take(8)) {
                    val row = suggestionRow(command.label, ">" + command.word, "")
                    row.setOnClickListener {
                        suggestions.visibility = View.GONE
                        addressInput.setText("")
                        closeAddress()
                        runCommand(command)
                    }
                    suggestions.addView(row)
                }
                suggestions.visibility =
                    if (suggestions.childCount > 0) View.VISIBLE else View.GONE
                return
            }
            // What the search engine suggests comes first, the way Google's own
            // box shows it; it fills in as soon as the answer arrives.
            val live = LinearLayout(this)
            live.orientation = LinearLayout.VERTICAL
            suggestions.addView(live)
            if (Prefs.searchSuggestions && !Urls.looksLikeUrl(query)) {
                val engine = Prefs.engine
                val fill = { words: List<String> -> fillLiveSuggestions(live, query, words) }
                val known = SearchSuggest.cached(query, engine)
                if (known != null) {
                    fill(known)
                } else {
                    SearchSuggest.ask(query, engine) { words ->
                        runOnUiThread {
                            // He has typed on since: this answer is for an older word.
                            if (typedForSuggestions.trim() == query && live.parent === suggestions) fill(words)
                        }
                    }
                }
            }
            // A page that is already open in another tab comes first, as a way
            // back to it instead of a second copy.
            val lower = query.lowercase()
            tabs.filterIndexed { i, tab ->
                i != current && !Tabs.isBlank(tab.address()) &&
                    (tab.title.lowercase().contains(lower) || tab.address().orEmpty().lowercase().contains(lower))
            }.take(2).forEach { tab ->
                val host = Urls.host(tab.address())
                val title = Urls.displayName(tab.title, host).ifEmpty { Urls.prettyReadable(tab.address()) }
                val where = if (tab.space != space) "  ·  in " + Spaces.find(tab.space).name else ""
                val row = suggestionRow("⇥  " + title, "Switch to this open tab" + where, tab.address().orEmpty())
                val tabId = tab.id
                row.setOnClickListener {
                    suggestions.visibility = View.GONE
                    addressInput.setText("")
                    closeAddress()
                    tabs.indexOfFirst { it.id == tabId }.takeIf { it >= 0 }?.let { selectTab(it) }
                }
                suggestions.addView(row)
            }
            val found = if (query.length < 2) emptyList() else db.suggest(query, 3)
            found.forEach { entry ->
                val host = Urls.host(entry.url)
                val title = Urls.displayName(entry.title, host).ifEmpty { Urls.prettyReadable(entry.url) }
                suggestions.addView(suggestionRow(title, host, entry.url))
            }
            val looksLikeAddress = Urls.looksLikeUrl(query)
            suggestions.addView(
                suggestionRow(
                    if (looksLikeAddress) query else "Search for \"" + query + "\"",
                    if (looksLikeAddress) "" else "Search",
                    if (looksLikeAddress) Urls.normalize(query, Prefs.engine) else Urls.searchUrl(query, Prefs.engine)
                )
            )
            suggestions.visibility = View.VISIBLE
        } catch (e: Throwable) {
            CrashLog.record(this, "suggesting addresses", e)
            suggestions.visibility = View.GONE
        }
    }

    /**
     * The engine's suggestions: the part he typed plain and the rest in bold,
     * as Google sets it, with an arrow that puts the words in the bar so he
     * can carry on typing.
     */
    private fun fillLiveSuggestions(box: LinearLayout, typed: String, words: List<String>) {
        try {
            box.removeAllViews()
            for (word in words) {
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                row.gravity = Gravity.CENTER_VERTICAL
                row.setPadding(dp(16), 0, dp(4), 0)
                row.minimumHeight = dp(44)
                val icon = ImageView(this)
                icon.setImageResource(R.drawable.ic_search)
                icon.imageTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.text_secondary))
                row.addView(icon, LinearLayout.LayoutParams(dp(18), dp(18)))
                val text = TextView(this)
                val shown = android.text.SpannableString(word)
                val start = if (word.lowercase().startsWith(typed.lowercase())) typed.length else 0
                if (start < word.length) {
                    shown.setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), start, word.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                text.text = shown
                text.setTextColor(getColor(R.color.text_primary))
                text.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15f)
                text.maxLines = 1
                text.ellipsize = android.text.TextUtils.TruncateAt.END
                text.textDirection = View.TEXT_DIRECTION_FIRST_STRONG_LTR
                row.addView(text, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(14) })
                val fillIn = TextView(this)
                fillIn.text = "↖"
                fillIn.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 18f)
                fillIn.setTextColor(getColor(R.color.text_secondary))
                fillIn.gravity = Gravity.CENTER
                fillIn.contentDescription = "Put in the search bar"
                fillIn.setOnClickListener {
                    addressInput.setText(word + " ")
                    addressInput.setSelection(addressInput.text?.length ?: 0)
                }
                row.addView(fillIn, LinearLayout.LayoutParams(dp(44), dp(44)))
                row.setOnClickListener {
                    suggestions.visibility = View.GONE
                    addressInput.setText("")
                    closeAddress()
                    load(Urls.searchUrl(word, Prefs.engine))
                }
                box.addView(row)
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "showing search suggestions", e)
        }
    }

    private fun suggestionRow(title: String, sub: String, url: String): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(16), dp(10), dp(16), dp(10))
        val texts = LinearLayout(this)
        texts.orientation = LinearLayout.VERTICAL
        val main = TextView(this)
        main.text = title
        main.setTextColor(getColor(R.color.text_primary))
        main.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f)
        main.maxLines = 1
        main.ellipsize = android.text.TextUtils.TruncateAt.END
        texts.addView(main)
        if (sub.isNotEmpty()) {
            val under = TextView(this)
            under.text = sub
            under.setTextColor(getColor(R.color.text_secondary))
            under.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11f)
            under.maxLines = 1
            texts.addView(under)
        }
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.setOnClickListener {
            suggestions.visibility = View.GONE
            addressInput.setText("")
            closeAddress()
            load(url)
        }
        return row
    }

    /** Asks Android for what a page wants, and answers the page when it knows. */
    private fun askFor(wanted: List<String>, onAnswer: (Boolean) -> Unit) {
        val missing = wanted.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            onAnswer(true)
            return
        }
        pendingPermission?.invoke(false)
        pendingPermission = onAnswer
        try {
            permissionPrompt.launch(missing.toTypedArray())
        } catch (e: Throwable) {
            CrashLog.record(this, "asking for a permission", e)
            pendingPermission = null
            onAnswer(false)
        }
    }

    private fun startFilePicker(params: FileChooserParams): Boolean {
        return try {
            val intent = params.createIntent()
            if (params.mode == FileChooserParams.MODE_OPEN_MULTIPLE) {
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
            if (params.acceptTypes?.any { it.startsWith("image/") } == true) {
                intent.putExtra(Intent.EXTRA_LOCAL_ONLY, false)
            }
            filePicker.launch(Intent.createChooser(intent, "Choose a file"))
            true
        } catch (e: Throwable) {
            CrashLog.record(this, "opening the file chooser", e)
            fileCallback = null
            false
        }
    }

    private fun startCamera() {
        try {
            val folder = File(cacheDir, "captures")
            if (!folder.exists()) folder.mkdirs()
            val file = File(folder, "photo-" + System.currentTimeMillis() + ".jpg")
            val uri = FileProvider.getUriForFile(this, BuildConfig.APPLICATION_ID + ".files", file)
            cameraUri = uri
            val intent = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)
            intent.putExtra(android.provider.MediaStore.EXTRA_OUTPUT, uri)
            intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            filePicker.launch(intent)
        } catch (e: Throwable) {
            CrashLog.record(this, "opening the camera for a page", e)
            toast("No camera answered")
            fileCallback?.onReceiveValue(null)
            fileCallback = null
        }
    }

    private fun applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            navBottom = bars.bottom
            webContainer.setPadding(0, bars.top, 0, if (stripColor != null) stripHeight() else 0)
            findViewById<View>(R.id.statusScrim)?.let { it.layoutParams = it.layoutParams.apply { height = bars.top } }
            findViewById<View>(R.id.navScrim)?.let { it.layoutParams = it.layoutParams.apply { height = bars.bottom } }
            pullRefresh.setProgressViewOffset(false, bars.top - dp(40), bars.top + dp(36))
            bottomColumn.setPadding(dp(10), 0, dp(10), bars.bottom + dp(10))
            insets
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun stripHeight(): Int = dp(60) + navBottom

    /** Asks the page, a moment after it settles, whether it keeps a toolbar at the bottom. */
    private fun checkBottomBarSoon(delay: Long = 450) {
        val strip = findViewById<View>(R.id.bottomStrip) ?: return
        strip.removeCallbacks(stripCheck)
        strip.postDelayed(stripCheck, delay)
    }

    /**
     * The status bar and the navigation bar in the page's colours at its top
     * and bottom edges, with icons that read on them. Bab's own pages and
     * night mode keep the bars as they were.
     */
    private fun paintBars() {
        val tab = currentTab()
        val url = tab?.address()
        val site = url != null && (url.startsWith("http://") || url.startsWith("https://"))
        if (tab == null || !site || Prefs.nightMode) {
            setBars(null, null)
            return
        }
        val web = tab.web
        try {
            web.evaluateJavascript(PageBars.JS) { result ->
                if (web !== currentTab()?.web) return@evaluateJavascript
                val (top, bottom) = PageBars.parse(unwrapJsString(result))
                setBars(top, bottom)
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "reading the page's colours for the bars", e)
        }
    }

    private var barColors: Pair<Int?, Int?> = null to null

    private fun setBars(top: Int?, bottom: Int?) {
        if (barColors == (top to bottom)) return
        barColors = top to bottom
        try {
            findViewById<View>(R.id.statusScrim)?.setBackgroundColor(top ?: Color.TRANSPARENT)
            findViewById<View>(R.id.navScrim)?.setBackgroundColor(bottom ?: Color.TRANSPARENT)
            val night = Prefs.nightMode
            WindowInsetsControllerCompat(window, window.decorView).apply {
                isAppearanceLightStatusBars = if (top != null) PageBars.isLight(top) else !night
                isAppearanceLightNavigationBars = if (bottom != null) PageBars.isLight(bottom) else !night
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "colouring the bars", e)
        }
    }

    private fun checkBottomBar() {
        paintBars()
        val web = currentTab()?.web ?: return
        try {
            web.evaluateJavascript(BottomStrip.JS) { result ->
                if (web !== currentTab()?.web) return@evaluateJavascript
                applyStrip(BottomStrip.parse(unwrapJsString(result)))
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "looking for the page's bottom bar", e)
        }
    }

    /**
     * A page with its own toolbar at the bottom (a chat box, a video app's
     * tabs) gets a strip in its own colour under the pill, and the page is
     * made shorter by that much, so its toolbar sits above the pill instead of
     * under it. Every other page runs to the bottom of the screen as before.
     */
    private fun applyStrip(color: Int?) {
        if (color == stripColor) return
        stripColor = color
        val strip = findViewById<View>(R.id.bottomStrip) ?: return
        if (color == null) {
            strip.visibility = View.GONE
            webContainer.setPadding(0, webContainer.paddingTop, 0, 0)
        } else {
            strip.layoutParams = strip.layoutParams.apply { height = stripHeight() }
            strip.setBackgroundColor(color)
            strip.visibility = View.VISIBLE
            webContainer.setPadding(0, webContainer.paddingTop, 0, stripHeight())
        }
    }

    private fun scanQr() {
        try {
            val options = com.journeyapps.barcodescanner.ScanOptions()
            options.setDesiredBarcodeFormats(com.journeyapps.barcodescanner.ScanOptions.QR_CODE)
            options.setPrompt("Point the camera at a QR code")
            options.setBeepEnabled(false)
            options.setOrientationLocked(false)
            qrScan.launch(options)
        } catch (e: Throwable) {
            CrashLog.record(this, "opening the QR scanner", e)
            toast("The camera could not open")
        }
    }

    private fun onQrScanned(text: String) {
        if (QrResult.kindOf(text) == QrResult.Kind.ADDRESS) {
            newTab(QrResult.addressFor(text))
            return
        }
        val sheet = Panel.sheet(this).title("The code says")
        sheet.row(text.take(300), sub = "Tap to copy") { copy(text) }
        sheet.row("Search for it") { newTab(Urls.searchUrl(text.trim(), Prefs.engine)) }
        sheet.show()
    }

    /**
     * Pull down at the top of a page and it reloads, as in Chrome. Only when
     * the page itself was at its top and let the pull through: a map or a
     * list that scrolls inside the page keeps the gesture for itself.
     */
    private fun setUpPullRefresh() {
        pullRefresh.setColorSchemeColors(getColor(R.color.accent))
        pullRefresh.setOnChildScrollUpCallback { _, _ ->
            val web: BabWebView? = currentTab()?.web as? BabWebView
            val canReload = Prefs.pullToRefresh && web != null && web.readyToReload()
            !canReload
        }
        pullRefresh.setOnRefreshListener {
            currentTab()?.web?.reload()
            // The page's own progress line takes over from here.
            pullRefresh.postDelayed({ pullRefresh.isRefreshing = false }, 650)
        }
    }

    private fun wirePill() {
        backButton.setOnClickListener { goBack() }
        backButton.setOnLongClickListener { goForward(); true }
        findViewById<View>(R.id.searchButton).setOnClickListener { openAddress() }
        findViewById<View>(R.id.searchButton).setOnLongClickListener {
            showQuickPanel()
            true
        }
        tabCount.setOnClickListener { openTabsSheet() }

        // A tap and a long press are told apart by the view itself. The gesture
        // detector this used to run through fired both: a press of about half a
        // second counted as a long press (the tab list) and still delivered the
        // tap, so the address bar opened behind the tab list.
        pillTitle.setOnClickListener { openAddress() }
        pillTitle.setOnLongClickListener {
            openTabsSheet()
            true
        }
        pill.setOnClickListener { openAddress() }

        // The round + beside the pill: a new tab, or a private one on a hold.
        findViewById<View>(R.id.newTabButton).setOnClickListener { newTab(null) }
        findViewById<View>(R.id.newTabButton).setOnLongClickListener {
            openPrivate(carryPage = false)
            true
        }
        // The arcs either side go to the tab they point at.
        arcPrev.setOnClickListener { neighbourIndex(-1, wrap = false)?.let { selectTab(it) } }
        arcNext.setOnClickListener { neighbourIndex(1, wrap = false)?.let { selectTab(it) } }

        // Swiping the pill moves between tabs. This detector only watches the
        // finger: the listener always returns false, so the tap above still
        // lands at once and nothing waits on a gesture to finish.
        pillSwipe = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                // A pull that bent the bar is settled when the finger lifts, not here.
                if (pullDrag != null) return false
                // Up and down do what he picked in Settings, and nothing by default.
                if (kotlin.math.abs(velocityY) > kotlin.math.abs(velocityX) && kotlin.math.abs(velocityY) >= 600f) {
                    val action = if (velocityY < 0) Prefs.swipeUpAction else Prefs.swipeDownAction
                    if (action.isEmpty() || BarActions.find(action) == null) return false
                    runBarAction(action)
                    return true
                }
                if (kotlin.math.abs(velocityX) < 450f) return false
                if (kotlin.math.abs(velocityX) <= kotlin.math.abs(velocityY)) return false
                switchTab(if (velocityX < 0) 1 else -1)
                return true
            }
        })
        pillTitle.setOnTouchListener { view, event ->
            pillSwipe.onTouchEvent(event)
            pullTouch(view, event)
        }
    }

    // ---- Pulling the bar up ---------------------------------------------------

    /** One pull of the bar, from the moment it starts to bend until it is let go. */
    private class PullDrag(
        val layer: FrameLayout,
        val scrim: View,
        val warp: PillWarp.WarpView,
        val bubble: TextView,
        val hint: TextView,
        val bubbleX: Float,
        val bubbleY: Float,
        val warpLeft: Float
    ) {
        var onBubble = false
        var done = false
    }

    private var pullDrag: PullDrag? = null
    private var pullDownX = 0f
    private var pullDownY = 0f
    private var pullTracker: android.view.VelocityTracker? = null

    /**
     * Watches the finger on the bar. Nothing is taken from the tap, the hold
     * or the sideways swipe until the finger has clearly gone up; from then
     * the bar bends under it.
     */
    private fun pullTouch(view: View, event: MotionEvent): Boolean {
        try {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    pullDownX = event.rawX
                    pullDownY = event.rawY
                    pullTracker?.recycle()
                    pullTracker = android.view.VelocityTracker.obtain().also { it.addMovement(event) }
                    return false
                }
                MotionEvent.ACTION_MOVE -> {
                    pullTracker?.addMovement(event)
                    val up = pullDownY - event.rawY
                    val side = kotlin.math.abs(event.rawX - pullDownX)
                    val drag = pullDrag
                    if (drag == null) {
                        if (!Prefs.pullForNewTab || tabsOpen || addressOpen()) return false
                        if (up < dp(16) || up < side * 1.3f) return false
                        // From here the bar is his: no tap, no hold.
                        view.cancelLongPress()
                        view.isPressed = false
                        startPull() ?: return false
                    }
                    movePull(event.rawX, up)
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    pullTracker?.addMovement(event)
                    pullTracker?.computeCurrentVelocity(1000)
                    val speed = pullTracker?.yVelocity ?: 0f
                    pullTracker?.recycle()
                    pullTracker = null
                    val drag = pullDrag ?: return false
                    val chosen = event.actionMasked == MotionEvent.ACTION_UP && drag.onBubble
                    endPull(drag, chosen)
                    // A quick flick up that missed the + still runs his swipe-up choice.
                    if (!chosen && event.actionMasked == MotionEvent.ACTION_UP && speed < -900f) {
                        val action = Prefs.swipeUpAction
                        if (action.isNotEmpty() && BarActions.find(action) != null) runBarAction(action)
                    }
                    return true
                }
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "pulling the bar", e)
            pullDrag?.let { endPull(it, false) }
        }
        return false
    }

    private fun addressOpen(): Boolean =
        findViewById<View>(R.id.addressWrap)?.visibility == View.VISIBLE

    /** Pictures the bar, hides it, and puts the bendable picture in its place. */
    private fun startPull(): PullDrag? {
        val root = findViewById<ViewGroup>(R.id.root) ?: return null
        if (pill.width <= 0 || pill.height <= 0) return null
        val pad = dp(70)
        val picture = android.graphics.Bitmap.createBitmap(pill.width, pill.height, android.graphics.Bitmap.Config.ARGB_8888)
        pill.draw(android.graphics.Canvas(picture))
        val rootAt = IntArray(2)
        val pillAt = IntArray(2)
        root.getLocationInWindow(rootAt)
        pill.getLocationInWindow(pillAt)
        val left = (pillAt[0] - rootAt[0]).toFloat()
        val top = (pillAt[1] - rootAt[1]).toFloat()

        val layer = FrameLayout(this)
        layer.isClickable = false
        val scrim = View(this)
        scrim.setBackgroundColor(Color.BLACK)
        scrim.alpha = 0f
        layer.addView(scrim, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val warp = PillWarp.WarpView(this, picture, pad)
        warp.elevation = pill.elevation + dp(2)
        layer.addView(warp, FrameLayout.LayoutParams(picture.width + pad * 2, picture.height + pad * 2))
        warp.x = left - pad
        warp.y = top - pad

        val size = dp(48)
        val bubble = TextView(this)
        bubble.text = "+"
        bubble.gravity = Gravity.CENTER
        bubble.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
        bubble.setTextColor(getColor(R.color.text_primary))
        bubble.background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(getColor(R.color.panel_solid))
        }
        bubble.elevation = dp(6).toFloat()
        bubble.contentDescription = "New tab"
        layer.addView(bubble, FrameLayout.LayoutParams(size, size))
        val bubbleX = left + dp(28)
        val bubbleY = top - dp(118)
        bubble.x = bubbleX - size / 2f
        bubble.y = bubbleY - size / 2f
        bubble.scaleX = 0.2f
        bubble.scaleY = 0.2f
        bubble.alpha = 0f

        val hint = TextView(this)
        hint.text = "Slide to +  ·  release to cancel"
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        hint.setTypeface(hint.typeface, android.graphics.Typeface.BOLD)
        hint.setTextColor(getColor(R.color.text_primary))
        hint.setPadding(dp(14), dp(7), dp(14), dp(7))
        hint.background = android.graphics.drawable.GradientDrawable().apply {
            setColor(getColor(R.color.panel_solid))
            cornerRadius = dp(16).toFloat()
        }
        hint.elevation = dp(4).toFloat()
        hint.alpha = 0f
        layer.addView(hint, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        hint.post {
            hint.x = left + pill.width / 2f - hint.width / 2f
            hint.y = bubbleY - size / 2f - dp(44)
        }

        root.addView(layer, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        pill.alpha = 0f
        if (Motion.haptics()) warp.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        val drag = PullDrag(layer, scrim, warp, bubble, hint, bubbleX, bubbleY, left - pad)
        pullDrag = drag
        return drag
    }

    private fun movePull(rawX: Float, up: Float) {
        val drag = pullDrag ?: return
        if (drag.done) return
        val root = findViewById<ViewGroup>(R.id.root) ?: return
        val rootAt = IntArray(2)
        root.getLocationInWindow(rootAt)
        val x = rawX - rootAt[0]
        val y = pullDownY - up - rootAt[1]
        val most = dp(64).toFloat()
        val lift = PillWarp.lift(up, most)
        val share = (lift / most).coerceIn(0f, 1f)
        drag.warp.focusX = x - drag.warpLeft
        drag.warp.lift = lift
        drag.scrim.alpha = 0.32f * share
        val grow = 0.2f + 0.8f * share
        val over = PillWarp.onBubble(x, y, drag.bubbleX, drag.bubbleY, dp(46).toFloat())
        if (over != drag.onBubble) {
            drag.onBubble = over
            if (over && Motion.haptics()) drag.bubble.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
            drag.hint.text = if (over) "Release for a new tab" else "Slide to +  ·  release to cancel"
        }
        val target = if (over) 1.3f else grow
        drag.bubble.animate().scaleX(target).scaleY(target).alpha(share.coerceAtLeast(0.15f) + 0.25f)
            .setInterpolator(PillWarp.Spring(0.55f, 16f)).setDuration(Motion.ms(260)).start()
        drag.hint.alpha = share
    }

    /** Lets go: a new tab if he was on the +, and the bar springs back either way. */
    private fun endPull(drag: PullDrag, chosen: Boolean) {
        if (drag.done) return
        drag.done = true
        pullDrag = null
        val from = drag.warp.lift
        val settle = android.animation.ValueAnimator.ofFloat(0f, 1f)
        settle.duration = Motion.ms(620)
        settle.interpolator = PillWarp.Spring(0.32f, 15f)
        settle.addUpdateListener {
            // Past 1 the bar dips below its place and comes back: the wobble.
            drag.warp.lift = from * (1f - it.animatedValue as Float)
        }
        val fade = Motion.ms(220)
        drag.scrim.animate().alpha(0f).setDuration(fade).start()
        drag.hint.animate().alpha(0f).setDuration(fade).start()
        if (chosen) {
            drag.bubble.animate().scaleX(2.2f).scaleY(2.2f).alpha(0f).setDuration(Motion.ms(260)).start()
            newTab(null)
        } else {
            drag.bubble.animate().scaleX(0.2f).scaleY(0.2f).alpha(0f).setDuration(fade).start()
        }
        settle.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                pill.alpha = 1f
                (drag.layer.parent as? ViewGroup)?.removeView(drag.layer)
            }
        })
        settle.start()
    }

    private fun wireFind() {
        findInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                currentTab()?.web?.findNext(true)
                true
            } else {
                false
            }
        }
        findInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) {
                val text = s?.toString() ?: ""
                if (text != lastFind) {
                    lastFind = text
                    if (text.isEmpty()) {
                        currentTab()?.web?.clearMatches()
                        findCount.text = ""
                    } else {
                        currentTab()?.web?.findAllAsync(text)
                    }
                }
            }

            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
    }

    private fun updateChrome() {
        val tab = currentTab() ?: return
        val url = tab.web.url ?: tab.url
        val host = Urls.host(url)
        pageHost = host
        pillTitle.text = when {
            host.isEmpty() -> "Search"
            Prefs.barShowsTitle && tab.title.isNotBlank() -> tab.title
            else -> host
        }
        pillTitle.ellipsize = if (Prefs.barShowsTitle && host.isNotEmpty()) android.text.TextUtils.TruncateAt.END else android.text.TextUtils.TruncateAt.MIDDLE
        fillBarButtons()
        val icon = tab.icon ?: Favicons.cached(this, host)
        if (host.isEmpty()) {
            siteIcon.visibility = View.GONE
        } else {
            siteIcon.visibility = View.VISIBLE
            siteIcon.setImageBitmap(icon ?: Favicons.letter(host, 48))
        }
        val style = TabStyles.clamp(Prefs.tabStyle)
        tabCount.background = TabStyles.background(this, style)
        if (style == TabStyles.ICON) {
            val host = Urls.host(currentTab()?.web?.url)
            val letter = if (host.isEmpty()) "?" else host.take(1).uppercase()
            tabCount.text = letter
            tabCount.contentDescription = spaceTabs().size.toString() + " tabs"
        } else {
            val blank = currentTab()?.failedUrl == null &&
                (currentTab()?.web?.url.isNullOrBlank() || currentTab()?.web?.url == "about:blank")
        if (blank) showNewTabPage() else hideNewTabPage()
        tabCount.text = spaceTabs().size.toString()
            tabCount.contentDescription = spaceTabs().size.toString() + " tabs"
        }
        backButton.alpha = if (tab.web.canGoBack()) 1f else 0.35f
        // Always there, because the manager is always worth reaching; the accent
        // colour is the sign that this page has links to offer on a hold.
        linkBadge.visibility = View.VISIBLE
        linkBadge.contentDescription = Arrow.WHAT_IT_IS
        linkBadge.setColorFilter(getColor(Arrow.tintRes(tab.links.isNotEmpty())))
        pillTitle.contentDescription = if (tab.title.isEmpty()) host else tab.title
        updateArcs()
        updateReadLine()
    }

    /** The "( )" either side of the pill: shown when a tab is that way, in its colour. */
    private fun updateArcs() {
        try {
            paintArc(arcPrev, neighbourIndex(-1, wrap = false)?.let { tabs.getOrNull(it) })
            paintArc(arcNext, neighbourIndex(1, wrap = false)?.let { tabs.getOrNull(it) })
        } catch (e: Throwable) {
            CrashLog.record(this, "drawing the tab arcs", e)
        }
    }

    private fun paintArc(arc: ArcView, tab: Tab?) {
        if (tab == null) {
            arc.visibility = View.INVISIBLE
            return
        }
        val host = Urls.host(tab.web.url ?: tab.url)
        val icon = tab.icon ?: if (host.isEmpty()) null else Favicons.cached(this, host)
        arc.setColor(TabTint.of(icon) ?: getColor(R.color.text_secondary))
        arc.contentDescription = (if (arc === arcPrev) "Previous tab: " else "Next tab: ") +
            (tab.title.ifEmpty { host.ifEmpty { "new tab" } })
        arc.visibility = View.VISIBLE
    }

    /** The line along the pill that shows how far down the page he is. */
    private fun updateReadLine() {
        val web = currentTab()?.web as? BabWebView
        readLine.fraction = web?.readFraction() ?: 0f
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun newTab(
        url: String?,
        select: Boolean = true,
        sleeping: Boolean = false,
        inSpace: String = space
    ): Tab {
        dismissPrompt()
        val tab = Tab(nextTabId++)
        tab.space = inSpace
        val web = buildWeb(tab)
        CookieManager.getInstance().setAcceptCookie(true)
        tab.web = web
        tabs.add(tab)
        val start = if (!url.isNullOrBlank()) url else if (Prefs.homeUrl.isNotBlank()) Prefs.homeUrl else "about:blank"
        if (sleeping && start != "about:blank") {
            // A tab brought back at launch waits for him to open it before it
            // loads anything: ten tabs used to load ten pages at once.
            tab.url = start
            tab.asleep = true
            tab.lastSeen = 0L
        } else {
            if (PageTools.isOffline(this, start)) web.settings.allowFileAccess = true
            if (select) selectTab(tabs.size - 1)
            applyUserAgent(web, start)
            web.loadUrl(upgradeTyped(tab, start))
        }
        updateChrome()
        // A tab opened while the stack is up joins it with its card easing in,
        // rather than only being there the next time he looks.
        refreshTabsSheet()
        return tab
    }

    /** A WebView set up the way every tab's is, not yet loading anything. */
    private fun buildWeb(tab: Tab): BabWebView {
        val web = BabWebView(this)
        // A space that keeps its own sign-ins puts its tabs in their own profile,
        // which has to happen before the WebView is used for anything.
        SpaceProfiles.apply(web, Spaces.find(tab.space).profile)
        web.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )
        web.setBackgroundColor(Color.TRANSPARENT)
        val s = web.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.useWideViewPort = true
        s.loadWithOverviewMode = true
        s.builtInZoomControls = true
        s.displayZoomControls = false
        s.setSupportZoom(true)
        // He presses play himself; a page's own player must not be stopped by the
        // engine before it starts.
        s.mediaPlaybackRequiresUserGesture = false
        // A page on https whose video comes from an http address is refused
        // silently by the strict policy: the player sits at 00:00 with nothing
        // said. Compatibility mode lets pictures, sound and video through the
        // way a desktop browser does, but not scripts or frames, which could
        // rewrite a secure page. He can allow everything in Settings.
        s.mixedContentMode = mixedContentMode()
        // A script window is answered by Bab, not dropped by the engine. With
        // this off, Chromium's own popup blocker throws away a window that was
        // opened a moment after a touch, before onCreateWindow is ever asked,
        // so nothing opens, nothing is recorded, and a tap looks like it did
        // nothing. Bab answers every window and its guard decides.
        s.javaScriptCanOpenWindowsAutomatically = true
        // A player that opens its advertisement in a popup and is refused may
        // reload the page instead of playing. The window is answered below, so
        // the page gets its window and no tab opens behind his back.
        s.setSupportMultipleWindows(true)
        s.cacheMode = WebSettings.LOAD_DEFAULT
        // The name from the very first request, not only from the first link.
        if (mobileUa.isNotEmpty()) s.userAgentString = mobileUa
        // No header naming the app: a browser does not send one.
        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
            WebSettingsCompat.setRequestedWithHeaderOriginAllowList(s, emptySet())
        }
        s.textZoom = Prefs.textZoom
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            // Bab darkens pages with its own script, which leaves pictures alone.
            // The WebView's own darkening on top of that is what turns a page
            // washed out, so it stays off.
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(s, false)
        }
        web.webViewClient = BrowserClient()
        web.webChromeClient = BrowserChrome()
        WebEngine.enablePasskeys(web)
        // The page itself reports a long press on a link, because the app
        // cannot see one from outside on every phone. The WebView listeners
        // below stay as the second route for pages that skip the script.
        try {
            web.addJavascriptInterface(LinkBridge(), "BabLink")
            web.addJavascriptInterface(BlobBridge(), "BabBlob")
        } catch (e: Throwable) {
            CrashLog.record(this, "wiring the page bridges", e)
        }
        wirePasswords(web)
        wirePull(web)
        tab.web = web
        refreshStartScript(tab)
        refreshShield(tab)
        refreshDark(tab)
        refreshYouTubeLayout(tab)
        refreshArabicAudio(tab)
        refreshCookies(tab)
        // A tap on the page is what makes a download his. The page can start one
        // by itself on every load, and that must not put a card in front of him.
        web.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                // Stamped on the way down too: a desktop page opens its result
                // from a mousedown, which happens before the finger lifts.
                tab.tapAt = System.currentTimeMillis()
            }
            if (event.actionMasked == MotionEvent.ACTION_DOWN ||
                event.actionMasked == MotionEvent.ACTION_UP
            ) {
                lastTouchAt = System.currentTimeMillis()
            }
            if (event.actionMasked == MotionEvent.ACTION_UP) {
                // Whether the finger came up on a real link: a popup that
                // follows a tap on a link is his, one that follows a tap on
                // the video or on empty page is the page's.
                val type = try {
                    web.hitTestResult?.type ?: 0
                } catch (e: Throwable) {
                    0
                }
                tab.tapOnLink = type == WebView.HitTestResult.SRC_ANCHOR_TYPE ||
                    type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
                tab.tapAt = System.currentTimeMillis()
            }
            false
        }
        web.setDownloadListener(DownloadListener { u, ua, cd, mime, len ->
            try {
                askDownload(u, ua, cd, mime, len, startedByTap = touchedThisPage())
            } catch (e: Throwable) {
                toast("Bab could not take that link.")
            }
        })
        // A long press on a link opens Bab's own menu. The WebView keeps long
        // presses for its own text selection, so the hit test result is what
        // says which link was pressed; the context menu listener is a second
        // route for pages that take the press before the listener is asked.
        web.isLongClickable = true
        web.setOnLongClickListener {
            try {
                val hit = web.hitTestResult
                val type = hit?.type ?: 0
                if (type == WebView.HitTestResult.SRC_ANCHOR_TYPE ||
                    type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
                ) {
                    val url = hit?.extra
                    if (!url.isNullOrBlank()) {
                        showLinkMenuFor(url, null)
                        true
                    } else {
                        false
                    }
                } else {
                    false
                }
            } catch (e: Throwable) {
                false
            }
        }
        web.setOnCreateContextMenuListener { _, _, info ->
            try {
                val hit = info as? WebView.HitTestResult
                val type = hit?.type ?: 0
                if (type == WebView.HitTestResult.SRC_ANCHOR_TYPE ||
                    type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
                ) {
                    val url = hit?.extra
                    if (!url.isNullOrBlank()) showLinkMenuFor(url, null)
                }
            } catch (e: Throwable) {
                // A context menu is not worth a crash.
            }
        }
        web.setOnScrollChangeListener { _, _, y, _, oldY ->
            try {
                if (web === currentTab()?.web) {
                    updateReadLine()
                    checkBottomBarSoon()
                }
                if (y <= 0) showPill()
                else if (y > oldY + dp(6)) hidePill()
                else if (y < oldY - dp(6)) showPill()
            } catch (e: Throwable) {
                // A scroll is never worth a crash.
            }
        }
        web.setFindListener { active, total, _ ->
            if (web === currentTab()?.web) {
                findCount.text = if (total == 0) "0/0" else "$active/$total"
            }
        }
        return web
    }

    /**
     * Puts a tab to sleep: its history is kept, its page is let go, and a fresh
     * WebView that has loaded nothing stands in its place until he opens it.
     */
    private fun sleepTab(tab: Tab) {
        if (tab.asleep || tab === currentTab() || tab.hasSound()) return
        try {
            rememberPreview(tab)
            val state = android.os.Bundle()
            val old = tab.web
            tab.url = old.url ?: tab.url
            if (tab.title.isEmpty()) tab.title = old.title ?: ""
            old.saveState(state)
            tab.sleepState = state
            listOf(tab.startScript, tab.shieldScript, tab.youTubeAdsScript, tab.youTubeLayoutScript,
                tab.darkScript, tab.desktopScript, tab.cookieScript, tab.arabicAudioScript).forEach { it?.remove() }
            tab.arabicAudioScript = null
            tab.arabicAudioOn = null
            tab.startScript = null
            tab.extensionsRevision = -1
            tab.shieldScript = null
            tab.youTubeAdsScript = null
            tab.youTubeLayoutScript = null
            tab.shieldKey = null
            tab.darkScript = null
            tab.darkOn = null
            tab.desktopScript = null
            tab.desktopOn = false
            tab.cookieScript = null
            tab.cookiesOn = null
            tab.links.clear()
            tab.asleep = true
            tab.web = buildWeb(tab)
            (old.parent as? ViewGroup)?.removeView(old)
            old.stopLoading()
            old.destroy()
        } catch (e: Throwable) {
            CrashLog.record(this, "putting a tab to sleep", e)
        }
    }

    /** Wakes a sleeping tab where it was: its history back, its page loaded again. */
    private fun wakeTab(tab: Tab) {
        if (!tab.asleep) return
        tab.asleep = false
        try {
            val state = tab.sleepState
            tab.sleepState = null
            applyUserAgent(tab.web, tab.url)
            if (PageTools.isOffline(this, tab.url)) tab.web.settings.allowFileAccess = true
            val restored = if (state != null) tab.web.restoreState(state) else null
            if (restored == null || restored.size == 0) {
                if (tab.url.isNotBlank()) tab.web.loadUrl(tab.url)
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "waking a tab", e)
            if (tab.url.isNotBlank()) tab.web.loadUrl(tab.url)
        }
    }

    /** Puts to sleep the tabs he has left alone; with all, every tab but this one. */
    private fun sleepIdleTabs(all: Boolean = false) {
        if (!Prefs.sleepTabs && !all) return
        val now = System.currentTimeMillis()
        val here = currentTab()
        val ids = TabSleep.toSleep(tabs.map {
            TabSleep.Candidate(
                it.id, it === here || mini?.web === it.web, it.hasSound(), it.asleep,
                !(it.web.url ?: it.url).let { u -> u.isBlank() || u == "about:blank" }, it.lastSeen
            )
        }, now, all)
        tabs.filter { it.id in ids }.forEach { sleepTab(it) }
    }

    /** Settings › Close old tabs: the tabs he has not opened for that many days go. */
    private fun closeOldTabs() {
        val days = Prefs.autoCloseTabsDays
        if (days <= 0 || tabs.size < 2) return
        try {
            val here = currentTab()
            val ids = TabAutoClose.toClose(tabs.map {
                // A tab asleep since launch has lastSeen 0 until its saved time is put back.
                TabAutoClose.Candidate(it.id, it === here, it.pinned, it.hasSound(), it.lastSeen)
            }, System.currentTimeMillis(), days)
            if (ids.isEmpty()) return
            ids.forEach { id ->
                val index = tabs.indexOfFirst { it.id == id }
                if (index >= 0) closeTab(index)
            }
            toast("Closed ${ids.size} old ${if (ids.size == 1) "tab" else "tabs"} not opened for $days days")
        } catch (e: Throwable) {
            CrashLog.record(this, "closing old tabs", e)
        }
    }

    private val sleepTick = object : Runnable {
        override fun run() {
            closeOldTabs()
            sleepIdleTabs()
            webContainer.postDelayed(this, 60_000L)
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // The phone is short of memory: every tab he is not on lets its page go,
        // which is what keeps Bab itself from being closed.
        @Suppress("DEPRECATION")
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            try { sleepIdleTabs(all = true) } catch (e: Throwable) { }
        }
    }

    /** An http:// address he typed or was handed is tried over https first. */
    private fun upgradeTyped(tab: Tab, url: String): String {
        if (!Prefs.httpsFirst) return url
        val secure = HttpsFirst.upgrade(url, Prefs.httpOnlyHosts) ?: return url
        tab.upgradedFrom = url
        tab.upgradedHost = HttpsFirst.hostOf(url)
        tab.upgradedAt = System.currentTimeMillis()
        return secure
    }

    /**
     * The https try failed on this site: it is remembered as http only and the
     * address he asked for is opened as it was. True when that is what happened.
     */
    private fun fallBackToHttp(view: WebView, failedUrl: String): Boolean {
        val tab = tabOf(view) ?: return false
        val from = tab.upgradedFrom ?: return false
        if (HttpsFirst.hostOf(failedUrl) != tab.upgradedHost) return false
        tab.upgradedFrom = null
        val host = tab.upgradedHost
        if (Prefs.httpsAsk) {
            // HTTPS-Only: nothing goes over plain http until he says so.
            view.post { askBeforeHttp(view, from, host) }
            return true
        }
        Prefs.addHttpOnly(host)
        NavLog.record(from, "allowed", "the site has no working https")
        view.post {
            try {
                view.loadUrl(from)
            } catch (e: Throwable) {
                CrashLog.record(this, "opening a site over http", e)
            }
        }
        return true
    }

    /** The site has no https: open it anyway (remembered), or stay safe. */
    private fun askBeforeHttp(view: WebView, from: String, host: String) {
        if (isFinishing) return
        val sheet = Panel.sheet(this)
        sheet.title("This site is not secure")
        sheet.row(host, sub = "It has no https, so what you send or see there can be read on the way") {}
        sheet.row("Open it anyway", sub = "Bab remembers this site and will not ask again") {
            Prefs.addHttpOnly(host)
            NavLog.record(from, "allowed", "he chose to open it without https")
            try {
                view.loadUrl(from)
            } catch (e: Throwable) {
                CrashLog.record(this, "opening a site over http", e)
            }
        }
        sheet.row("Go back") {
            NavLog.record(from, "blocked", "no https, and he chose not to open it")
            if (view.canGoBack()) view.goBack()
        }
        sheet.show()
    }

    /**
     * Takes a small picture of a tab's page for the switcher.
     *
     * One draw at a third of the size, on the thread that already owns the page,
     * so it costs a frame's worth of work at most and never runs while he is
     * scrolling. A picture that comes back one flat colour is thrown away: a
     * blank card with the site's name on it is better than a grey rectangle.
     */
    private fun rememberPreview(tab: Tab) {
        try {
            val view = tab.web
            val width = view.width
            val height = view.height
            if (width <= 0 || height <= 0) return
            val small = android.graphics.Bitmap.createBitmap(
                (width / 3).coerceAtLeast(1),
                (height / 3).coerceAtLeast(1),
                android.graphics.Bitmap.Config.RGB_565
            )
            val canvas = android.graphics.Canvas(small)
            canvas.scale(small.width.toFloat() / width, small.height.toFloat() / height)
            view.draw(canvas)
            tab.preview = if (isBlankPicture(small)) null else small
        } catch (e: Throwable) {
            tab.preview = null
        }
    }

    /** True when every pixel sampled is the same colour, which is a failed capture. */
    private fun isBlankPicture(bitmap: android.graphics.Bitmap): Boolean {
        val first = bitmap.getPixel(2, 2)
        for (y in 0 until bitmap.height step (bitmap.height / 6).coerceAtLeast(1)) {
            for (x in 0 until bitmap.width step (bitmap.width / 6).coerceAtLeast(1)) {
                if (bitmap.getPixel(x, y) != first) return false
            }
        }
        return true
    }

    private fun selectTab(index: Int) {
        if (index < 0 || index >= tabs.size) return
        dismissPrompt()
        dismissBlankCard()
        val leaving = tabs.getOrNull(current)
        // The page he is leaving is remembered before it is taken away.
        leaving?.takeIf { it !== tabs.getOrNull(index) }?.let { rememberPreview(it) }
        tabs.getOrNull(current)?.lastSeen = System.currentTimeMillis()
        current = index
        inReader = false
        val tab = tabs[index]
        if (tab.space != space) {
            space = tab.space
            Spaces.current = space
        }
        tab.lastSeen = System.currentTimeMillis()
        wakeTab(tab)
        // The tab he goes to may be the one in the small window: it is simply
        // given back its full size where it already is.
        if (mini?.web === tab.web) mini?.release()
        // A video playing in the tab he leaves goes on in a small window. The
        // page is left in place (taking it out is what makes a site pause).
        val small = leaving?.web as? BabWebView
        if (leaving !== tab && small != null && Prefs.miniPlayer && small.parent === webContainer) {
            try {
                mini?.offer(small)
            } catch (e: Throwable) {
                CrashLog.record(this, "opening the small player", e)
                mini?.hide()
            }
        }
        for (i in webContainer.childCount - 1 downTo 0) {
            val child = webContainer.getChildAt(i)
            if (child !== tab.web && mini?.owns(child) != true) webContainer.removeViewAt(i)
        }
        if (tab.web.parent !== webContainer) {
            (tab.web.parent as? ViewGroup)?.removeView(tab.web)
            // Under the small window, which stays on top.
            webContainer.addView(tab.web, 0)
        }
        tab.web.requestFocus()
        updateChrome()
        applyStrip(null)
        checkBottomBarSoon(150)
    }

    private fun closeTab(index: Int) {
        if (index < 0 || index >= tabs.size) return
        val tab = tabs.removeAt(index)
        // Closing the tab that is making sound stops the sound: that is what
        // makes the notification trustworthy.
        if (tab.id == soundOwner) {
            soundTabs.remove(tab.id)
            soundOwner = -1
            PlaybackService.stop(this)
        }
        soundTabs.remove(tab.id)
        if (mini?.web === tab.web) mini?.hide()
        (tab.web.parent as? ViewGroup)?.removeView(tab.web)
        tab.web.stopLoading()
        tab.web.destroy()
        if (tabs.isEmpty()) {
            current = -1
            newTab(null)
            return
        }
        val wasCurrent = index == current
        when {
            index < current -> current -= 1
            index == current -> current = minOf(current, tabs.size - 1)
            current >= tabs.size -> current = tabs.size - 1
        }
        if (wasCurrent && tabs.getOrNull(current)?.space != tab.space) {
            // The tab he closed was the last one where it stood in its space:
            // the nearest one in the same space takes its place, and a space
            // left empty gets a blank tab rather than throwing him into another.
            val same = tabs.indices.filter { tabs[it].space == tab.space }
            val near = same.lastOrNull { it < index } ?: same.firstOrNull()
            if (near == null) {
                current = -1
                newTab(null, inSpace = tab.space)
                refreshTabsSheet()
                return
            }
            current = near
        }
        selectTab(current)
        // The cards are a plain list of views, so the list is rebuilt from the
        // tabs: without this the closed card keeps its space and leaves a hole,
        // and the new-tab card stays below it. Rebuilt with motion when the
        // stack is in front of him, so the cards under the closed one close the
        // gap instead of jumping into it.
        refreshTabsSheet()
    }

    private fun switchTab(delta: Int) {
        val next = neighbourIndex(delta, wrap = true) ?: return
        selectTab(next)
    }

    private fun currentTab(): Tab? = tabs.getOrNull(current)

    /** The space he is in now. With no other space made, every tab is in Main. */
    private var space: String = Spaces.MAIN

    /** The tabs in the space he is in, in their order. */
    private fun spaceTabs(): List<Tab> = tabs.filter { it.space == space }

    /** The tab next to the current one in its space, or null. */
    private fun neighbourIndex(delta: Int, wrap: Boolean): Int? =
        Spaces.neighbour(tabs.map { it.space }, current, delta, wrap)

    private fun tabOf(web: WebView): Tab? = tabs.firstOrNull { it.web === web }

    private fun load(url: String) {
        if (url.isBlank()) return
        val tab = currentTab() ?: newTab(url)
        inReader = false
        val target = upgradeTyped(tab, url)
        // An address he goes to himself takes that site's own setting.
        Urls.host(target).takeIf { it.isNotEmpty() }?.let { carriedDesktop.remove(DesktopSite.key(it)) }
        applyUserAgent(tab.web, target)
        tab.web.loadUrl(target)
    }

    /**
     * The two names Bab wears, built from the phone's own WebView name.
     *
     * With the Google switch on, the "wv" mark and Version/4.0 come off, because
     * that is what Google's sign-in refuses; every file Bab fetches knocks with
     * the same string, because some hosts refuse anything that is not a browser.
     */
    private fun rebuildUserAgents() {
        val systemUa = WebSettings.getDefaultUserAgent(this)
        uaForGoogleInside = Prefs.googleInside
        mobileUa = if (Prefs.googleInside) UserAgents.plainBrowser(systemUa) else systemUa
        desktopUa = UserAgents.desktop(mobileUa)
        Agents.remember(mobileUa)
        // The open tabs are told before they next ask for a page.
        tabs.forEach { tab -> applyUserAgent(tab.web, tab.address()) }
    }

    /** The site decides its layout from this, so it has to be right before the
     *  request leaves, not after the page has already arrived. */
    private fun applyUserAgent(web: WebView, url: String?) {
        val desktop = desktopHere(url)
        val wanted = agentFor(url)
        if (web.settings.userAgentString != wanted) {
            web.settings.userAgentString = wanted
        }
        // The client hints a page reads have to say the same thing as the name:
        // a desktop name with Android hints under it is the mismatch that gets
        // a page served its phone layout anyway.
        try {
            web.evaluateJavascript(
                UserAgents.clientHints(
                    wanted,
                    desktop,
                    // A Windows name with an Android platform version under it
                    // is one more thing for a page to notice.
                    if (desktop) "10.0.0" else android.os.Build.VERSION.RELEASE,
                    android.os.Build.MODEL
                ),
                null
            )
        } catch (e: Throwable) {
            // A page without the hints is still a page.
        }
        if (desktop) {
            web.settings.useWideViewPort = true
            web.settings.loadWithOverviewMode = true
        }
        try {
            // A desktop browser does not inflate text to suit a narrow screen,
            // and doing it on top of a 1280 layout that is already scaled down
            // is what made desktop pages look wrong rather than small. The
            // setting is not in the public surface any more, so it is asked for
            // by name and left alone if the engine no longer answers to it.
            val autosizing = web.settings.javaClass.getMethod(
                "setTextAutosizingEnabled", java.lang.Boolean.TYPE
            )
            autosizing.invoke(web.settings, !desktop)
        } catch (e: Throwable) {
            // An engine that will not say: the rest of the mode still stands.
        }
        tabOf(web)?.let { refreshDesktop(it, url) }
    }

    /** The name a page at this address is asked for under. */
    private fun agentFor(url: String?): String = if (desktopHere(url)) desktopUa else mobileUa

    private fun desktopHere(url: String?): Boolean {
        val host = Urls.host(url)
        return host.isNotEmpty() && (db.isDesktop(host) || DesktopSite.key(host) in carriedDesktop)
    }

    /** Sites shown as on a computer only because a link from such a page led there. Never saved. */
    private val carriedDesktop = HashSet<String>()

    /** A link followed from a desktop page keeps the page's layout, when he wants that. */
    private fun carryDesktop(from: String?, to: String?) {
        if (!Prefs.carryDesktop) return
        val host = Urls.host(to)
        if (host.isEmpty() || desktopHere(to) || !desktopHere(from)) return
        carriedDesktop.add(DesktopSite.key(host))
    }

    private fun goBack() {
        val tab = currentTab() ?: return
        if (inReader) {
            inReader = false
            if (readerSource.isNotEmpty()) {
                tab.web.loadUrl(readerSource)
                return
            }
        }
        if (!tab.web.canGoBack()) return
        val now = System.currentTimeMillis()
        val steps = BackBounce.steps(
            tab.web.url, tab.lastBackFrom, tab.lastBackAt, now,
            tab.web.copyBackForwardList().currentIndex
        )
        tab.lastBackFrom = tab.web.url
        tab.lastBackAt = now
        if (steps > 1 && tab.web.canGoBackOrForward(-steps)) {
            tab.web.goBackOrForward(-steps)
        } else {
            tab.web.goBack()
        }
    }

    private fun goForward() {
        val tab = currentTab() ?: return
        if (tab.web.canGoForward()) tab.web.goForward()
    }

    /**
     * The address bar lives in the pill's place, inside this window rather than
     * in a dialog: on Android 11 a focus request from a dialog window can be
     * dropped, which is why typing did nothing.
     */
    private fun openAddress() {
        val tab = currentTab() ?: return
        dismissPrompt()
        // One reveal. A tap and a finished drag both arrive here, and a second
        // call while it is rising or already up does nothing, so the field
        // cannot open twice in a row.
        if (tabsOpen || tabsAnimating) return
        if (!addressReveal.start()) return
        val raw = tab.web.url ?: ""
        val shown = if (raw == "about:blank") "" else raw
        pillRow.visibility = View.GONE
        findWrap.visibility = View.GONE
        suggestions.visibility = View.GONE
        addressWrap.visibility = View.VISIBLE
        quietAddressText = true
        addressInput.setText(shown)
        quietAddressText = false
        addressInput.setSelection(addressInput.text.length)
        // One continuous motion: the field slides in, and the keyboard comes
        // up when it has landed, not before and not twice.
        addressWrap.translationY = dp(14).toFloat()
        addressWrap.alpha = 0f
        addressWrap.animate()
            .translationY(0f)
            .alpha(1f)
            .setDuration(Motion.ms(170))
            .withEndAction {
                addressReveal.done()
                raiseKeyboard()
            }
            .start()
    }

    /** The keyboard, asked for once, after the field is in place. */
    private fun raiseKeyboard() {
        try {
            addressInput.requestFocus()
            window.setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
            )
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(addressInput, InputMethodManager.SHOW_IMPLICIT)
        } catch (e: Throwable) {
            CrashLog.record(this, "showing the keyboard", e)
        }
    }

    private fun submitAddress() {
        val text = addressInput.text.toString().trim()
        closeAddress()
        if (text.isEmpty()) return
        if (Commands.isCommand(text)) {
            val command = Commands.parse(text)
            if (command != null) runCommand(command)
            else toast("No command with that name. Type > to see them all.")
            return
        }
        val address = Urls.normalize(text, Prefs.engine)
        // Pasting a link to a file here must do what tapping it would do.
        when (FileNav.route(address)) {
            FileNav.Route.DOWNLOAD -> askDownload(
                address,
                currentTab()?.web?.settings?.userAgentString,
                null,
                null,
                -1,
                startedByTap = true
            )
            FileNav.Route.PAGE -> {
                // The page is open already: he is taken to it, not given a twin.
                val twin = tabs.indexOfFirst { it !== currentTab() && Tabs.sameAddress(it.address(), address) }
                if (twin >= 0) {
                    val here = currentTab()
                    val twinTab = tabs[twin]
                    selectTab(twin)
                    if (here != null && Tabs.isBlank(here.address()) && tabs.size > 1) {
                        tabs.indexOf(here).takeIf { it >= 0 }?.let { closeTab(it) }
                        tabs.indexOf(twinTab).takeIf { it >= 0 }?.let { selectTab(it) }
                    }
                    toast("Already open: Bab took you to that tab")
                } else {
                    load(address)
                }
            }
        }
    }

    /** A ">" command from the address bar, run against the page in front of him. */
    private fun runCommand(command: Commands.Command) {
        val tab = currentTab()
        val url = tab?.web?.url ?: ""
        when (command) {
            Commands.Command.SETTINGS ->
                startActivity(Intent(this, SettingsActivity::class.java))
            Commands.Command.DOWNLOADS ->
                startActivity(Intent(this, DownloadsActivity::class.java))
            Commands.Command.HISTORY -> openLibrary(LibraryActivity.MODE_HISTORY)
            Commands.Command.BOOKMARKS -> openLibrary(LibraryActivity.MODE_BOOKMARKS)
            Commands.Command.PRIVATE -> openPrivate()
            Commands.Command.READER -> toggleReader()
            Commands.Command.DESKTOP -> toggleDesktop(Urls.host(url))
            Commands.Command.NEW_TAB -> newTab(null)
            Commands.Command.SPACES -> showSpaces()
            Commands.Command.FIND -> openFind()
            Commands.Command.LATER -> saveForLater()
            Commands.Command.RELOAD -> tab?.web?.reload()
        }
    }

    /**
     * The address exactly as it stands in the field, edited or not. The keyboard
     * covers a toast at the foot of the screen, so the button answers as well:
     * a tick in the hand and a flash of the accent where he tapped.
     */
    private fun copyAddress() {
        val text = LinkCleaner.forSharing(addressInput.text?.toString().orEmpty())
        if (text.isBlank()) {
            toast("Nothing to copy")
            return
        }
        val manager = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        manager.setPrimaryClip(ClipData.newPlainText("Bab", text))
        try {
            if (Motion.haptics()) addressCopy.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        } catch (e: Throwable) {
            // A phone that cannot buzz still copies.
        }
        addressCopy.setColorFilter(getColor(R.color.accent))
        addressCopy.animate().scaleX(1.15f).scaleY(1.15f).setDuration(Motion.ms(90)).withEndAction {
            addressCopy.animate().scaleX(1f).scaleY(1f).setDuration(Motion.ms(120)).start()
            addressCopy.postDelayed({ addressCopy.clearColorFilter() }, 450)
        }.start()
        toast("Copied")
    }

    private fun closeAddress() {
        try {
            suggestions.visibility = View.GONE
        } catch (e: Throwable) {
            // Nothing to hide.
        }
        addressReveal.close()
        try {
            addressWrap.animate().cancel()
            addressWrap.translationY = 0f
            addressWrap.alpha = 1f
        } catch (e: Throwable) {
            // Nothing to put back.
        }
        addressWrap.visibility = View.GONE
        pillRow.visibility = View.VISIBLE
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(addressInput.windowToken, 0)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    /**
     * What a long press on the magnifier opens: every shortcut in one card.
     * It reads the page's own state, so desktop, reader, the bookmark and the
     * pin show whether they are on rather than just sitting there.
     */
    /** A bar button, a bar swipe or a tabs-screen shortcut, by its [BarActions] key. */
    private fun runBarAction(key: String) {
        try {
            when (key) {
                BarActions.FORWARD -> {
                    val web = currentTab()?.web
                    if (web != null && web.canGoForward()) web.goForward() else toast("Nothing to go forward to")
                }
                BarActions.TOOLS -> showQuickPanel()
                else -> quickAction(key)
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "running a bar action", e)
        }
    }

    /**
     * The buttons he chose, in front of the tab count. None chosen leaves the
     * bar exactly as it always was. Built again only when the choice changed.
     */
    private fun fillBarButtons() {
        try {
            val keys = BarActions.decode(Prefs.barButtons, BarActions.MAX_BUTTONS)
            val shown = BarActions.encode(keys)
            val forwardState = if (BarActions.FORWARD in keys) (currentTab()?.web?.canGoForward() == true).toString() else ""
            if (shown == barExtraShown && barExtra != null) {
                barExtra?.findViewWithTag<View>(BarActions.FORWARD)?.alpha = if (forwardState == "true") 1f else 0.35f
                return
            }
            barExtraShown = shown
            val box = barExtra ?: LinearLayout(this).also { made ->
                made.orientation = LinearLayout.HORIZONTAL
                made.gravity = Gravity.CENTER_VERTICAL
                pill.addView(made, pill.indexOfChild(tabCount))
                barExtra = made
            }
            box.removeAllViews()
            keys.forEach { key ->
                val choice = BarActions.find(key) ?: return@forEach
                val button = ImageView(this)
                button.setImageResource(choice.icon)
                button.imageTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.text_primary))
                button.setPadding(dp(9), dp(10), dp(9), dp(10))
                button.contentDescription = choice.label
                button.tag = key
                button.setOnClickListener { runBarAction(key) }
                button.setOnLongClickListener {
                    toast(choice.label)
                    true
                }
                if (key == BarActions.FORWARD) button.alpha = if (forwardState == "true") 1f else 0.35f
                box.addView(button, LinearLayout.LayoutParams(dp(36), dp(40)))
            }
            box.visibility = if (keys.isEmpty()) View.GONE else View.VISIBLE
            pillTitle.maxWidth = dp(BarActions.titleRoom(keys.size))
        } catch (e: Throwable) {
            CrashLog.record(this, "building the bar buttons", e)
        }
    }

    private fun showQuickPanel() {
        try {
            val tab = currentTab() ?: return
            val url = tab.web.url ?: ""
            val host = Urls.host(url)
            val state = QuickPanel.State(
                host = host,
                bookmarked = url.isNotEmpty() && url != "about:blank" && db.isBookmarked(url),
                pinned = tab.pinned,
                desktop = host.isNotEmpty() && db.isDesktop(host),
                reader = inReader,
                sendTo = SendApp.pickedName(this),
                listening = PageTools.speaking,
                siteText = SiteText.own(host) != null
            )
            QuickPanel.show(this, state, Prefs.quickOrder, Prefs.quickHidden) { action -> quickAction(action) }
        } catch (e: Throwable) {
            CrashLog.record(this, "opening the quick panel", e)
            toast("The panel could not open")
        }
    }

    private fun quickAction(action: String) {
        val tab = currentTab() ?: return
        val url = tab.web.url ?: ""
        val host = Urls.host(url)
        when (action) {
            QuickPanel.BOOKMARK -> {
                if (url.isEmpty() || url == "about:blank") {
                    toast("Nothing to bookmark yet.")
                } else if (db.isBookmarked(url)) {
                    db.removeBookmark(url)
                    toast("Bookmark removed")
                } else {
                    db.addBookmark(url, tab.web.title ?: url)
                    toast("Bookmarked")
                }
            }
            QuickPanel.PIN -> {
                tab.pinned = !tab.pinned
                if (tab.pinned) {
                    val at = tabs.indexOf(tab)
                    if (at > 0) {
                        tabs.removeAt(at)
                        tabs.add(0, tab)
                        current = 0
                    }
                }
                // A pin moves the tab to the front, so the cards travel to
                // their new places instead of reappearing there.
                refreshTabsSheet()
                toast(if (tab.pinned) "Tab pinned" else "Tab unpinned")
            }
            QuickPanel.DESKTOP -> toggleDesktop(host)
            QuickPanel.READER -> toggleReader()
            QuickPanel.SETTINGS -> startActivity(Intent(this, SettingsActivity::class.java))
            QuickPanel.SHIELD -> showShield(host)
            QuickPanel.NEW_TAB -> newTab(null)
            QuickPanel.SHARE -> if (url.isEmpty()) toast("Nothing to share yet.") else share(url)
            QuickPanel.COPY -> if (url.isEmpty()) toast("Nothing to copy yet.") else copy(LinkCleaner.forSharing(url))
            QuickPanel.FIND -> openFind()
            QuickPanel.TRANSLATE -> translatePage(url)
            QuickPanel.SAVE_LATER -> saveForLater()
            QuickPanel.READ_LIST -> showReadLater()
            QuickPanel.PDF -> saveAsPdf()
            QuickPanel.RELOAD -> tab.web.reload()
            QuickPanel.PRIVATE -> openPrivate()
            QuickPanel.BOOKMARKS -> openLibrary(LibraryActivity.MODE_BOOKMARKS)
            QuickPanel.HISTORY -> openLibrary(LibraryActivity.MODE_HISTORY)
            QuickPanel.DOWNLOADS -> startActivity(Intent(this, DownloadsActivity::class.java))
            QuickPanel.GRAB_MEDIA -> {
                // The page's own cookies go with the download, because half the
                // media on the web is only served to the session that saw it.
                val cookie = try {
                    android.webkit.CookieManager.getInstance().getCookie(url)
                } catch (_: Throwable) {
                    null
                }
                MediaGrabber.open(this, tab.web, url, agentFor(url), cookie) { said -> toast(said) }
            }
            QuickPanel.PASSWORDS -> openSettingsSection("passwords")
            // Edit is for the panel itself: which tiles show and in what order.
            // The address is edited by tapping the bar, as before.
            QuickPanel.EDIT -> editQuickPanel()
            QuickPanel.OPEN_APP -> if (url.isEmpty()) toast("Nothing to open yet.") else openExternal(url)
            QuickPanel.EXTENSIONS -> showPageExtensions()
            QuickPanel.SCAN_QR -> scanQr()
            QuickPanel.SEND_APP -> if (url.isEmpty()) toast("Nothing to send yet.") else SendApp.send(this, url)
            // The same card can change where links go, with "ask me every time"
            // in it, so a wrong destination is never more than one tap away.
            QuickPanel.SEND_APP_CHANGE -> SendApp.pick(this, onChange = {})
            QuickPanel.SPACES -> showSpaces()
            QuickPanel.ADD_HOME -> addToHome()
            QuickPanel.SAVE_OFFLINE -> saveOffline()
            QuickPanel.OFFLINE_LIST -> showOfflinePages()
            QuickPanel.SCREENSHOT -> takeFullScreenshot()
            QuickPanel.LISTEN -> listen()
            QuickPanel.SITE_TEXT -> chooseSiteText(host)
            QuickPanel.VOICE -> startVoiceSearch()
        }
    }

    private fun editQuickPanel() {
        val tab = currentTab() ?: return
        val url = tab.web.url ?: ""
        val host = Urls.host(url)
        val state = QuickPanel.State(
            host = host,
            bookmarked = false,
            pinned = tab.pinned,
            desktop = false,
            reader = inReader,
            sendTo = SendApp.pickedName(this),
            listening = PageTools.speaking
        )
        QuickPanel.showEditor(
            this,
            state,
            Prefs.quickOrder,
            Prefs.quickHidden,
            save = { order, hidden ->
                Prefs.quickOrder = order
                Prefs.quickHidden = hidden
            },
            // Done brings the panel back, so he sees what he made.
            done = { showQuickPanel() }
        )
    }

    private fun startVoiceSearch() {
        try {
            val intent = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(
                    android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    android.speech.RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH
                )
                .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Say what to search for")
            voiceSearch.launch(intent)
        } catch (e: Throwable) {
            toast("This phone has no voice typing. Google's app or keyboard adds it")
        }
    }

    /**
     * Puts the site on the Home screen as an app. Its name, start page, colour
     * and icon come from the site's own web app manifest when it has one, and
     * from the page and its icon when it has not.
     */
    private fun addToHome() {
        val tab = currentTab() ?: return
        val pageUrl = tab.web.url ?: ""
        if (!pageUrl.startsWith("https://") && !pageUrl.startsWith("http://")) {
            toast("Open a website first")
            return
        }
        if (!androidx.core.content.pm.ShortcutManagerCompat.isRequestPinShortcutSupported(this)) {
            toast("This phone's Home screen does not take shortcuts")
            return
        }
        val agent = tab.web.settings.userAgentString
        val pageIcon = tab.icon
        val pageTitle = tab.title
        toast("Reading the site…")
        tab.web.evaluateJavascript(
            "(function(){function h(s){var e=document.querySelector(s);return e?e.href:''}" +
                "function c(s){var e=document.querySelector(s);return e?e.content:''}" +
                "return JSON.stringify({m:h('link[rel=\"manifest\"]'),a:h('link[rel=\"apple-touch-icon\"]')," +
                "t:c('meta[name=\"theme-color\"]'),n:c('meta[name=\"application-name\"]')||c('meta[property=\"og:site_name\"]')})})()"
        ) { raw ->
            val info = try {
                MiniJson.parse(MiniJson.parse(raw) as? String ?: "{}") as? Map<*, *>
            } catch (e: Throwable) {
                null
            } ?: emptyMap<String, Any?>()
            val manifestUrl = MiniJson.text(info["m"]).orEmpty()
            val touchIcon = MiniJson.text(info["a"]).orEmpty()
            val metaColour = MiniJson.text(info["t"])?.let { WebApps.parseColour(it) }
            val metaName = MiniJson.text(info["n"]).orEmpty()
            Thread {
                var found: WebApps.Found? = null
                if (manifestUrl.isNotEmpty()) {
                    WebApps.fetch(manifestUrl, agent, 300_000)?.let { bytes ->
                        found = try {
                            WebApps.readManifest(String(bytes), manifestUrl, pageUrl)
                        } catch (e: Throwable) {
                            null
                        }
                    }
                }
                val icon = found?.icons?.let { WebApps.pickIcon(it) }
                var picture = icon?.let { WebApps.decode(WebApps.fetch(it.url, agent)) }
                var maskable = picture != null && icon?.maskable == true
                if (picture == null && touchIcon.isNotEmpty()) {
                    picture = WebApps.decode(WebApps.fetch(touchIcon, agent))
                    maskable = false
                }
                if (picture == null) picture = pageIcon
                val host = Urls.host(pageUrl)
                val name = found?.name?.takeIf { it.isNotBlank() }
                    ?: metaName.takeIf { it.isNotBlank() }
                    ?: Urls.displayName(pageTitle, host).ifBlank { host }
                val colour = (found?.colour ?: metaColour ?: picture?.let { TabTint.of(it) } ?: getColor(R.color.accent)) or 0xFF000000.toInt()
                val start = found?.start ?: pageUrl
                runOnUiThread {
                    if (isFinishing) return@runOnUiThread
                    confirmAddToHome(name, start, colour, picture, maskable)
                }
            }.start()
        }
    }

    private fun confirmAddToHome(name: String, start: String, colour: Int, picture: android.graphics.Bitmap?, maskable: Boolean) {
        val sheet = Panel.sheet(this)
        sheet.title("Add to Home screen")
        val preview = android.widget.ImageView(this)
        val icon = WebApps.adaptive(picture, colour, name, maskable)
        preview.setImageBitmap(icon)
        preview.clipToOutline = true
        preview.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, view.width * 0.28f)
            }
        }
        val holder = FrameLayout(this)
        holder.addView(preview, FrameLayout.LayoutParams(dp(72), dp(72), Gravity.CENTER))
        holder.setPadding(0, dp(6), 0, dp(6))
        sheet.add(holder)
        val field = sheet.input("Name on the Home screen", name) { typed -> pinWebApp(typed, start, colour, icon) }
        sheet.row("Add", sub = "Opens on its own, like an app: " + Urls.prettyReadable(start)) {
            pinWebApp(field.text.toString(), start, colour, icon)
        }
        sheet.show()
    }

    private fun pinWebApp(name: String, start: String, colour: Int, icon: android.graphics.Bitmap) {
        val app = WebApps.App(
            id = WebApps.idFor(start),
            name = Spaces.clean(name).ifBlank { Urls.host(start) },
            start = start,
            scope = DesktopSite.key(Urls.host(start)),
            colour = colour
        )
        if (WebApps.pin(this, app, icon)) {
            toast("Added. Your phone may ask you to place it")
        } else {
            toast("The Home screen did not take it")
        }
    }

    /** The page as it is now, kept on the phone for reading with no connection. */
    private fun saveOffline() {
        val tab = currentTab() ?: return
        val url = tab.web.url ?: ""
        if (Tabs.isBlank(url) || url.startsWith("file://")) {
            toast("Open a page first")
            return
        }
        val title = Urls.displayName(tab.title, Urls.host(url)).ifBlank { Urls.host(url) }
        // Pictures that load only on sight are loaded first, so the saved copy has them.
        toast("Loading the whole page first…")
        PageTools.warmThenSettle(tab.web) {
            PageTools.saveOffline(this, tab.web, title) { file ->
                if (file == null) toast("This page could not be kept") else toast("Saved for offline reading")
            }
        }
    }

    private fun showOfflinePages() {
        val pages = PageTools.offlinePages(this)
        val sheet = Panel.sheet(this)
        sheet.title(if (pages.isEmpty()) "Offline pages" else "Offline pages  ·  " + pages.size)
        if (pages.isEmpty()) {
            sheet.row("None yet", sub = "\"Save offline\" in this panel keeps the page you are on") {}
        }
        val format = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
        pages.forEach { page ->
            val size = android.text.format.Formatter.formatShortFileSize(this, page.file.length())
            sheet.row(page.title, sub = format.format(java.util.Date(page.savedAt)) + "  ·  " + size) {
                openOffline(page.file)
            }
        }
        if (pages.isNotEmpty()) {
            sheet.row("Delete a page…") {
                val pick = Panel.sheet(this)
                pick.title("Delete which?")
                pages.forEach { page ->
                    pick.row(page.title) {
                        page.file.delete()
                        toast("Deleted")
                    }
                }
                pick.show()
            }
        }
        sheet.show()
    }

    private fun openOffline(file: java.io.File) {
        val tab = newTab(null)
        tab.web.settings.allowFileAccess = true
        tab.web.loadUrl(android.net.Uri.fromFile(file).toString())
    }

    /** All of the page, top to bottom, as one picture in Downloads/Bab/Screenshots. */
    private fun takeFullScreenshot() {
        val tab = currentTab() ?: return
        if (Tabs.isBlank(tab.web.url)) {
            toast("Open a page first")
            return
        }
        toast("Taking the whole page… this takes a few seconds")
        bottomColumn.visibility = View.INVISIBLE
        PageTools.fullScreenshot(this, tab.web) { picture ->
            bottomColumn.visibility = View.VISIBLE
            if (picture == null) {
                toast("The page could not be pictured")
                return@fullScreenshot
            }
            Thread {
                val name = "Bab " + java.text.SimpleDateFormat("yyyy-MM-dd HH.mm.ss", java.util.Locale.US)
                    .format(java.util.Date()) + ".png"
                val saved = try {
                    PublicStorage.saveBytes(this, "Screenshots", name, "image/png", PageTools.png(picture))
                } catch (e: Throwable) {
                    null
                } finally {
                    picture.recycle()
                }
                runOnUiThread {
                    toast(if (saved != null) "Saved in Downloads/Bab/Screenshots" else "The picture could not be saved")
                }
            }.start()
        }
    }

    /** Reads the page out loud; the same tile stops it. */
    private fun listen() {
        if (PageTools.speaking) {
            PageTools.stop()
            toast("Stopped reading")
            return
        }
        val tab = currentTab() ?: return
        tab.web.evaluateJavascript(PageTools.TEXT_SCRIPT) { raw ->
            val text = try {
                MiniJson.parse(raw) as? String
            } catch (e: Throwable) {
                null
            }.orEmpty()
            PageTools.speak(
                this,
                text,
                ended = { },
                failed = { why -> runOnUiThread { toast(why) } }
            )
            if (text.isNotBlank()) toast("Reading the page. Tap Listen again to stop")
        }
    }

    /** A text size for this site only; the usual size for every other. */
    private fun chooseSiteText(host: String) {
        if (host.isEmpty()) {
            toast("Open a website first")
            return
        }
        val own = SiteText.own(host)
        val sheet = Panel.sheet(this)
        sheet.title("Text size on " + DesktopSite.key(host))
        sheet.row("Usual size", sub = Prefs.textZoom.toString() + "%  ·  as every other site", trailing = if (own == null) "✓" else null) {
            SiteText.set(host, null)
            currentTab()?.web?.settings?.textZoom = Prefs.textZoom
        }
        var percent = QuickPanel.TEXT_MIN
        while (percent <= QuickPanel.TEXT_MAX) {
            val value = percent
            sheet.row(value.toString() + "%", trailing = if (own == value) "✓" else null) {
                SiteText.set(host, value)
                currentTab()?.web?.settings?.textZoom = SiteText.zoomFor(host)
            }
            percent += 10
        }
        sheet.show()
    }

    /** The shield: whether it is on, what it stopped here, and the site's own switch. */
    private fun showShield(host: String) {
        val sheet = Panel.sheet(this)
        sheet.title("Shield")
        sheet.row(
            "Ad blocking",
            sub = if (Prefs.adsEnabled) "On for every site" else "Off for every site"
        ) {
            toggleAds(host)
            showShield(host)
        }
        sheet.row(
            "Stopped on this page",
            sub = if (blockedHere == 0) "Nothing yet" else blockedHere.toString() + " requests"
        ) {}
        if (Prefs.adsEnabled) {
            sheet.row(
                "Stopped on this site",
                sub = Ads.blockedOn(host).toString() + " since Bab started"
            ) {}
            val days = AdStats.days()
            val today = AdStats.lastDays(days, AdStats.dayKey(), 1)
            sheet.row(
                "Stopped today",
                sub = if (today == 0) "Nothing yet" else today.toString() + " requests"
            ) {}
            sheet.row("What the shield did", sub = "Days, sites and the data it saved") {
                openSettingsSection("shieldStats")
            }
        }
        if (Prefs.adsEnabled) {
            sheet.row(
                "Popups and ad jumps stopped",
                sub = if (popupsStopped == 0) "None yet" else popupsStopped.toString()
            ) {}
            lastStoppedPopup?.let { last ->
                sheet.row("Open the last one anyway", sub = Urls.pretty(last).take(60)) {
                    newTab(last)
                }
            }
            sheet.row(
                "Popup guard",
                sub = if (Prefs.popupGuard) "On: a popup opens only after a tap on a link" else "Off: only listed ad sites are stopped"
            ) {
                Prefs.popupGuard = !Prefs.popupGuard
                toast(if (Prefs.popupGuard) "Popup guard on" else "Popup guard off")
                showShield(host)
            }
        }
        if (Prefs.adsEnabled && host.isNotEmpty()) {
            sheet.row(
                "Ads on " + host,
                sub = if (Prefs.adsOffFor(host)) "Off here: tap to turn it back on" else "On here: tap to turn it off for this site"
            ) {
                Prefs.setAdsOffFor(host, !Prefs.adsOffFor(host))
                tabs.forEach { refreshShield(it) }
                currentTab()?.web?.reload()
            }
        }
        sheet.row("Which lists Bab uses", sub = "Third-party lists, their own licence lines") {
            openSettingsSection("lists")
        }
        sheet.show()
    }

    /**
     * Sign-in leaves Bab for a real browser tab. The page stays where it was, and
     * the line in the page area says why the app moved.
     */
    private fun openInBrowser(url: String): Boolean {
        // A page that keeps redirecting to Google must not open twenty browser
        // windows: one handoff every five seconds is plenty.
        val now = System.currentTimeMillis()
        if (now - lastHandoffAt < 5000L) {
            GoogleSignIn.note(url, false, "too soon after the last handoff")
            return false
        }
        lastHandoffAt = now
        val uri = android.net.Uri.parse(url)
        // Whichever browser is on this phone, if it speaks Custom Tabs. Nothing
        // here assumes Chrome: he does not have it.
        try {
            val provider = androidx.browser.customtabs.CustomTabsClient.getPackageName(this, null)
            if (provider != null && provider != packageName) {
                // The plain tab, as it always was. The ⬇ button is never put on a
                // sign-in: from there it could only bring Google back into Bab,
                // which Google refuses.
                val tab = androidx.browser.customtabs.CustomTabsIntent.Builder()
                    .setShowTitle(true)
                    .setUrlBarHidingEnabled(true)
                    .apply {
                        if (!GoogleSignIn.isSignIn(url)) {
                            downloadButton()?.let { (icon, tap) -> setActionButton(icon, Lang.t("Download with Bab"), tap, true) }
                        }
                    }
                    .build()
                tab.intent.setPackage(provider)
                tab.launchUrl(this, uri)
                return true
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "opening sign-in in a custom tab", e)
        }
        // No Custom Tabs support: the phone's own browser still does the job,
        // as long as it is not Bab itself (Bab set as the phone's browser would
        // only take the page straight back in).
        try {
            val plain = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val other = packageManager.queryIntentActivities(plain, 0)
                .map { it.activityInfo.packageName }
                .firstOrNull { it != packageName }
            if (other != null) {
                startActivity(plain.setPackage(other))
                return true
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "opening sign-in in a browser", e)
        }
        showNoBrowser(url)
        return false
    }

    /**
     * The ⬇ at the top of the phone's browser tab: the browser hands back the
     * page it is on, and Bab offers to download it (or open it in Bab).
     */
    private fun downloadButton(): Pair<android.graphics.Bitmap, android.app.PendingIntent>? = try {
        val drawable = androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ic_download)!!.mutate()
        drawable.setTint(android.graphics.Color.WHITE)
        val side = (24 * resources.displayMetrics.density).toInt()
        val bitmap = android.graphics.Bitmap.createBitmap(side, side, android.graphics.Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, side, side)
        drawable.draw(android.graphics.Canvas(bitmap))
        // Mutable, so the browser can fill in the address of the page it is on.
        val flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT or
            (if (android.os.Build.VERSION.SDK_INT >= 31) android.app.PendingIntent.FLAG_MUTABLE else 0)
        val tap = android.app.PendingIntent.getActivity(this, 41, Intent(this, QuickActivity::class.java), flags)
        bitmap to tap
    } catch (e: Throwable) {
        CrashLog.record(this, "making the browser tab's download button", e)
        null
    }

    /** Nothing on this phone can do it, and that is said plainly. */
    private fun showNoBrowser(url: String) {
        try {
            val sheet = Panel.sheet(this)
            sheet.title("No browser on this phone")
            sheet.row(
                "Google sign-in needs a real browser",
                sub = "Bab cannot sign in to Google inside itself, and there is no browser here to hand it to."
            ) {}
            sheet.row("Find a browser in the Play Store") {
                try {
                    startActivity(
                        Intent(
                            Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://play.google.com/store/search?q=browser&c=apps")
                        )
                    )
                } catch (e: Throwable) {
                    toast("Bab could not open the Play Store")
                }
            }
            sheet.row("Copy the address", sub = url) { copy(LinkCleaner.forSharing(url)) }
            sheet.show()
        } catch (e: Throwable) {
            toast("Google sign-in needs a browser, and this phone has none Bab can use")
        }
    }

    /** One quiet line, once, where he meets the limit. */
    private fun showSignInNotice(url: String) {
        try {
            val host = Urls.host(url)
            if (Prefs.signInNoticeShown(host)) return
            Prefs.signInNoticeShown(host, true)
            toast(GoogleSignIn.NOTICE)
        } catch (e: Throwable) {
            // A notice is not worth a crash.
        }
    }

    private fun openSettingsSection(section: String) {
        val intent = Intent(this, SettingsActivity::class.java)
        intent.putExtra("open", section)
        startActivity(intent)
    }

    /** Translates the page he is on into his own language. */
    private fun translatePage(url: String) {
        if (!url.startsWith("http")) {
            toast("Open a page first.")
            return
        }
        // A page already translated goes back to its own words.
        Translate.originalOf(url)?.let { original ->
            load(original)
            return
        }
        val phone = java.util.Locale.getDefault().language
        val target = if (phone.isEmpty() || phone == "en") "ar" else phone
        // In this tab, through Google's page proxy: the page's own links go on
        // translating, and Translate again shows the original.
        val inPlace = Translate.urlFor(url, target)
        if (inPlace != null) {
            NavLog.record(url, "allowed", "translated into " + target)
            load(inPlace)
        } else {
            newTab("https://translate.google.com/translate?sl=auto&tl=" + target + "&u=" + Uri.encode(url))
        }
    }

    /**
     * Keeps the page to read later: its article when the reader can find one,
     * so it reads without a connection, and its address either way.
     */
    private fun saveForLater() {
        val tab = currentTab() ?: return
        val url = tab.address() ?: ""
        if (!url.startsWith("http")) {
            toast("Open a page first.")
            return
        }
        val title = (tab.web.title ?: "").ifBlank { Urls.host(url) }
        try {
            tab.web.evaluateJavascript(WebScripts.READER_JS) { result ->
                val html = try {
                    unwrapJsString(result)?.let { JSONObject(it).optString("html", "") }
                        ?.takeIf { it.length >= 200 }
                } catch (e: Throwable) {
                    null
                }
                val item = ReadLater.Item(url, title, System.currentTimeMillis(), html)
                Thread { ReadLater.add(applicationContext, item) }.start()
                toast(if (html != null) "Saved to read later, offline too" else "Saved to read later")
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "saving a page for later", e)
        }
    }

    private fun showReadLater() {
        val items = ReadLater.all(this)
        val sheet = Panel.sheet(this).title("Saved pages")
        if (items.isEmpty()) {
            sheet.row("Nothing saved yet", sub = "Pull the bar down on a page, or tap Read later") {}
        }
        val day = java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault())
        items.forEach { item ->
            val sub = Urls.host(item.url) + "  ·  " + day.format(java.util.Date(item.saved)) +
                if (item.html != null) "  ·  offline" else ""
            sheet.row(item.title.ifBlank { Urls.host(item.url) }, sub = sub) { openSaved(item) }
        }
        sheet.show()
    }

    private fun openSaved(item: ReadLater.Item) {
        val sheet = Panel.sheet(this).title(item.title.ifBlank { Urls.host(item.url) })
        if (item.html != null) {
            sheet.row("Read it", sub = "The saved copy, without a connection") { readSaved(item) }
        }
        sheet.row("Open the page") { load(item.url) }
        sheet.row("Remove") {
            ReadLater.remove(this, item.url)
            toast("Removed")
        }
        sheet.show()
    }

    private fun readSaved(item: ReadLater.Item) {
        val tab = currentTab() ?: newTab(null)
        val html = item.html ?: return
        readerSource = item.url
        inReader = true
        tab.web.loadDataWithBaseURL(
            item.url,
            WebScripts.readerPage(item.title, html, Prefs.readerSize,
                ReaderLook.colours(Prefs.readerLook, Prefs.nightMode)),
            "text/html", "utf-8", item.url
        )
    }

    /** The system print screen, where "Save as PDF" lives. */
    private fun saveAsPdf() {
        val tab = currentTab() ?: return
        try {
            val name = tab.web.title?.ifBlank { null } ?: Urls.host(tab.web.url ?: "").ifBlank { "Bab page" }
            // The pictures further down load first, or the PDF has holes where they go.
            toast("Loading the whole page first…")
            PageTools.warmThenSettle(tab.web) {
                try {
                    val manager = getSystemService(Context.PRINT_SERVICE) as PrintManager
                    manager.print(name, tab.web.createPrintDocumentAdapter(name), null)
                } catch (e: Throwable) {
                    CrashLog.record(this, "opening the print screen", e)
                    toast("Bab could not open the print screen")
                }
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "opening the print screen", e)
            toast("Bab could not open the print screen")
        }
    }

    /**
     * The tab counter is a handle: pulling it up brings the tabs screen with the
     * finger, the cards settling into a stack as it rises, and it finishes when
     * the pull passes a third of the way or is flicked. Letting go early drops
     * it back down. A plain tap opens it the same way, quickly.
     */
    private val tabDrag = object : View.OnTouchListener {
        private var startY = 0f
        private var dragged = false
        private var lastY = 0f
        private var lastAt = 0L
        private var speed = 0f

        override fun onTouch(view: View, event: MotionEvent): Boolean {
            // The flick between tabs is fed first: wiring the pull used to
            // replace the detector on the same views and lose it.
            if (this@MainActivity::pillSwipe.isInitialized) pillSwipe.onTouchEvent(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startY = event.rawY
                    lastY = event.rawY
                    lastAt = event.eventTime
                    speed = 0f
                    dragged = false
                    prepareTabsSheet()
                    return false
                }
                MotionEvent.ACTION_MOVE -> {
                    val since = (event.eventTime - lastAt).coerceAtLeast(1L)
                    speed = (lastY - event.rawY) * 1000f / since
                    lastY = event.rawY
                    lastAt = event.eventTime
                    val rise = startY - event.rawY
                    if (rise > dp(12)) {
                        dragged = true
                        view.parent?.requestDisallowInterceptTouchEvent(true)
                        moveTabsSheet(rise.coerceAtLeast(0f))
                        return true
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!dragged && event.actionMasked == MotionEvent.ACTION_UP &&
                        event.rawY - startY > dp(44)
                    ) {
                        // Pulled down: the page is kept to read later.
                        saveForLater()
                        return true
                    }
                    if (dragged) {
                        val rise = startY - event.rawY
                        // Far enough, or flicked up: it opens.
                        finishTabsSheet(rise > dp(160) || speed > 900f)
                        return true
                    }
                }
            }
            return false
        }
    }

    /** The new-tab page, shown whenever the tab has nothing loaded. */
    private fun showNewTabPage() {
        try {
            val page = newTabPage ?: NewTabPage(this).also { built ->
                webContainer.addView(
                    built.view(),
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
                newTabPage = built
            }
            // Changing tabs empties the page area and puts the tab's WebView
            // back alone, which took the new-tab page with it: the page was
            // made visible again but was no longer on the screen, so the
            // clock never came back. It is put back on top whenever it is
            // not where it belongs.
            val view = page.view()
            if (view.parent !== webContainer) {
                (view.parent as? ViewGroup)?.removeView(view)
                webContainer.addView(
                    view,
                    FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                )
            } else if (webContainer.indexOfChild(view) != webContainer.childCount - 1) {
                view.bringToFront()
            }
            view.visibility = View.VISIBLE
            page.start()
        } catch (e: Throwable) {
            CrashLog.record(this, "showing the new tab page", e)
        }
    }

    private fun hideNewTabPage() {
        try {
            newTabPage?.let { page ->
                page.stop()
                page.view().visibility = View.GONE
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "hiding the new tab page", e)
        }
    }

    /** What the new-tab page shows as shortcuts, in the order he added them. */
    fun shortcuts(): List<Entry> {
        return Prefs.shortcuts.split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            // A line may carry a name and a colour after the address, separated
            // by a bar; the address is what the browser needs.
            .map { Entry(it.substringBefore('|'), Urls.host(it.substringBefore('|')), 0L) }
    }

    fun addShortcut(url: String) {
        // The lines are kept as they are, names and colours included: adding a
        // site must never rewrite the ones already there.
        val lines = Prefs.shortcuts.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.any { it.substringBefore('|') == url }) return
        Prefs.shortcuts = (lines + url).joinToString("\n")
        toast("Added to the new tab page")
    }

    fun clearShortcuts() {
        Prefs.shortcuts = ""
        toast("Shortcuts cleared")
    }

    fun openUrl(url: String) {
        load(url)
    }

    fun openAddressBar() {
        openAddress()
    }

    fun toastFor(text: String) {
        toast(text)
    }

    /** The pill gets out of the way when he scrolls down, and comes back up. */
    private fun hidePill() {
        if (pillHidden) return
        pillHidden = true
        try {
            pillRow.animate()
                .translationY(pillRow.height + dp(24).toFloat())
                .alpha(0f)
                .setDuration(Motion.ms(180))
                .start()
        } catch (e: Throwable) {
            // Leave it where it is.
        }
    }

    private fun showPill() {
        if (!pillHidden) return
        pillHidden = false
        try {
            pillRow.animate().translationY(0f).alpha(1f).setDuration(Motion.ms(180)).start()
        } catch (e: Throwable) {
            // Leave it where it is.
        }
    }

    /** The pill and its children all accept the upward pull, taps stay taps. */
    private fun wireTabsDrag() {
        try {
            listOf(pill, siteIcon, pillTitle, tabCount).forEach { view ->
                view.setOnTouchListener(tabDrag)
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "wiring the tabs pull", e)
        }
    }

    /** Builds the sheet once, parked below the screen and ready to be pulled up. */
    private fun prepareTabsSheet() {
        try {
            if (tabsOverlay == null) {
                val root = findViewById<ViewGroup>(R.id.root)
                val overlay = FrameLayout(this)
                overlay.setBackgroundColor(getColor(R.color.panel_solid))
                overlay.visibility = View.GONE
                val column = LinearLayout(this)
                column.orientation = LinearLayout.VERTICAL
                column.setPadding(dp(14), dp(18), dp(14), dp(10))

                tabsCountLine = TextView(this).apply {
                    setTextColor(getColor(R.color.text_secondary))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setPadding(dp(6), 0, dp(6), dp(12))
                }
                column.addView(tabsCountLine)

                val spacesScroll = android.widget.HorizontalScrollView(this).apply {
                    isHorizontalScrollBarEnabled = false
                }
                spacesRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(2), 0, dp(2), dp(10))
                }
                spacesScroll.addView(spacesRow)
                column.addView(spacesScroll)

                tabsActions = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(dp(2), 0, dp(2), dp(10))
                }
                column.addView(tabsActions)

                tabsFilterInput = EditText(this).apply {
                    hint = "Search your tabs"
                    setSingleLine(true)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    setTextColor(getColor(R.color.text_primary))
                    setHintTextColor(getColor(R.color.text_secondary))
                    background = android.graphics.drawable.GradientDrawable().apply {
                        setColor(0x14000000)
                        cornerRadius = dp(14).toFloat()
                    }
                    setPadding(dp(14), dp(10), dp(14), dp(10))
                    visibility = View.GONE
                    addTextChangedListener(object : android.text.TextWatcher {
                        override fun beforeTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) = Unit
                        override fun onTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) = Unit
                        override fun afterTextChanged(t: android.text.Editable?) {
                            val next = t?.toString().orEmpty()
                            if (next != tabsFilter) {
                                tabsFilter = next
                                fillTabsSheet()
                            }
                        }
                    })
                }
                column.addView(tabsFilterInput, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) })

                val scroll = ScrollView(this)
                tabsCards = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                scroll.addView(tabsCards)
                // A touch that starts on the list never reaches the sheet above
                // it: the list scrolls, so it takes the gesture first. The pull
                // down therefore listens on the list itself.
                scroll.setOnTouchListener(pullDown)
                tabsCards?.setOnTouchListener(pullDown)
                tabsScroll = scroll
                column.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

                overlay.addView(
                    column,
                    FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                )
                root.addView(
                    overlay,
                    ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                )
                tabsBottomBar = buildTabsBottomBar()
                overlay.addView(tabsBottomBar, FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                ).apply { bottomMargin = dp(22) })
                overlay.setOnTouchListener(sheetDrag)
                tabsOverlay = overlay
            }
            fillTabsSheet()
        } catch (e: Throwable) {
            CrashLog.record(this, "preparing the tabs screen", e)
        }
    }

    /** Where the sheet sits for a given pull, from all the way down to open. */
    private fun moveTabsSheet(rise: Float) {
        val overlay = tabsOverlay ?: return
        val height = overlay.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        val shown = rise.coerceIn(0f, height.toFloat())
        overlay.visibility = View.VISIBLE
        overlay.translationY = height - shown
        overlay.alpha = (shown / height).coerceIn(0f, 1f)
        fanCards(shown / height)
    }

    private fun finishTabsSheet(open: Boolean) {
        val overlay = tabsOverlay ?: return
        if (tabsAnimating) return
        tabsAnimating = true
        val height = overlay.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        val target = if (open) 0f else height.toFloat()
        // Opened from the bar (not dragged up by hand): the cards rise with the
        // screen in the same motion, rather than vanishing and coming back
        // once it has landed.
        val fromBottom = open && overlay.translationY >= height * 0.9f
        if (open) {
            fanCards(1f)
            if (fromBottom) settleCards()
        }
        // One curve for the page and the screen, so they move as one: a spring
        // up, and a smooth ease down that is moving from the first frame.
        val curve: android.animation.TimeInterpolator =
            if (open) PillWarp.Spring(0.82f, 12f) else android.view.animation.PathInterpolator(0.35f, 0f, 0.65f, 1f)
        val length = Motion.ms(if (open) 420 else 240)
        webContainer.animate().scaleX(if (open) 0.94f else 1f).scaleY(if (open) 0.94f else 1f)
            .alpha(if (open) 0.45f else 1f)
            .setInterpolator(curve)
            .setDuration(length).start()
        overlay.animate()
            .translationY(target)
            // The screen stays solid on the way down: fading it over the page
            // is what made the closing look muddy.
            .alpha(if (open) 1f else overlay.alpha)
            .setInterpolator(curve)
            .setDuration(length)
            .withEndAction {
                tabsAnimating = false
                if (open) {
                    tabsOpen = true
                } else {
                    tabsOpen = false
                    overlay.visibility = View.GONE
                }
            }
            .start()
    }

    private fun openTabsSheet() {
        if (tabsOpen || tabsAnimating) return
        dismissPrompt()
        try {
            // The page he is looking at is the one that becomes a card, so it is
            // pictured before the switcher covers it.
            tabs.getOrNull(current)?.let { rememberPreview(it) }
            prepareTabsSheet()
            val overlay = tabsOverlay ?: return
            val height = overlay.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
            overlay.visibility = View.VISIBLE
            overlay.translationY = height.toFloat()
            overlay.alpha = 1f
            // The page steps back as the cards come forward (in finishTabsSheet,
            // on the same curve), which is what makes the switcher feel opened.
            finishTabsSheet(true)
        } catch (e: Throwable) {
            CrashLog.record(this, "opening the tabs screen", e)
        }
    }

    /** The cards arrive one under the other rather than all at once. */
    private fun settleCards() {
        val cards = tabsCards ?: return
        val count = cards.childCount
        for (index in 0 until count) {
            val card = cards.getChildAt(index)
            // Where the fan put it is where it lands.
            val endY = card.translationY
            val endScale = card.scaleX
            val endAlpha = card.alpha.takeIf { it > 0f } ?: 1f
            // The ones further down start further down, so the stack opens
            // upward like a deck being fanned, each landing on a soft spring.
            card.translationY = endY + (dp(24) + dp(18) * index.coerceAtMost(10)).toFloat()
            card.scaleX = endScale * 0.94f
            card.scaleY = 0.94f
            card.alpha = endAlpha * 0.3f
            card.animate().translationY(endY).scaleX(endScale).scaleY(1f).alpha(endAlpha)
                .setStartDelay(Motion.ms((40 + index * 28).coerceAtMost(260)))
                .setInterpolator(PillWarp.Spring(0.7f, 13f))
                .setDuration(Motion.ms(480))
                .start()
        }
    }

    /** Cards spread apart as the sheet rises, so the stack fans out. */
    private fun fanCards(progress: Float) {
        val cards = tabsCards ?: return
        if (Prefs.tabsLook != TabScreens.CLASSIC) {
            // The newer looks hold their own shapes: nothing fans out of them.
            for (index in 0 until cards.childCount) {
                val child = cards.getChildAt(index)
                child.translationY = 0f
                child.scaleX = 1f
                child.alpha = 1f
            }
            return
        }
        val spread = dp(10) * progress.coerceIn(0f, 1f)
        for (index in 0 until cards.childCount) {
            val card = cards.getChildAt(index)
            // The finger takes the cards over from any motion still running.
            card.animate().cancel()
            card.translationY = -spread * index
            card.scaleX = 1f - 0.02f * index
            card.alpha = 1f - 0.06f * index
        }
    }

    /** The pull that closes the sheet, on the list and on every card. */
    private val pullDown by lazy {
        SheetPull(
            sheet = { tabsOverlay },
            listScroll = { tabsScroll?.scrollY ?: 0 },
            thresholdPx = dp(160),
            onDrag = { down ->
                val overlay = tabsOverlay
                if (overlay != null) {
                    val height = overlay.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
                    val shift = down.coerceIn(0f, height.toFloat())
                    overlay.translationY = shift
                    overlay.alpha = (1f - shift / height).coerceIn(0f, 1f)
                    fanCards((1f - shift / height).coerceIn(0f, 1f))
                }
            },
            onRelease = { close -> finishTabsSheet(close) }
        )
    }

    private val sheetDrag = object : View.OnTouchListener {
        private var startY = 0f
        private var moving = false
        private var lastY = 0f
        private var lastAt = 0L
        private var speed = 0f

        override fun onTouch(view: View, event: MotionEvent): Boolean {
            val overlay = tabsOverlay ?: return false
            val height = overlay.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startY = event.rawY
                    lastY = event.rawY
                    lastAt = event.eventTime
                    speed = 0f
                    moving = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val down = event.rawY - startY
                    val since = (event.eventTime - lastAt).coerceAtLeast(1L)
                    speed = (event.rawY - lastY) * 1000f / since
                    lastY = event.rawY
                    lastAt = event.eventTime
                    if (down > dp(12)) {
                        moving = true
                        // The sheet follows the finger down, never past the top.
                        val shift = down.coerceAtLeast(0f)
                        overlay.translationY = shift
                        overlay.alpha = (1f - shift / height).coerceIn(0f, 1f)
                        fanCards((1f - shift / height).coerceIn(0f, 1f))
                        return true
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (moving) {
                        val down = event.rawY - startY
                        // Past the mark, or thrown: it closes. Let go early and it
                        // settles back where it was.
                        val thrown = speed > 900f
                        finishTabsSheet(down < dp(160) && !thrown)
                        return true
                    }
                }
            }
            return false
        }
    }

    /** Close empty and close all, kept apart so one is safe and one is deliberate. */
    private fun fillTabActions() {
        val row = tabsActions ?: return
        row.removeAllViews()
        val empties = spaceTabs().count { Tabs.isBlank(it.address()) }
        val open = spaceTabs().size
        row.addView(
            tabAction(
                if (empties > 0) "Close " + empties + " empty" else "No empty tabs",
                empties > 0 && open > 1
            ) { closeEmptyTabs() },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        row.addView(
            tabAction("Close all " + open, open > 1) { askCloseAll() },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        if (closedTabs.isNotEmpty()) {
            row.addView(
                tabAction("Reopen " + closedTabs.size, true) { reopenClosed() },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
        }
        // The look of this screen, changed from the screen itself.
        row.addView(
            tabAction("Look ▾", true) { chooseTabsLook() },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        fillTabShortcuts(row)
    }

    /** The shortcuts he picked for this screen, in a row of their own under the actions. */
    private var tabShortcutRow: LinearLayout? = null

    private fun fillTabShortcuts(actions: LinearLayout) {
        try {
            val keys = BarActions.decode(Prefs.tabShortcuts, BarActions.MAX_SHORTCUTS)
            val parent = actions.parent as? LinearLayout ?: return
            val row = tabShortcutRow ?: LinearLayout(this).also { made ->
                made.orientation = LinearLayout.HORIZONTAL
                made.setPadding(dp(2), 0, dp(2), dp(10))
                parent.addView(made, parent.indexOfChild(actions) + 1)
                tabShortcutRow = made
            }
            row.removeAllViews()
            keys.forEach { key ->
                val choice = BarActions.find(key) ?: return@forEach
                row.addView(
                    tabAction(choice.label, true) {
                        closeTabsSheet()
                        runBarAction(key)
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                )
            }
            row.visibility = if (keys.isEmpty()) View.GONE else View.VISIBLE
        } catch (e: Throwable) {
            CrashLog.record(this, "showing the tabs shortcuts", e)
        }
    }

    /**
     * A sideways drag closes one tab. The card follows the finger, and letting go
     * past a third of its width takes it out of the list. Up and down still
     * scrolls and still pulls the sheet, because only a sideways move counts.
     */
    private fun swipeToClose(card: View, tabId: Int) {
        var downX = 0f
        var downY = 0f
        var dragging = false
        card.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    dragging = false
                    // The card under his finger lifts a little, so the stack
                    // answers him before he has decided anything.
                    view.animate().scaleX(1.015f).scaleY(1.015f).setDuration(Motion.ms(90)).start()
                    // The pull down that spreads the cards still gets the gesture.
                    pullDown.onTouch(view, event)
                    false
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    when (SwipeAway.decide(dx, dy, view.width, false)) {
                        SwipeAway.Move.DRAG -> {
                            dragging = true
                            view.translationX = dx
                            view.alpha = 1f - (kotlin.math.abs(dx) / (view.width.coerceAtLeast(1) * 1.6f))
                            true
                        }
                        else -> pullDown.onTouch(view, event)
                    }
                }
                android.view.MotionEvent.ACTION_UP -> {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(Motion.ms(120)).start()
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (!dragging) {
                        pullDown.onTouch(view, event)
                        false
                    } else {
                        dragging = false
                        if (SwipeAway.decide(dx, dy, view.width, true) == SwipeAway.Move.CLOSE) {
                            // Reopen in the header covers a mistake, so a single
                            // swipe needs no question.
                            view.animate()
                                .translationX(if (dx > 0) view.width.toFloat() else -view.width.toFloat())
                                .alpha(0f)
                                .setDuration(Motion.ms(160))
                                .withEndAction {
                                    // The place is looked up now, not when the
                                    // card was built: another tab may have gone
                                    // since, and closing by an old number would
                                    // close the wrong one.
                                    val at = tabs.indexOfFirst { it.id == tabId }
                                    if (at >= 0) {
                                        tabs[at].web.url?.takeIf { !Tabs.isBlank(it) }
                                            ?.let { closedTabs.add(it) }
                                        closeTab(at)
                                    }
                                }
                                .start()
                        } else {
                            view.animate().translationX(0f).alpha(1f).setDuration(Motion.ms(120)).start()
                        }
                        true
                    }
                }
                android.view.MotionEvent.ACTION_CANCEL -> {
                    if (dragging) {
                        dragging = false
                        view.animate().translationX(0f).alpha(1f).setDuration(Motion.ms(120)).start()
                        true
                    } else {
                        false
                    }
                }
                else -> false
            }
        }
    }

    /** One action, in the switcher's own quiet type. */
    private fun tabAction(text: String, enabled: Boolean, onClick: () -> Unit): TextView {
        val view = TextView(this)
        view.text = text
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        view.setTypeface(view.typeface, android.graphics.Typeface.BOLD)
        view.setTextColor(getColor(if (enabled) R.color.text_primary else R.color.text_secondary))
        view.setPadding(dp(10), dp(10), dp(10), dp(10))
        view.alpha = if (enabled) 1f else 0.45f
        if (enabled) view.setOnClickListener { onClick() }
        return view
    }

    /**
     * The safe sweep: only tabs that never went anywhere. The tab he is looking
     * at is kept even when it is empty, so a sweep never leaves him with nothing.
     */
    private fun closeEmptyTabs() {
        var index = tabs.size - 1
        var closed = 0
        // The stack is rebuilt once at the end, not once per closed tab, so a
        // sweep is one motion rather than a dozen.
        sheetBatching++
        try {
            while (index >= 0) {
                val tab = tabs[index]
                if (tab.space == space && Tabs.isBlank(tab.address()) && index != current && spaceTabs().size > 1) {
                    // Only a real page is worth remembering: an empty tab has
                    // nothing to reopen.
                    tab.address()?.takeIf { !Tabs.isBlank(it) }?.let { closedTabs.add(it) }
                    closeTab(index)
                    closed++
                }
                index--
            }
        } finally {
            sheetBatching--
        }
        refreshTabsSheet()
        toast(if (closed > 0) "Closed " + closed + " empty tabs" else "No empty tabs to close")
    }

    /** Wiping every tab is deliberate: it says how many, and names the one he is on. */
    private fun askCloseAll() {
        val here = currentTab()
        val where = here?.let { tab ->
            val host = Urls.host(tab.address())
            Urls.displayName(tab.title.ifBlank { host }, host).ifBlank { "a blank tab" }
        } ?: "a blank tab"
        val sheet = Panel.sheet(this)
        sheet.title("Close all " + spaceTabs().size + " tabs?")
        sheet.row(
            "Every tab closes, including the one you are on",
            sub = "You are on: " + where
        ) { closeEveryTab() }
        sheet.row("Keep them") {}
        sheet.show()
    }

    private fun closeEveryTab() {
        if (tabs.any { it.space != space }) {
            // Other spaces keep their tabs: "close all" is about the one he is in.
            closeSpaceTabs()
            return
        }
        tabs.forEach { tab ->
            tab.address()?.takeIf { !Tabs.isBlank(it) }?.let { closedTabs.add(it) }
            if (mini?.web === tab.web) mini?.hide()
            (tab.web.parent as? ViewGroup)?.removeView(tab.web)
            try {
                tab.web.stopLoading()
                tab.web.destroy()
            } catch (e: Throwable) {
                // A tab that will not die must not stop the rest.
            }
        }
        tabs.clear()
        current = -1
        sheetBatching++
        try {
            newTab(null)
        } finally {
            sheetBatching--
        }
        refreshTabsSheet()
        toast("Closed every tab. One blank tab is open")
    }

    /** "Close all" in a space: its tabs go, the other spaces keep theirs. */
    private fun closeSpaceTabs() {
        val leaving = tabs.filter { it.space == space }
        sheetBatching++
        try {
            leaving.forEach { tab ->
                tab.address()?.takeIf { !Tabs.isBlank(it) }?.let { closedTabs.add(it) }
                val at = tabs.indexOf(tab)
                if (at < 0) return@forEach
                if (tab.id == soundOwner) {
                    soundOwner = -1
                    PlaybackService.stop(this)
                }
                soundTabs.remove(tab.id)
                tabs.removeAt(at)
                if (at < current) current--
                if (mini?.web === tab.web) mini?.hide()
                (tab.web.parent as? ViewGroup)?.removeView(tab.web)
                try {
                    tab.web.stopLoading()
                    tab.web.destroy()
                } catch (e: Throwable) {
                    // A tab that will not die must not stop the rest.
                }
            }
            current = -1
            newTab(null, inSpace = space)
        } finally {
            sheetBatching--
        }
        refreshTabsSheet()
        toast("Closed the tabs in " + Spaces.find(space).name + ". One blank tab is open")
    }

    /** The chips along the top of the tabs screen: every space, then a +. */
    private fun fillSpacesRow() {
        val row = spacesRow ?: return
        row.removeAllViews()
        Spaces.all().forEach { item ->
            val count = tabs.count { it.space == item.id }
            val chip = spaceChip(item.name + "  " + count, item.colour, item.id == space)
            chip.setOnClickListener { goToSpace(item.id) }
            chip.setOnLongClickListener {
                editSpace(item)
                true
            }
            row.addView(chip)
        }
        val add = spaceChip("+ Space", getColor(R.color.text_secondary), false)
        add.setOnClickListener { askNewSpace() }
        row.addView(add)
    }

    private fun spaceChip(text: String, colour: Int, on: Boolean): TextView {
        val chip = TextView(this)
        chip.text = text
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        chip.setTypeface(chip.typeface, if (on) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
        chip.setTextColor(if (on) Color.WHITE else getColor(R.color.text_primary))
        chip.setPadding(dp(14), dp(8), dp(14), dp(8))
        val shape = android.graphics.drawable.GradientDrawable()
        shape.cornerRadius = dp(18).toFloat()
        if (on) {
            shape.setColor(colour)
        } else {
            shape.setColor((colour and 0x00FFFFFF) or 0x26000000)
            shape.setStroke(dp(1), (colour and 0x00FFFFFF) or 0x66000000)
        }
        chip.background = shape
        chip.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).also { it.marginEnd = dp(8) }
        return chip
    }

    /** Into another space: its last-seen tab, or a blank one if it has none. */
    private fun goToSpace(id: String) {
        if (id == space && currentTab()?.space == id) {
            refreshTabsSheet()
            return
        }
        space = id
        Spaces.current = id
        val inIt = tabs.indices.filter { tabs[it].space == id }
        val pick = inIt.maxByOrNull { tabs[it].lastSeen }
        if (pick != null) selectTab(pick) else newTab(null, inSpace = id)
        if (tabsScreenShowing()) fillTabsSheet() else toast("Space: " + Spaces.find(id).name)
    }

    private fun askNewSpace(then: ((Spaces.Space) -> Unit)? = null) {
        val sheet = Panel.sheet(this)
        sheet.title("New space")
        var separate = false
        val separateRow = if (SpaceProfiles.supported()) {
            Grouped.switchRow(
                this,
                R.drawable.ic_key,
                "Its own sign-ins",
                "Cookies and logins apart from your other spaces",
                false
            ) { on -> separate = on }
        } else null
        val name = sheet.input("Name, like Work or Films", "") { typed ->
            val made = Spaces.add(typed, separate)
            if (then != null) then(made) else goToSpace(made.id)
        }
        separateRow?.let { sheet.add(it) }
        sheet.row("Make it") {
            val made = Spaces.add(name.text.toString(), separate)
            if (then != null) then(made) else goToSpace(made.id)
        }
        sheet.show()
        name.requestFocus()
        name.postDelayed({
            (getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager)
                ?.showSoftInput(name, 0)
        }, 150)
    }

    /** A hold on a space's chip: rename, colour, remove. */
    private fun editSpace(item: Spaces.Space) {
        val sheet = Panel.sheet(this)
        sheet.title(item.name + if (item.isolated) "  ·  own sign-ins" else "")
        if (item.isMain) {
            sheet.row("Main is always here", sub = "Its tabs are the ones you had before spaces") {}
            sheet.show()
            return
        }
        sheet.row("Rename") {
            val ask = Panel.sheet(this)
            ask.title("Rename " + item.name)
            ask.input("Name", item.name) { typed ->
                Spaces.rename(item.id, typed)
                refreshAfterSpaces()
            }
            ask.show()
        }
        sheet.row("Change colour") {
            val pick = Panel.sheet(this)
            pick.title("Colour")
            Spaces.COLOURS.forEachIndexed { i, colour ->
                pick.add(spaceChip("Colour " + (i + 1), colour, colour == item.colour).also { chip ->
                    chip.setOnClickListener {
                        Spaces.recolour(item.id, colour)
                        pick.dismiss()
                        refreshAfterSpaces()
                    }
                })
            }
            pick.show()
        }
        val count = tabs.count { it.space == item.id }
        sheet.row("Remove this space", sub = if (count == 0) "It has no tabs" else "Its " + count + " tabs move to Main") {
            removeSpace(item)
        }
        sheet.show()
    }

    private fun removeSpace(item: Spaces.Space) {
        val moving = tabs.filter { it.space == item.id }
        sheetBatching++
        try {
            moving.forEach { tab -> moveTabToSpace(tab, Spaces.MAIN, quiet = true) }
        } finally {
            sheetBatching--
        }
        Spaces.remove(item.id)
        if (space == item.id) goToSpace(Spaces.MAIN)
        // Its sign-ins are forgotten once nothing uses them any more.
        if (moving.isEmpty()) SpaceProfiles.delete(item.profile)
        refreshAfterSpaces()
        toast("Removed " + item.name)
    }

    /**
     * Moves a tab into another space. Between spaces that share sign-ins the
     * page simply changes group; into or out of one with its own, the page is
     * opened again there, because a WebView cannot change its profile.
     */
    private fun moveTabToSpace(tab: Tab, to: String, quiet: Boolean = false) {
        if (tab.space == to) return
        val fromProfile = Spaces.find(tab.space).profile
        val toProfile = Spaces.find(to).profile
        if (fromProfile == toProfile) {
            tab.space = to
        } else {
            val url = tab.address()?.takeIf { !Tabs.isBlank(it) }
            val wasCurrent = currentTab() === tab
            val made = newTab(url, select = false, sleeping = url != null, inSpace = to)
            val at = tabs.indexOf(tab)
            if (at >= 0) closeTab(at)
            // He moved the page he was reading: he goes with it.
            if (wasCurrent && !quiet) tabs.indexOf(made).takeIf { it >= 0 }?.let { selectTab(it) }
        }
        if (!quiet) {
            refreshAfterSpaces()
            toast("Moved to " + Spaces.find(to).name)
        }
    }

    private fun refreshAfterSpaces() {
        updateChrome()
        if (tabsScreenShowing()) fillTabsSheet() else refreshTabsSheet()
    }

    /** The Spaces tile: go to one, move this tab, or make a new one. */
    private fun showSpaces() {
        val sheet = Panel.sheet(this)
        sheet.title("Spaces")
        Spaces.all().forEach { item ->
            val count = tabs.count { it.space == item.id }
            sheet.row(
                item.name,
                sub = count.toString() + (if (count == 1) " tab" else " tabs") + if (item.isolated) " · own sign-ins" else "",
                trailing = if (item.id == space) "✓" else null
            ) { goToSpace(item.id) }
        }
        sheet.gap()
        val tab = currentTab()
        if (tab != null && Spaces.all().size > 1) {
            sheet.row("Move this tab to…") {
                val pick = Panel.sheet(this)
                pick.title("Move this tab to")
                Spaces.all().filter { it.id != tab.space }.forEach { item ->
                    pick.row(item.name) { moveTabToSpace(tab, item.id) }
                }
                pick.show()
            }
        }
        sheet.row("New space") { askNewSpace() }
        sheet.row("Edit a space", sub = "Or hold its chip on the tabs screen") {
            val pick = Panel.sheet(this)
            pick.title("Edit")
            Spaces.all().forEach { item -> pick.row(item.name) { editSpace(item) } }
            pick.show()
        }
        sheet.show()
    }

    /** Undo for the session: the pages come back, newest first. */
    private fun reopenClosed() {
        val pages = closedTabs.toList()
        closedTabs.clear()
        // Every reopened tab arrives in one motion, not twelve.
        sheetBatching++
        try {
            pages.asReversed().take(12).forEach { url -> newTab(url, select = false) }
        } finally {
            sheetBatching--
        }
        if (pages.isEmpty()) {
            refreshTabsSheet()
            toast("Nothing to reopen: they were all empty tabs")
            return
        }
        selectTab(tabs.size - 1)
        refreshTabsSheet()
        toast("Reopened " + minOf(pages.size, 12) + " tabs")
    }

    /**
     * The page is asked what it is playing once a second, because a WebView has
     * no media callback. The tab that started playing last owns the
     * notification; when nothing is playing anywhere, it goes away.
     */
    private fun watchSound() {
        if (mediaWatchOn) return
        mediaWatchOn = true
        PlaybackService.commands = { command ->
            runOnUiThread { sendToPage(command) }
        }
        mediaTicker.postDelayed(mediaTick, 1000L)
    }

    private val mediaTick = object : Runnable {
        override fun run() {
            try {
                askEveryTab()
            } catch (e: Throwable) {
                CrashLog.record(this@MainActivity, "reading what a page is playing", e)
            }
            mediaTicker.postDelayed(this, 1000L)
        }
    }

    private fun askEveryTab() {
        val candidates = ArrayList<Tab>()
        tabs.forEach { tab ->
            if (tab.id == soundOwner || soundTabs.contains(tab.id) || tab === currentTab() || tab.hasSound()) {
                candidates.add(tab)
            }
        }
        candidates.take(6).forEach { tab ->
            try {
                tab.web.evaluateJavascript(MediaProbe.JS) { raw ->
                    val state = MediaProbe.parse(raw) ?: return@evaluateJavascript
                    onSound(tab, state)
                }
            } catch (e: Throwable) {
                // A tab that will not answer is a tab that is not playing.
            }
        }
    }

    private fun onSound(tab: Tab, state: MediaProbe.State) {
        val loud = state.playing && !state.muted
        if (loud) {
            soundTabs.add(tab.id)
            soundOwner = tab.id
            tab.sound = true
            askForNotificationPermission()
            PlaybackService.update(
                this,
                title = state.title.ifBlank { Urls.pretty(tab.address()) },
                host = Urls.host(tab.address()),
                artwork = state.artwork,
                playing = true,
                position = state.position,
                duration = state.duration
            )
            watchSound()
        } else {
            soundTabs.remove(tab.id)
            tab.sound = false
            if (soundOwner == tab.id) {
                val other = tabs.firstOrNull { it.id != tab.id && soundTabs.contains(it.id) }
                if (other != null) {
                    soundOwner = other.id
                } else {
                    soundOwner = -1
                    PlaybackService.stop(this)
                }
            }
        }
    }

    /** One command from the notification, sent into the page that owns it. */
    private fun sendToPage(command: String) {
        val owner = tabs.firstOrNull { it.id == soundOwner } ?: currentTab() ?: return
        val js = when {
            command == PlaybackService.CMD_PLAY -> MediaProbe.PLAY
            command == PlaybackService.CMD_PAUSE -> MediaProbe.PAUSE
            command == PlaybackService.CMD_BACK -> MediaProbe.seekBy(-10_000)
            command == PlaybackService.CMD_FORWARD -> MediaProbe.seekBy(30_000)
            command.startsWith("seek:") -> {
                val at = command.removePrefix("seek:").toLongOrNull() ?: return
                "(function(){var e=document.querySelectorAll('video,audio');" +
                    "for(var i=0;i<e.length;i++){try{e[i].currentTime=" + (at / 1000.0) + ";}catch(x){}} return 'ok';})()"
            }
            command == PlaybackService.CMD_STOP -> MediaProbe.STOP
            else -> return
        }
        try {
            owner.web.evaluateJavascript(js, null)
            if (command == PlaybackService.CMD_STOP) {
                soundTabs.remove(owner.id)
                owner.sound = false
                soundOwner = -1
                PlaybackService.stop(this)
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "sending a command to the page", e)
        }
    }

    /** Android 13 wants to be asked once; refusing only costs the shade controls. */
    private fun askForNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT < 33) return
        try {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) return
            if (Prefs.notificationAsked) return
            Prefs.notificationAsked = true
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 71)
        } catch (e: Throwable) {
            // The sound still stops when the tab closes.
        }
    }

    /**
     * The cards, the new-tab card and the count line, in the app's own shapes.
     *
     * The stack follows the tabs rather than being replaced by them.
     *
     * A closed card fades where it stands and the cards under it slide up to
     * close the gap; a new tab's card eases in at its place and the ones under it
     * slide down to make room. Both are alpha and translation on views that are
     * already there: no second drawing pass, no image work while anything moves,
     * so nothing here can cost a frame.
     */
    private fun fillTabsSheet(animate: Boolean = false) {
        val cards = tabsCards ?: return
        val gen = ++stackGen
        val here = spaceTabs()
        val spaceName = if (Spaces.all().size > 1) Spaces.find(space).name + "   ·   " else ""
        tabsCountLine?.text = spaceName + here.size.toString() + " open   ·   tap one to open it, pull down to spread them out"
        fillSpacesRow()
        fillTabActions()
        val look = Prefs.tabsLook
        dressTabsScreen(look)
        if (look != TabScreens.CLASSIC) {
            fillTabsLook(cards, look)
            return
        }
        val wanted = ArrayList<Pair<Int, View>>()
        tabs.forEachIndexed { index, tab ->
            if (tab.space != space) return@forEachIndexed
            val host = Urls.host(tab.address())
            val raw = tab.title.ifBlank { host.ifEmpty { "New tab" } }
            val label = Urls.displayName(raw, host).ifEmpty { "New tab" }
            val sub = Urls.prettyReadable(tab.address()).ifEmpty { "Empty tab" }
            val icon = tab.icon ?: Favicons.cached(this, host) ?: Favicons.letter(host, 48)
            val tabId = tab.id
            val card = tabCard(label, sub, host, icon, index == current, tab.pinned, tab.preview) {
                // The place is looked up when he taps, so a card that outlived
                // a change to the list still opens its own tab.
                val at = tabs.indexOfFirst { it.id == tabId }
                if (at >= 0) {
                    selectTab(at)
                    closeTabsSheet()
                }
            }
            // A card is clickable, so it consumes the touch before the list does.
            swipeToClose(card, tabId)
            // The tab's own id, so a card can be recognised as the same card
            // after the list around it has changed.
            card.tag = tab.id
            wanted.add(tab.id to card)
        }
        val fresh = newTabCard {
            newTab(null)
            closeTabsSheet()
        }
        fresh.tag = CARD_NEW_TAB
        wanted.add(CARD_NEW_TAB to fresh)

        // Animating only makes sense with the stack in front of him: a rebuild
        // behind a closed sheet would animate into nothing.
        if (!animate || !tabsOpen || tabsAnimating || cards.childCount == 0) {
            cards.removeAllViews()
            wanted.forEach { cards.addView(it.second) }
            return
        }

        // Where every card is now, before anything moves.
        val oldTop = HashMap<Int, Int>()
        for (index in 0 until cards.childCount) {
            val child = cards.getChildAt(index)
            val id = child.tag as? Int ?: continue
            oldTop[id] = child.top
        }
        val wantedIds = wanted.mapTo(HashSet()) { it.first }
        val leaving = (0 until cards.childCount)
            .map { cards.getChildAt(it) }
            .filter { (it.tag as? Int)?.let { id -> id !in wantedIds } == true }
        // A card that already slid away under his finger has nothing left to
        // fade, so it goes at once and the gap closes without waiting.
        var fading = 0
        leaving.forEach { card ->
            if (card.alpha > 0.05f) {
                fading++
                card.animate().alpha(0f).scaleX(0.96f).scaleY(0.96f).setDuration(Motion.ms(120))
                    .withEndAction {
                        fading--
                        if (fading <= 0) rebuildStack(cards, wanted, oldTop, gen)
                    }
                    .start()
            } else {
                cards.removeView(card)
            }
        }
        if (fading == 0) rebuildStack(cards, wanted, oldTop, gen)
    }

    /**
     * Puts the cards where they belong and lets each one travel there.
     *
     * The column is laid out by hand, once, so every card's new place is known
     * before anything moves; the scroll view lays it out again to the same
     * numbers on its next pass.
     */
    private fun rebuildStack(
        cards: LinearLayout,
        wanted: List<Pair<Int, View>>,
        oldTop: Map<Int, Int>,
        gen: Int
    ) {
        if (gen != stackGen) return
        try {
            cards.removeAllViews()
            wanted.forEach { cards.addView(it.second) }
            val width = cards.width
            if (width <= 0) return
            cards.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            cards.layout(0, 0, width, cards.measuredHeight)
            val newTop = HashMap<Int, Int>()
            for (index in 0 until cards.childCount) {
                val child = cards.getChildAt(index)
                val id = child.tag as? Int ?: continue
                newTop[id] = child.top
            }
            val plan = StackShift.plan(oldTop, newTop, dp(600))
            for (index in 0 until cards.childCount) {
                val child = cards.getChildAt(index)
                val id = child.tag as? Int ?: continue
                child.animate().cancel()
                child.alpha = 1f
                child.scaleX = 1f
                child.scaleY = 1f
                if (plan.arriving.contains(id)) {
                    // It comes in where it belongs: a touch smaller and lower,
                    // then it settles into the stack.
                    child.alpha = 0f
                    child.scaleX = 0.96f
                    child.scaleY = 0.96f
                    child.translationY = dp(10).toFloat()
                    child.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                        .setDuration(Motion.ms(200))
                        .setInterpolator(DecelerateInterpolator())
                        .start()
                } else {
                    val travel = plan.slide[id] ?: 0
                    child.translationY = travel.toFloat()
                    if (travel != 0) {
                        child.animate().translationY(0f)
                            .setDuration(Motion.ms(180))
                            .setInterpolator(DecelerateInterpolator())
                            .start()
                    }
                }
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "settling the tab cards", e)
        }
    }

    /**
     * The stack as it should be now, with the change animated when it is the
     * screen he is on. A closed sheet is left alone: it is rebuilt when it is
     * pulled up, so nothing is built for nobody to see.
     */
    private fun refreshTabsSheet() {
        if (sheetBatching > 0) return
        if (!tabsScreenShowing()) return
        fillTabsSheet(animate = true)
    }

    /**
     * One tab as a card: the page itself across the top, its site and title
     * underneath. The card is tall enough that the picture is a page and not a
     * sliver, and the cards are spaced so one never eats the next.
     */
    private fun tabCard(
        label: String,
        sub: String,
        host: String,
        icon: android.graphics.Bitmap?,
        isCurrent: Boolean,
        isPinned: Boolean,
        preview: android.graphics.Bitmap?,
        onOpen: () -> Unit
    ): LinearLayout {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setBackground(TabStyles.background(this, Prefs.tabStyle))
        card.clipToOutline = true
        card.setPadding(0, 0, 0, 0)
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(250)
        )
        params.bottomMargin = dp(14)
        card.layoutParams = params
        card.isClickable = true
        card.setOnClickListener {
            // The card opens into the page: it grows and fades while the tab is
            // chosen, so the change of screen has a direction.
            card.animate().scaleX(1.04f).scaleY(1.04f).alpha(0f)
                .setDuration(Motion.ms(150))
                .withEndAction { onOpen() }
                .start()
        }

        // The page, as it was when he left it. A tab he has never opened has no
        // picture, so it gets the site's letter on the accent instead of a hole.
        val shot = FrameLayout(this)
        if (preview != null) {
            val picture = ImageView(this)
            picture.scaleType = ImageView.ScaleType.CENTER_CROP
            picture.setImageBitmap(preview)
            shot.addView(picture, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            ))
        } else {
            val fallback = TextView(this)
            fallback.text = (label.firstOrNull() ?: '?').uppercaseChar().toString()
            fallback.setTextColor(getColor(R.color.accent))
            fallback.setTextSize(TypedValue.COMPLEX_UNIT_SP, 44f)
            fallback.gravity = Gravity.CENTER
            fallback.setTypeface(fallback.typeface, android.graphics.Typeface.BOLD)
            shot.addView(fallback, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            ))
        }
        card.addView(shot, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val foot = LinearLayout(this)
        foot.orientation = LinearLayout.VERTICAL
        foot.setPadding(dp(14), dp(10), dp(14), dp(12))

        val header = LinearLayout(this)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        val picture = ImageView(this)
        if (icon != null) picture.setImageBitmap(icon) else picture.setImageResource(R.drawable.ic_globe)
        header.addView(picture, LinearLayout.LayoutParams(dp(20), dp(20)))
        val site = TextView(this)
        site.text = host.ifEmpty { "Bab" }
        site.setTextColor(getColor(R.color.text_primary))
        site.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        site.maxLines = 1
        site.setPadding(dp(8), 0, dp(10), 0)
        header.addView(site)
        val title = TextView(this)
        title.text = label
        title.setTextColor(getColor(R.color.text_secondary))
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        title.maxLines = 1
        title.ellipsize = android.text.TextUtils.TruncateAt.END
        title.gravity = Gravity.END
        title.textDirection = View.TEXT_DIRECTION_FIRST_STRONG
        title.textAlignment = View.TEXT_ALIGNMENT_VIEW_END
        header.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (isPinned) {
            val pin = ImageView(this)
            pin.setImageResource(R.drawable.ic_pin)
            pin.setColorFilter(getColor(R.color.accent))
            pin.setPadding(dp(6), dp(6), dp(6), dp(6))
            header.addView(pin, LinearLayout.LayoutParams(dp(20), dp(20)))
        }
        if (isCurrent) {
            val now = TextView(this)
            now.text = "Now"
            now.setTextColor(getColor(R.color.accent))
            now.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            now.setPadding(dp(8), 0, 0, 0)
            header.addView(now)
        }
        foot.addView(header)

        val body = TextView(this)
        body.text = sub
        body.setTextColor(getColor(R.color.text_secondary))
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        body.maxLines = 1
        body.ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
        body.setPadding(0, dp(10), 0, 0)
        body.textDirection = View.TEXT_DIRECTION_FIRST_STRONG
        foot.addView(body)
        card.addView(foot)
        return card
    }

    /** The open tabs of this space in the look he chose. */
    private fun fillTabsLook(cards: LinearLayout, look: Int) {
        try {
            val infos = ArrayList<TabScreens.Info>()
            tabs.forEachIndexed { index, tab ->
                if (tab.space != space) return@forEachIndexed
                val host = Urls.host(tab.address())
                val raw = tab.title.ifBlank { host.ifEmpty { "New tab" } }
                val label = Urls.displayName(raw, host).ifEmpty { "New tab" }
                val sub = Urls.prettyReadable(tab.address()).ifEmpty { "Empty tab" }
                val icon = tab.icon ?: Favicons.cached(this, host) ?: Favicons.letter(host, 48)
                infos.add(TabScreens.Info(tab.id, label, sub, host, icon, tab.preview, index == current, tab.pinned))
            }
            val builder = TabScreens.Builder(
                this,
                open = { id ->
                    val at = tabs.indexOfFirst { it.id == id }
                    if (at >= 0) {
                        selectTab(at)
                        closeTabsSheet()
                    }
                },
                close = { id ->
                    val at = tabs.indexOfFirst { it.id == id }
                    if (at >= 0) {
                        tabs[at].web.url?.takeIf { !Tabs.isBlank(it) }?.let { closedTabs.add(it) }
                        closeTab(at)
                    }
                },
                decorate = { view, id -> swipeToClose(view, id) }
            )
            builder.build(look, infos, cards, if (look == TabScreens.LIST) tabsFilter else "")
            // Room under the last card for the bar along the bottom.
            cards.addView(View(this), LinearLayout.LayoutParams(1, dp(96)))
        } catch (e: Throwable) {
            CrashLog.record(this, "drawing the tabs screen", e)
        }
    }

    /** The screen behind the tabs, the bar along the bottom and the search, for this look. */
    private fun dressTabsScreen(look: Int) {
        val overlay = tabsOverlay ?: return
        val dark = TabScreens.dark(look)
        overlay.background = when (look) {
            TabScreens.STACK -> android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF141623.toInt(), 0xFF0B0C12.toInt())
            )
            TabScreens.GLASS -> android.graphics.drawable.GradientDrawable().apply {
                gradientType = android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT
                colors = intArrayOf(0xFF3B2A7A.toInt(), 0xFF0E0F1A.toInt())
                gradientRadius = resources.displayMetrics.widthPixels * 1.1f
                setGradientCenter(0.2f, 0.08f)
            }
            TabScreens.CLASSIC -> android.graphics.drawable.ColorDrawable(getColor(R.color.panel_solid))
            else -> android.graphics.drawable.ColorDrawable(getColor(R.color.bg_default))
        }
        if (dark) {
            tintTexts(tabsCountLine, 0xCCFFFFFF.toInt())
            tintTexts(spacesRow, Color.WHITE)
            tintTexts(tabsActions, Color.WHITE)
        } else {
            tabsCountLine?.setTextColor(getColor(R.color.text_secondary))
        }
        tabsFilterInput?.visibility = if (look == TabScreens.LIST) View.VISIBLE else View.GONE
        tabsBottomBar?.let { bar ->
            bar.visibility = if (look == TabScreens.CLASSIC) View.GONE else View.VISIBLE
            bar.background = android.graphics.drawable.GradientDrawable().apply {
                setColor(if (dark) 0x26FFFFFF else getColor(R.color.surface))
                cornerRadius = dp(28).toFloat()
                if (dark) setStroke(dp(1), 0x33FFFFFF)
            }
            bar.elevation = if (dark) 0f else dp(6).toFloat()
            for (i in 0 until bar.childCount) {
                val item = bar.getChildAt(i) as? TextView ?: continue
                if (item.tag == "plus") continue
                item.setTextColor(if (dark) Color.WHITE else getColor(R.color.text_primary))
            }
        }
    }

    private fun tintTexts(view: View?, colour: Int) {
        when (view) {
            is TextView -> view.setTextColor(colour)
            is ViewGroup -> for (i in 0 until view.childCount) tintTexts(view.getChildAt(i), colour)
        }
    }

    private fun buildTabsBottomBar(): LinearLayout {
        val bar = LinearLayout(this)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(dp(8), dp(6), dp(8), dp(6))
        fun item(text: String, onClick: () -> Unit): TextView = TextView(this).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(10), dp(18), dp(10))
            setOnClickListener { onClick() }
        }
        bar.addView(item("Close all") { askCloseAll() })
        val plus = item("+") {
            newTab(null)
            closeTabsSheet()
        }
        plus.tag = "plus"
        plus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
        plus.setTextColor(Color.WHITE)
        plus.setPadding(0, 0, 0, dp(2))
        plus.background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(getColor(R.color.accent))
        }
        plus.contentDescription = "New tab"
        bar.addView(plus, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(6); marginEnd = dp(6) })
        bar.addView(item("Done") { closeTabsSheet() })
        return bar
    }

    /** The looks the tabs screen can take, to pick from right where he sees them. */
    private fun chooseTabsLook() {
        val sheet = Panel.sheet(this).title("Tabs screen")
        TabScreens.names.forEachIndexed { index, name ->
            sheet.row(name, sub = TabScreens.descriptions[index], trailing = if (Prefs.tabsLook == index) "Used" else null) {
                Prefs.tabsLook = index
                fillTabsSheet()
                if (tabsOpen) settleCards()
            }
        }
        sheet.show()
    }

    /** The card at the bottom of the stack that starts a new tab. */
    private fun newTabCard(onOpen: () -> Unit): LinearLayout {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setBackground(TabStyles.background(this, Prefs.tabStyle))
        card.setPadding(dp(14), dp(12), dp(14), dp(18))
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        params.bottomMargin = dp(8)
        card.layoutParams = params
        card.isClickable = true
        card.setOnClickListener { onOpen() }

        val header = LinearLayout(this)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        val plus = TextView(this)
        plus.text = "+"
        plus.setTextColor(getColor(R.color.accent))
        plus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        header.addView(plus)
        val label = TextView(this)
        label.text = "New tab"
        label.setTextColor(getColor(R.color.text_primary))
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        label.setPadding(dp(10), 0, 0, 0)
        header.addView(label, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(header)

        val where = TextView(this)
        where.text = "Where to?"
        where.setTextColor(getColor(R.color.text_primary))
        where.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        where.setTypeface(where.typeface, android.graphics.Typeface.BOLD)
        where.setPadding(0, dp(18), 0, 0)
        card.addView(where)

        val engine = TextView(this)
        engine.text = when (Prefs.engine) {
            Prefs.ENGINE_DUCK -> "DuckDuckGo"
            Prefs.ENGINE_BING -> "Bing"
            else -> "Google"
        }
        engine.setTextColor(getColor(R.color.text_secondary))
        engine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        card.addView(engine)
        return card
    }

    private fun closeTabsSheet() {
        finishTabsSheet(false)
    }

    /** True while the tabs screen is up, so other code can tell where he is. */
    fun tabsScreenShowing(): Boolean = tabsOpen || tabsOverlay?.visibility == View.VISIBLE

    /**
     * One tab in the shape he chose. The title is allowed two lines in the card
     * shape and one everywhere else, always cut with an ellipsis so a long title
     * never pushes the row apart.
     */

    private fun openFind() {
        findWrap.visibility = View.VISIBLE
        findInput.requestFocus()
        findInput.setText(lastFind)
        if (lastFind.isNotEmpty()) currentTab()?.web?.findAllAsync(lastFind)
        findInput.post {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(findInput, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun closeFind() {
        findWrap.visibility = View.GONE
        currentTab()?.web?.clearMatches()
        findCount.text = ""
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(findInput.windowToken, 0)
    }

    private fun toggleAds(host: String) {
        if (Prefs.adsEnabled) {
            Prefs.adsEnabled = false
            toast("Ad blocking off")
            return
        }
        val engine = adsEngine()
        Prefs.adsEnabled = true
        blockedHere = 0
        popupsStopped = 0
        if (engine.size == 0) {
            // The lists are fetched the first time, not left to him to find.
            toast("Getting the ad lists…")
            warmShield(forceFetch = true) {
                val count = adsEngine().size
                if (count == 0) {
                    Prefs.adsEnabled = false
                    toast("Bab could not fetch the ad lists. Check the connection and try again.")
                } else {
                    toast("Ad blocking on")
                    currentTab()?.web?.reload()
                }
            }
            return
        }
        tabs.forEach { refreshShield(it) }
        toast("Ad blocking on")
        currentTab()?.web?.reload()
    }

    /** A private tab runs in its own process, so it cannot touch his sessions. */
    private fun openPrivateAt(url: String) {
        try {
            val intent = Intent(this, PrivateActivity::class.java)
            intent.putExtra("url", url)
            startActivity(intent)
        } catch (e: Throwable) {
            CrashLog.record(this, "opening a link in a private tab", e)
            toast("Bab could not open a private tab")
        }
    }

    private fun openPrivate(carryPage: Boolean = true) {
        try {
            val intent = Intent(this, PrivateActivity::class.java)
            if (carryPage) {
                currentTab()?.web?.url?.takeIf { it.startsWith("http") }?.let { intent.putExtra("url", it) }
            }
            startActivity(intent)
        } catch (e: Throwable) {
            CrashLog.record(this, "opening a private tab", e)
            toast("Bab could not open a private tab")
        }
    }

    private fun toggleDesktop(host: String) {
        if (host.isEmpty()) {
            toast("Open a page first.")
            return
        }
        val tab = currentTab() ?: return
        val on = !(db.isDesktop(host) || DesktopSite.key(host) in carriedDesktop)
        carriedDesktop.remove(DesktopSite.key(host))
        db.setDesktop(host, on)
        val url = tab.web.url ?: tab.url
        applyUserAgent(tab.web, url)
        // Drop what the other layout cached, so switching back really goes back.
        tab.web.clearCache(true)
        tab.web.reload()
        val site = DesktopSite.key(host)
        toast(if (on) "Desktop site on for $site" else "Mobile site back for $site")
        if (on && !Prefs.desktopTold) {
            Prefs.desktopTold = true
            toast("Desktop mode asks the site for its desktop layout. Some sites break in it; Bab will say so and offer Chrome.")
        }
    }

    private fun toggleReader() {
        val tab = currentTab() ?: return
        if (inReader) {
            inReader = false
            if (readerSource.isNotEmpty()) tab.web.loadUrl(readerSource)
            return
        }
        tab.web.evaluateJavascript(WebScripts.READER_JS) { result ->
            val json = unwrapJsString(result)
            if (json == null) {
                toast("Reader could not find an article on this page.")
                return@evaluateJavascript
            }
            try {
                val obj = JSONObject(json)
                val title = obj.optString("title", tab.web.title ?: "")
                val html = obj.optString("html", "")
                if (html.length < 200) {
                    toast("Reader could not find an article on this page.")
                    return@evaluateJavascript
                }
                readerSource = tab.web.url ?: ""
                inReader = true
                tab.web.loadDataWithBaseURL(
                    readerSource,
                    WebScripts.readerPage(title, html, Prefs.readerSize, ReaderLook.colours(Prefs.readerLook, Prefs.nightMode)),
                    "text/html",
                    "utf-8",
                    readerSource
                )
            } catch (e: Exception) {
                toast("Reader could not read this page.")
            }
        }
    }

    private fun unwrapJsString(result: String?): String? {
        if (result.isNullOrBlank() || result == "null") return null
        return try {
            val value = JSONTokener(result).nextValue()
            if (value is String) value else null
        } catch (e: Exception) {
            null
        }
    }

    /** Called from a page thread: hops to the interface thread, at most twice a
     *  second, and never throws back into the WebView. */
    private fun refreshChromeSoon() {
        val now = System.currentTimeMillis()
        if (now - lastChromeUpdate < 500L) return
        lastChromeUpdate = now
        runOnUiThread {
            try {
                if (currentTab() != null) updateChrome()
            } catch (e: Throwable) {
                // The interface is not worth a crash.
            }
        }
    }

    private fun adsEngine(): Ads.Engine = Ads.engine(this)

    /** True when the shield works on this site. */
    private fun shieldOn(host: String): Boolean =
        Prefs.adsEnabled && host.isNotEmpty() && !Prefs.adsOffFor(host)

    /** Two hosts are the same site when one is the other or a subdomain of it. */
    private fun sameSite(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        return a == b || a.endsWith(".$b") || b.endsWith(".$a")
    }

    /**
     * Puts this tab's page-start hiding rules in step with the shield: on or
     * off, the sites it is off for, and the lists themselves.
     */
    private fun refreshShield(tab: Tab) {
        val cosmetic = Ads.cosmeticIfLoaded()
        val off = Prefs.adsOffForSet()
        val key = Ads.revision.toString() + "|" + Prefs.adsEnabled + "|" + (cosmetic != null) + "|" +
            off.sorted().joinToString(",")
        if (tab.shieldKey == key) return
        tab.shieldKey = key
        try {
            tab.shieldScript?.remove()
            tab.shieldScript = null
            tab.youTubeAdsScript?.remove()
            tab.youTubeAdsScript = null
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
            // YouTube needs no list: its ads are taken out of the player's answers.
            if (Prefs.adsEnabled && off.none { it == YouTubeAds.HOST || it.endsWith("." + YouTubeAds.HOST) }) {
                tab.youTubeAdsScript = WebViewCompat.addDocumentStartJavaScript(
                    tab.web, YouTubeAds.SCRIPT, YouTubeAds.ORIGINS
                )
            }
            if (!Prefs.adsEnabled || cosmetic == null) return
            if (shieldScriptKey != key) {
                shieldScriptCode = cosmetic.documentStartScript(off)
                shieldScriptKey = key
            }
            val code = shieldScriptCode ?: return
            tab.shieldScript = WebViewCompat.addDocumentStartJavaScript(tab.web, code, setOf("*"))
        } catch (e: Throwable) {
            CrashLog.record(this, "adding the shield to a tab", e)
        }
    }

    /**
     * Dark pages from the very first line of the page rather than after it has
     * finished loading. Applied at the end, the page drew itself white first and
     * the dark arrived a moment later: that was the flash on every navigation.
     */
    /** The cookie boxes hidden from the first line of the page (see CookieBanners). */
    private fun refreshCookies(tab: Tab) {
        val on = Prefs.hideCookieBanners
        if (tab.cookiesOn == on) return
        tab.cookiesOn = on
        try {
            tab.cookieScript?.remove()
            tab.cookieScript = null
            if (!on) return
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
            tab.cookieScript = WebViewCompat.addDocumentStartJavaScript(tab.web, CookieBanners.JS, setOf("*"))
        } catch (e: Throwable) {
            CrashLog.record(this, "hiding cookie boxes", e)
        }
    }

    /**
     * YouTube's watch page with no comments and its videos in a grid, added at
     * the start of the page so nothing of it is ever drawn and then moved. Off
     * the moment he switches it off, and only ever on YouTube's own pages.
     */
    private fun refreshYouTubeLayout(tab: Tab) {
        val on = Prefs.youtubeLayout
        if (tab.youTubeLayoutOn == on) return
        tab.youTubeLayoutOn = on
        try {
            tab.youTubeLayoutScript?.remove()
            tab.youTubeLayoutScript = null
            if (!on) return
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
            tab.youTubeLayoutScript = WebViewCompat.addDocumentStartJavaScript(
                tab.web, YouTubeLayout.SCRIPT, YouTubeLayout.ORIGINS
            )
        } catch (e: Throwable) {
            CrashLog.record(this, "putting YouTube's layout on", e)
        }
    }

    /** YouTube's Arabic audio track picked by itself, while he has it on. */
    private fun refreshArabicAudio(tab: Tab) {
        val on = Prefs.youtubeArabicAudio
        if (tab.arabicAudioOn == on) return
        tab.arabicAudioOn = on
        try {
            tab.arabicAudioScript?.remove()
            tab.arabicAudioScript = null
            if (!on) return
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
            tab.arabicAudioScript = WebViewCompat.addDocumentStartJavaScript(
                tab.web, YouTubeAudio.SCRIPT, YouTubeAudio.ORIGINS
            )
        } catch (e: Throwable) {
            CrashLog.record(this, "putting YouTube's Arabic audio on", e)
        }
    }

    private fun refreshDark(tab: Tab) {
        val on = Prefs.nightMode
        if (tab.darkOn == on) return
        tab.darkOn = on
        try {
            tab.darkScript?.remove()
            tab.darkScript = null
            if (!on) return
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
            tab.darkScript = WebViewCompat.addDocumentStartJavaScript(tab.web, WebScripts.DARK_JS, setOf("*"))
        } catch (e: Throwable) {
            CrashLog.record(this, "putting the dark pages on at the start", e)
        }
    }

    /**
     * The desktop width from the very first line of the page.
     *
     * Put in after the page had already started, a desktop page began laying
     * itself out at phone width with a desktop name in front of it, a state no
     * laptop ever shows it, and a page that reads its own width while it boots
     * can take a path it has no layout for. The width now goes in before the
     * page's own scripts run, and the script itself survives a document that
     * has no root yet instead of throwing.
     */
    /**
     * Desktop mode, checked on the page itself once it has loaded. The width
     * goes in again here (the script only ever sets the meta, so a second run
     * changes nothing on a page that already has it), which covers an engine
     * that could not put it in at the start. What the page ended up with goes
     * into the navigation record: the width it is laid out at, the name it was
     * sent, and whether the early script was in place. That is the answer to
     * "it reloaded and stayed a phone page" without guessing.
     */
    private fun checkDesktop(tab: Tab, view: WebView, url: String?) {
        if (!desktopHere(url)) return
        try {
            val early = tab.desktopScript != null
            view.evaluateJavascript(DesktopIdentity.JS + "\n" + WebScripts.DESKTOP_JS, null)
            view.evaluateJavascript(DesktopCheck.JS) { result ->
                val line = DesktopCheck.describe(unwrapJsString(result), early,
                    UserAgents.isDesktop(view.settings.userAgentString ?: ""))
                NavLog.record(url ?: "", "desktop", line)
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "checking desktop mode on a page", e)
        }
    }

    private fun refreshDesktop(tab: Tab, url: String?) {
        val on = desktopHere(url)
        if (tab.desktopOn == on) return
        tab.desktopOn = on
        try {
            tab.desktopScript?.remove()
            tab.desktopScript = null
            if (!on) return
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
            tab.desktopScript = WebViewCompat.addDocumentStartJavaScript(
                tab.web, DesktopIdentity.JS + "\n" + WebScripts.DESKTOP_JS, setOf("*")
            )
        } catch (e: Throwable) {
            CrashLog.record(this, "putting the desktop width on at the start", e)
        }
    }

    /** The hiding rules for this one site, and the generic ones where the WebView is too old to add them early. */
    private fun hideOnPage(view: WebView, url: String?) {
        try {
            val host = Urls.host(url)
            if (!shieldOn(host)) return
            val cosmetic = Ads.cosmeticIfLoaded() ?: return
            val early = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
            val code = cosmetic.pageScript(host, withGeneric = !early) ?: return
            view.evaluateJavascript(code, null)
        } catch (e: Throwable) {
            CrashLog.record(this, "hiding ads on a page", e)
        }
    }

    /**
     * Reads the lists on a background thread, fetches them when they are
     * missing or a week old, then brings every tab in step.
     */
    private var shieldWarmed = false

    private fun warmShield(forceFetch: Boolean = false, then: (() -> Unit)? = null) {
        shieldWarmed = true
        val app = applicationContext
        Thread {
            try {
                if (forceFetch || Ads.due(app)) {
                    Ads.update(app)
                }
                Ads.engine(app)
                Ads.cosmetic(app)
            } catch (e: Throwable) {
                CrashLog.record(app, "getting the ad lists ready", e)
            }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                tabs.forEach { refreshShield(it) }
                then?.invoke()
            }
        }.start()
    }

    /** A popup or a jump the shield stopped, remembered so he can still open it. */
    private fun notePopupStopped(
        target: String,
        why: String = "Bab stopped a popup",
        tell: Boolean = true
    ) {
        popupsStopped++
        lastStoppedPopup = target
        // Said out loud as well as counted: a stopped window that says nothing
        // reads as a tap that did nothing. Once a page, though: a page that
        // opens a window on every scroll would otherwise talk over itself, and
        // the count in the shield and the record still hold every one of them.
        if (tell) toast(why)
        refreshChromeSoon()
    }

    private fun kindOf(request: WebResourceRequest): String =
        Ads.kindOf(request.requestHeaders?.get("Accept"))

    private fun blockedResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", java.io.ByteArrayInputStream(ByteArray(0)))

    private fun collectLinks(web: WebView) {
        web.evaluateJavascript(LinkSniffer.SNIFFER_JS, null)
        web.evaluateJavascript(LinkSniffer.COLLECT_JS) { result ->
            val raw = unwrapJsString(result) ?: return@evaluateJavascript
            val tab = tabOf(web) ?: return@evaluateJavascript
            try {
                val array = JSONArray(raw)
                for (index in 0 until array.length()) {
                    val url = array.optString(index, "")
                    if (LinkSniffer.isDownloadable(url)) tab.links.add(url)
                }
            } catch (e: Exception) {
                // A page with odd JSON is not worth a crash.
            }
            if (web === currentTab()?.web) updateChrome()
        }
    }

    private class Offer(
        val label: String,
        val detail: String,
        val url: String,
        val mime: String?,
        val size: Long
    )

    /**
     * Every candidate is checked against the server before he sees it. A link
     * that answers as a web page, answers with nothing, or answers too small to
     * be a real file is counted and left out instead of offered.
     */
    private fun showLinks() {
        val tab = currentTab() ?: return
        collectLinks(tab.web)
        val candidates = tab.links.toList().take(24)
        if (candidates.isEmpty()) {
            toast("No links on this page yet.")
            return
        }
        toast("Checking ${candidates.size} links")
        val agent = tab.web.settings.userAgentString
        val cookies = SpaceProfiles.cookies(Spaces.find(tab.space).profile).getCookie(tab.web.url ?: "")
        Thread {
            val offers = ArrayList<Offer>()
            var rejected = 0
            candidates.forEach { url ->
                if (LinkSniffer.isStream(url)) {
                    val qualities = LinkSniffer.qualities(url, agent, cookies)
                    if (qualities.isEmpty()) {
                        rejected++
                    } else {
                        qualities.forEach { quality ->
                            // What lands on his phone is the joined video, so it
                            // is offered and saved as one: a .ts for an HLS
                            // stream, and .mp4 when the muxer joins a separate
                            // sound track.
                            val name = Urls.withEnding(
                                Urls.fileNameFrom(quality.url, null, null),
                                "ts"
                            )
                            offers.add(
                                Offer(
                                    name,
                                    "Stream  ·  " + quality.label,
                                    quality.url,
                                    "video/mp2t",
                                    0
                                )
                            )
                        }
                    }
                } else {
                    val probe = LinkSniffer.probe(url, agent, cookies)
                    val mime = probe.mime ?: LinkSniffer.mimeFor(url)
                    if (!LinkSniffer.confirmed(probe, mime)) {
                        rejected++
                    } else {
                        offers.add(
                            Offer(
                                Urls.fileNameFrom(url, null, mime),
                                LinkSniffer.kind(url) + "   ·   " + sizeLabel(probe.size),
                                url,
                                mime,
                                probe.size
                            )
                        )
                    }
                }
            }
            runOnUiThread {
                if (offers.isEmpty()) {
                    toast("Nothing on this page can be downloaded.")
                    return@runOnUiThread
                }
                val sheet = Panel.sheet(this).title("On this page")
                if (offers.size > 1) {
                    // An episode run in one action instead of one per link.
                    sheet.row(
                        "Download all " + offers.size,
                        sub = "Every confirmed link on this page, at once"
                    ) {
                        var queued = 0
                        offers.forEach { offer ->
                            try {
                                DownloadService.enqueue(
                                    this, offer.url,
                                    Urls.fileNameFrom(offer.url, null, offer.mime),
                                    offer.mime, offer.size, agent = agent
                                )
                                queued++
                            } catch (e: Throwable) {
                                CrashLog.record(this, "queueing a page's links", e)
                            }
                        }
                        toast("Added " + queued + " to the list")
                    }
                }
                offers.take(20).forEach { offer ->
                    sheet.row(offer.label, sub = offer.detail) {
                        askDownload(
                            offer.url, agent, null, offer.mime, offer.size,
                            startedByTap = true, explicit = true
                        )
                    }
                }
                if (rejected > 0) {
                    sheet.row(
                        "$rejected link" + (if (rejected == 1) "" else "s") + " left out",
                        sub = "They did not confirm as a file"
                    ) {}
                }
                sheet.row("Check again") { showLinks() }
                sheet.show()
            }
        }.start()
    }

    private fun enterPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            } catch (e: Exception) {
                toast("This phone could not start picture in picture.")
            }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        bottomColumn.visibility = if (isInPictureInPictureMode) View.GONE else View.VISIBLE
        mini?.setHidden(isInPictureInPictureMode)
        findWrap.visibility = View.GONE
    }

    /**
     * Whether he has touched this page at all. A download after a touch on the
     * page is his; one that arrives on a page he has never touched is the
     * page's own doing. Being generous here is the safe direction: a card he
     * did not need is a nuisance, a tap that does nothing is a broken app.
     */
    private fun touchedThisPage(): Boolean = lastTouchAt > 0L

    private fun askDownload(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mime: String?,
        length: Long,
        startedByTap: Boolean = false,
        explicit: Boolean = false
    ) {
        // A YouTube address is not fetched, it is read: the player answers a
        // plain request with no address for the sound, so the page's own
        // browser reads the video and the sound is queued from what it names.
        if (YouTube.isVideo(url)) {
            YouTubeAsk.offer(this, url)
            return
        }
        // A user script he tapped is something to install, not a file to keep.
        // "Download link" from the link menu still saves it as a file.
        if (!explicit && startedByTap && Extensions.looksLikeScript(url)) {
            ExtensionPrompt.offerFromUrl(this, url, userAgent) { onExtensionsChanged() }
            return
        }
        if (mime != null && mime.contains("text/html")) {
            toast("That link is a page, not a file.")
            return
        }
        val name = Urls.fileNameFrom(url, contentDisposition, mime)
        // A PDF is read here, in Bab, unless he picked "Download link" or turned this off.
        if (!explicit && Prefs.pdfInBab && PdfReader.isPdf(name, mime)) {
            openPdfReader(url, userAgent, name)
            return
        }
        if (Urls.isPlaylist(mime, url)) {
            val sheet = Panel.sheet(this)
            sheet.title("Stream")
            sheet.row("Save $name", sub = "Bab joins the parts into one file") {
                DownloadService.enqueue(
                    this, url, name, mime, 0,
                    referer = pageReferer(url),
                    agent = userAgent ?: mobileUa,
                    cookie = pageCookie(url),
                    pageAgent = pageAgentNow()
                )
                toast("Added to downloads")
            }
            sheet.row("Copy the stream link") { copy(url) }
            sheet.show()
            return
        }
        // The same file still in the list, unfinished: asking again here is how
        // one episode ends up five times in Downloads, each copy refused.
        val pending = SavedFile.unfinishedFor(db.jobs(), url, name)
        if (pending.isNotEmpty()) {
            if (!startedByTap && !explicit) return
            sameFilePending(url, userAgent, mime, name, pending)
            return
        }
        // A file that can run code is always asked about, with the warning on
        // the card, even when he turned the usual question off or picked the
        // link from a menu himself. Everything else keeps the old rules.
        val safety = DownloadSafety.check(name, url, mime)
        // He picked this from a menu of his own: no question, no skipping.
        if (explicit && safety == null) {
            startDownload(url, userAgent, mime, name)
            return
        }
        // A file he already has is not a question. A page that starts a download
        // by itself is not one either. And he can turn the question off.
        val already = SavedFile.finishedFor(db.jobs(), url) != null || Prefs.finishedBefore(url)
        if (!explicit) {
            when (DownloadAsk.decide(already, Prefs.askBeforeDownload, startedByTap)) {
                DownloadAsk.Choice.SKIP -> return
                DownloadAsk.Choice.START -> {
                    if (safety == null) {
                        startDownload(url, userAgent, mime, name)
                        return
                    }
                }
                DownloadAsk.Choice.ASK -> Unit
            }
        }
        // The same name already finished, even from another link, is a
        // duplicate worth saying out loud on the card.
        val sameName = db.jobs().any {
            it.status == Jobs.DONE && it.name.trim().lowercase() == name.trim().lowercase()
        }
        showPrompt(
            DownloadPrompt.ask(
                this,
                name = Urls.displayName(name, Urls.host(url)),
                subtitle = if (already) "You already have this one. Download it again?" else "Download this file?",
                size = sizeLabel(length),
                warning = safety?.let { DownloadSafety.warning(it) },
                onCopy = { copy(url) },
                editableName = name,
                category = Folders.folder(name, mime, url),
                duplicate = if (already || sameName) {
                    "You already have this file. Downloading again saves a second copy."
                } else null,
                onChoices = { choices ->
                    startDownload(
                        url, userAgent, mime,
                        choices.name.ifBlank { name },
                        choices.category, choices.wifiOnly, choices.scheduleAt
                    )
                }
            ) { startDownload(url, userAgent, mime, name) }
        )
    }

    /** The PDF link opens in Bab's reader, fetched with the page's own cookies and name. */
    private fun openPdfReader(url: String, userAgent: String?, name: String) {
        try {
            val intent = Intent(this, PdfActivity::class.java)
            intent.putExtra(PdfActivity.EXTRA_URL, url)
            intent.putExtra(PdfActivity.EXTRA_NAME, name)
            intent.putExtra(PdfActivity.EXTRA_AGENT, userAgent ?: mobileUa)
            intent.putExtra(PdfActivity.EXTRA_COOKIE, pageCookie(url))
            intent.putExtra(PdfActivity.EXTRA_REFERER, pageReferer(url))
            intent.putExtra(PdfActivity.EXTRA_PAGE_AGENT, pageAgentNow())
            // A link may only be named by Bab itself, so the reader is told who
            // is asking before it fetches anything.
            intent.putExtra(PdfActivity.EXTRA_FROM_BAB, true)
            startActivity(intent)
        } catch (e: Throwable) {
            CrashLog.record(this, "opening the PDF reader", e)
            startDownload(url, userAgent, "application/pdf", name)
        }
    }

    /** This file is in Downloads already and not finished: he says what to do with it. */
    private fun sameFilePending(url: String, userAgent: String?, mime: String?, name: String, pending: List<Job>) {
        try {
            val sheet = Panel.sheet(this)
            sheet.title("Already in your downloads")
            val copies = if (pending.size == 1) "the unfinished copy" else "the ${pending.size} unfinished copies"
            sheet.row("Start fresh", sub = "Removes $copies and downloads it again with this link") {
                pending.forEach { job ->
                    DownloadService.cancel(this, job.id)
                    db.deleteJob(job.id)
                }
                startDownload(url, userAgent, mime, name)
            }
            sheet.row("Show downloads", sub = "Nothing new is added") {
                startActivity(Intent(this, DownloadsActivity::class.java))
            }
            sheet.row("Add another copy", sub = "Keeps $copies as they are") {
                startDownload(url, userAgent, mime, name)
            }
            sheet.show()
        } catch (e: Throwable) {
            CrashLog.record(this, "asking about a file already in Downloads", e)
            startDownload(url, userAgent, mime, name)
        }
    }

    /** One prompt at a time, and it forgets itself when it goes. */
    private fun showPrompt(dialog: Dialog?) {
        if (dialog == null) {
            // Nothing on screen and nothing in the list is the worst outcome:
            // say it out loud and keep it in the crash card.
            toast("Bab could not ask about this file")
            CrashLog.record(
                this,
                "showing the download card",
                IllegalStateException("The download card could not be shown")
            )
            return
        }
        prompt?.dismiss()
        prompt = dialog
        dialog.setOnDismissListener {
            if (prompt === dialog) prompt = null
        }
    }

    /**
     * A page that loaded and drew nothing is said out loud, once per site, and
     * only after it has had time to draw: a page that fills itself in after a
     * second is a slow page, not a blank one.
     */
    private fun checkBlankPage(view: WebView, url: String?) {
        if (url.isNullOrBlank() || !url.startsWith("http")) return
        val tab = tabOf(view) ?: return
        if (tab.showingError) return
        if (view !== currentTab()?.web) return
        val host = Urls.host(url)
        if (host.isEmpty() || blankTold.contains(host)) return
        view.postDelayed({
            try {
                if (view.url == url && !tab.showingError) measureBlankPage(view, url, tab, host)
            } catch (e: Throwable) {
                // A page that cannot be measured is a page Bab says nothing about.
            }
        }, 3000)
    }

    /** Asks the page what it is made of, and says so when the answer is nothing. */
    private fun measureBlankPage(view: WebView, url: String, tab: Tab, host: String) {
        view.evaluateJavascript(BlankPage.MEASURE_JS) { result ->
            try {
                val clean = unwrapJsString(result) ?: return@evaluateJavascript
                val parts = clean.split("|")
                if (parts.size != 4) return@evaluateJavascript
                val scripts = parts[0].trim().toIntOrNull() ?: return@evaluateJavascript
                val text = parts[1].trim().toIntOrNull() ?: return@evaluateJavascript
                val media = parts[2].trim().toIntOrNull() ?: return@evaluateJavascript
                val elements = parts[3].trim().toIntOrNull() ?: return@evaluateJavascript
                if (!BlankPage.looksBlank(scripts, text, media, elements)) return@evaluateJavascript
                if (view.url != url || view !== currentTab()?.web) return@evaluateJavascript
                if (tab.showingError) return@evaluateJavascript
                // A card on top of a question he is already being asked is
                // noise; the next page gets its own turn.
                if (prompt != null) return@evaluateJavascript
                blankTold.add(host)
                showBlankCard(url)
            } catch (e: Throwable) {
                // A page that cannot be measured is a page Bab says nothing about.
            }
        }
    }

    /** The card itself: what happened, and the two things worth doing about it. */
    private fun showBlankCard(url: String) {
        try {
            blankCard?.dismiss()
            val sheet = Panel.sheet(this)
            sheet.title("This page shows nothing")
            sheet.row(
                "It loaded, but the site drew nothing.",
                sub = "Some sites refuse to run inside an app's own browser."
            ) {}
            sheet.action("Open it in Chrome") {
                blankCard = null
                sheet.dismiss()
                openInBrowser(url)
            }
            sheet.action("Try again") {
                blankCard = null
                sheet.dismiss()
                currentTab()?.web?.reload()
            }
            val siteHost = Urls.host(url)
            if (siteHost.isNotEmpty() && db.isDesktop(siteHost)) {
                // The mode itself is the likeliest reason a page drew nothing,
                // so the way out of it belongs here, not in a settings hunt.
                sheet.action("Turn desktop mode off for this site and reload") {
                    blankCard = null
                    sheet.dismiss()
                    db.setDesktop(siteHost, false)
                    val web = currentTab()?.web
                    if (web != null) {
                        applyUserAgent(web, url)
                        web.clearCache(true)
                        web.reload()
                    }
                }
            }
            sheet.action("Not now") {
                blankCard = null
                sheet.dismiss()
            }
            blankCard = sheet
            sheet.show()
        } catch (e: Throwable) {
            CrashLog.record(this, "saying a page drew nothing", e)
        }
    }

    /** A card about the page he has left has nothing left to say. */
    private fun dismissBlankCard() {
        val open = blankCard ?: return
        blankCard = null
        try {
            open.dismiss()
        } catch (e: Throwable) {
            // Already gone.
        }
    }

    /** Nothing left asking about a page he has already moved on from. */
    private fun dismissPrompt() {
        val open = prompt ?: return
        prompt = null
        try {
            open.dismiss()
        } catch (e: Throwable) {
            // Already gone.
        }
    }

    /** The page he is on, as the server needs to see it for the file to be served. */
    private fun pageReferer(url: String): String? {
        val page = currentTab()?.web?.url ?: return null
        if (page.isEmpty() || page == "about:blank" || page == url) return null
        return page
    }

    /** The name the page in front of him is really loaded with. */
    private fun pageAgentNow(): String? = try {
        currentTab()?.web?.settings?.userAgentString
    } catch (e: Throwable) {
        null
    }

    private fun pageCookie(url: String): String? = try {
        val manager = SpaceProfiles.cookies(currentTab()?.let { Spaces.find(it.space).profile })
        val page = currentTab()?.web?.url
        val parts = ArrayList<String>()
        if (!page.isNullOrBlank()) manager.getCookie(page)?.let { parts.add(it) }
        manager.getCookie(url)?.let { parts.add(it) }
        val all = parts.joinToString("; ").split("; ")
            .filter { it.isNotBlank() }
            .distinctBy { it.substringBefore('=') }
        if (all.isEmpty()) null else all.joinToString("; ")
    } catch (e: Throwable) {
        null
    }

    private fun startDownload(
        url: String,
        userAgent: String?,
        mime: String?,
        name: String,
        category: String? = null,
        wifiOnly: Boolean = false,
        scheduleAt: Long = 0L
    ) {
        // The status-bar row is worth asking for once, at the first download.
        askForNotificationPermission()
        val problem = try {
            DownloadService.enqueue(
                this, url, name, mime, 0,
                referer = pageReferer(url),
                agent = userAgent ?: mobileUa,
                cookie = pageCookie(url),
                pageAgent = pageAgentNow(),
                category = category,
                wifiOnly = wifiOnly,
                scheduleAt = scheduleAt
            )
        } catch (e: Throwable) {
            CrashLog.record(this, "starting a download", e)
            e.message ?: e.javaClass.simpleName
        }
        if (problem == null) {
            toast(if (scheduleAt > System.currentTimeMillis()) "Set to start later - $name" else "Saving $name - the list is in the three dots, Downloads")
        } else {
            toast(problem)
        }
    }

    private fun sizeLabel(bytes: Long): String {
        if (bytes <= 0) return "Size unknown"
        val kb = bytes / 1024.0
        return if (kb < 1024) {
            String.format(java.util.Locale.US, "%.0f KB", kb)
        } else {
            String.format(java.util.Locale.US, "%.1f MB", kb / 1024.0)
        }
    }

    /**
     * The route between the password script in a page and the saved logins.
     *
     * It is a message channel, not a Java object on the page: every message
     * comes with the origin and the frame that sent it, checked on the main
     * thread. Only the top page of an https site that is the very site the tab
     * is on gets an answer, so an advert or any other frame inside a page can
     * never read the login saved for the page around it, and nothing is ever
     * filled into a page that travels unencrypted.
     */
    /**
     * Pull to reload, only from the page itself. A touch that starts inside a
     * list or drawer that is scrolled down (Google's account menu, a chat, a
     * frame) is that list's to scroll back up; reaching its top in the same
     * pull used to reload the whole page. The page says so on touchstart, in
     * every frame; the message carries nothing but that one fact.
     */
    private fun wirePull(web: WebView) {
        try {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
            WebViewCompat.addWebMessageListener(web, "BabPull", setOf("*")) { view, message, _, _, _ ->
                if (message.data == "1") (view as? BabWebView)?.innerScrolled = true
            }
            WebViewCompat.addDocumentStartJavaScript(web, WebScripts.PULL_GUARD_JS, setOf("*"))
        } catch (e: Throwable) {
            CrashLog.record(this, "wiring the pull guard", e)
        }
    }

    private fun wirePasswords(web: WebView) {
        try {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
            WebViewCompat.addWebMessageListener(web, "BabPass", setOf("*")) { view, message, origin, isMainFrame, reply ->
                try {
                    if (!isMainFrame) return@addWebMessageListener
                    if (!"https".equals(origin.scheme, ignoreCase = true)) return@addWebMessageListener
                    val pageUrl = view.url ?: return@addWebMessageListener
                    val host = Urls.host(pageUrl)
                    if (host.isEmpty() || !pageUrl.startsWith("https://")) return@addWebMessageListener
                    if (!Passwords.matches(host, origin.host)) return@addWebMessageListener
                    val data = JSONObject(message.data ?: return@addWebMessageListener)
                    when (data.optString("t")) {
                        "creds" -> {
                            val entry = Passwords.find(this@MainActivity, host) ?: return@addWebMessageListener
                            reply.postMessage(
                                JSONObject()
                                    .put("user", entry.user)
                                    .put("password", entry.password)
                                    .toString()
                            )
                        }
                        "offer" -> {
                            val password = data.optString("password")
                            if (password.isEmpty()) return@addWebMessageListener
                            askToSavePassword(host, data.optString("user"), password)
                        }
                    }
                } catch (e: Throwable) {
                    CrashLog.record(this@MainActivity, "answering the password script", e)
                }
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "wiring the password channel", e)
        }
    }

    private fun mixedContentMode(): Int =
        if (Prefs.mixedContentAll) WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        else WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE

    /**
     * Puts this tab's start-of-page extensions in step with the list. The
     * WebView runs them before any script of the page's own, on every page
     * the tab opens from now on.
     */
    private fun refreshStartScript(tab: Tab) {
        val revision = Extensions.revision
        if (tab.extensionsRevision == revision) return
        tab.extensionsRevision = revision
        try {
            tab.startScript?.remove()
            tab.startScript = null
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
            val code = Extensions.documentStartScript(Extensions.list(this)) ?: return
            tab.startScript = WebViewCompat.addDocumentStartJavaScript(tab.web, code, setOf("*"))
        } catch (e: Throwable) {
            CrashLog.record(this, "adding the extensions to a tab", e)
        }
    }

    /** Runs the extensions that belong on this page at this moment. */
    private fun runExtensions(view: WebView, url: String?, atStart: Boolean) {
        try {
            // Where the WebView can add them before the page itself, the start
            // ones are already in; the old way is only for older WebViews.
            if (atStart && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
            val code = Extensions.scriptFor(Extensions.list(this), url, atStart) ?: return
            view.evaluateJavascript(code, null)
        } catch (e: Throwable) {
            CrashLog.record(this, "running the extensions", e)
        }
    }

    /** The extensions that run on the page in front of him, each with its switch. */
    private fun showPageExtensions() {
        val tab = currentTab()
        val url = tab?.web?.url
        val all = Extensions.list(this)
        val here = all.filter { Extensions.runsOn(it.meta, url) }
        val sheet = Panel.sheet(this)
        sheet.title("Extensions")
        if (all.isEmpty()) {
            sheet.row("None installed", sub = "Add one from a link, a file or the ready-made ones") {
                startActivity(Intent(this, ExtensionsActivity::class.java))
            }
        } else if (here.isEmpty()) {
            sheet.row("None for this page", sub = all.size.toString() + " installed for other sites") {}
        } else {
            here.forEach { ext ->
                sheet.row(
                    ext.meta.name,
                    sub = if (ext.enabled) "On here" else "Off",
                    trailing = if (ext.enabled) "On" else "Off"
                ) {
                    Extensions.setEnabled(this, ext.id, !ext.enabled)
                    tabs.forEach { refreshStartScript(it) }
                    tab?.web?.reload()
                    toast(ext.meta.name + if (ext.enabled) " off" else " on")
                }
            }
        }
        sheet.row("Manage extensions", sub = "Add, update, edit or remove") {
            startActivity(Intent(this, ExtensionsActivity::class.java))
        }
        sheet.show()
    }

    /** The save prompt, on the app's own panel, with the site named. */
    private fun askToSavePassword(host: String, user: String, password: String) {
        val known = Passwords.find(this, host)
        if (known != null && known.password == password && known.user == user) return
        val sheet = Panel.sheet(this)
        sheet.header(
            "Save this login?",
            Passwords.site(host) + "\n" + (if (user.isBlank()) Lang.t("Password only") else user),
            iconRes = R.drawable.ic_key
        )
        sheet.buttons("Not now", "Save") {
            val saved = Passwords.save(this, host, user, password)
            toast(if (saved) "Saved for " + Passwords.site(host) else "Bab could not save it")
        }
        sheet.show()
    }

    /** What the script inside a page calls when a link is held down. */
    private inner class LinkBridge {
        private var lastAt = 0L

        @JavascriptInterface
        fun longPress(url: String?, text: String?) {
            if (url.isNullOrBlank()) return
            val now = System.currentTimeMillis()
            if (now - lastAt < 700) return
            lastAt = now
            runOnUiThread {
                try {
                    showLinkMenuFor(url, text?.trim()?.take(120)?.ifBlank { null })
                } catch (e: Throwable) {
                    CrashLog.record(this@MainActivity, "opening the link menu", e)
                }
            }
        }
    }

    /**
     * A file a page built in JavaScript, carried out a piece at a time.
     *
     * Nothing outside a page can read its blob, so the page reads it and hands
     * the bytes here. They are written to a file Bab owns on the bridge thread,
     * then saved where every other download lands, and the row in the download
     * list says what happened - including when the file was too big to take.
     */
    private inner class BlobBridge {
        @JavascriptInterface
        fun link(url: String?, name: String?) {
            if (url.isNullOrBlank()) return
            runOnUiThread { startBlob(url, name ?: "") }
        }

        @JavascriptInterface
        fun begin(id: String?, size: Long, type: String?) {
            val take = synchronized(blobs) { blobs[id ?: return] } ?: return
            take.size = size
            take.type = type
            if (!BlobSaver.fits(size)) take.tooBig = true
        }

        @JavascriptInterface
        fun chunk(id: String?, data: String?, count: Int) {
            val take = synchronized(blobs) { blobs[id ?: return] } ?: return
            if (take.tooBig) return
            try {
                val bytes = android.util.Base64.decode(data ?: "", android.util.Base64.NO_WRAP)
                take.out.write(bytes)
                take.done += bytes.size
            } catch (e: Throwable) {
                take.broken = true
            }
        }

        @JavascriptInterface
        fun finish(id: String?) {
            land(id)
        }

        @JavascriptInterface
        fun tooBig(id: String?) {
            val take = synchronized(blobs) { blobs[id ?: return] } ?: return
            take.tooBig = true
            land(id)
        }

        @JavascriptInterface
        fun failed(id: String?, why: String?) {
            val take = synchronized(blobs) { blobs[id ?: return] } ?: return
            take.error = why
            land(id)
        }
    }

    /** One file on its way out of a page. */
    private class BlobTake(val page: String, val name: String, val file: File, val out: java.io.OutputStream) {
        var size: Long = 0
        var done: Long = 0
        var type: String? = null
        var tooBig = false
        var broken = false
        var error: String? = null
    }

    private val blobs = java.util.HashMap<String, BlobTake>()
    private var blobSeq = 0

    /** Asks the page to read its own blob and hand it over. */
    private fun startBlob(url: String, name: String) {
        val tab = currentTab() ?: return
        val id = "b" + (++blobSeq)
        val file = File(cacheDir, "blob-" + id + ".part")
        val take = try {
            BlobTake(tab.web.url ?: url, name, file, file.outputStream())
        } catch (e: Throwable) {
            toast("Bab could not take that file")
            return
        }
        synchronized(blobs) { blobs[id] = take }
        toast("Taking the file from the page…")
        val script = BlobSaver.GRAB_JS + "\n" +
            "window.__babBlobGrab && window.__babBlobGrab('" + id + "','" + jsQuote(url) + "'," +
            BlobSaver.MAX_BYTES + ");"
        try {
            tab.web.evaluateJavascript(script, null)
        } catch (e: Throwable) {
            CrashLog.record(this, "taking a file from the page", e)
        }
    }

    /** A string safe to sit inside a single-quoted JavaScript string. */
    private fun jsQuote(text: String): String =
        text.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "").replace("\r", "")

    /**
     * The file is complete (or it is not): it is saved, the row in the download
     * list is written, and he is told. Runs on the bridge thread, so nothing
     * here touches the screen directly.
     */
    private fun land(id: String?) {
        val take = synchronized(blobs) { blobs.remove(id) } ?: return
        try {
            take.out.close()
        } catch (e: Throwable) {
            // A file that will not close cannot be saved either; the row says so.
        }
        if (take.tooBig) {
            take.file.delete()
            recordBlob(take, null, BlobSaver.tooBigNote(take.size))
            return
        }
        if (take.broken || take.done <= 0) {
            take.file.delete()
            recordBlob(take, null, take.error ?: "The page could not hand the file over")
            return
        }
        val name = BlobSaver.name(take.name, take.type)
        val saved = try {
            PublicStorage.save(this, take.file, name, take.type)
        } catch (e: Throwable) {
            CrashLog.record(this, "saving a file taken from a page", e)
            null
        }
        recordBlob(take, saved, if (saved == null) "Bab could not save it" else null)
    }

    private fun recordBlob(take: BlobTake, target: String?, error: String?) {
        val name = BlobSaver.name(take.name, take.type)
        try {
            val db = Db.get(this)
            val jobId = db.addJob(take.page, Urls.diskName(name, take.page, take.type), take.type, take.done)
            if (target != null) {
                db.setJobTarget(jobId, target)
                db.setJobProgress(jobId, take.done, take.done)
                db.setJobStatus(jobId, Jobs.DONE, null)
            } else {
                db.setJobStatus(jobId, Jobs.FAILED, error)
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "recording a file taken from a page", e)
        }
        runOnUiThread {
            if (target != null) toast("Saved " + name) else toast(error ?: "Bab could not take that file")
        }
    }

    private inner class BrowserClient : WebViewClient() {

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            return try {
                val url = request.url.toString()
                if (!Prefs.googleInside && GoogleSignIn.isSignIn(url)) {
                    // Google refuses sign-in inside an embedded view. It happens
                    // in a real browser, and he comes back to the page he was on.
                    NavLog.record(url, "left Bab", "Google sign-in")
                    showSignInNotice(url)
                    openInBrowser(url)
                    return true
                }
                if (errorPageAction(view, url)) return true
                if (url.startsWith("blob:")) {
                    // A file the page built: only the page can read it, so it is
                    // taken from there rather than navigated to.
                    NavLog.record(url, "taken", "a file the page built")
                    startBlob(url, "")
                    return true
                }
                if (request.isForMainFrame && stopAdJump(view, url)) return true
                if (request.isForMainFrame && Extensions.looksLikeScript(url)) {
                    NavLog.record(url, "stopped", "an extension prompt")
                    ExtensionPrompt.offerFromUrl(this@MainActivity, url, view.settings.userAgentString) {
                        onExtensionsChanged()
                    }
                    return true
                }
                if (FileNav.looksLikeFile(url)) {
                    // An address that names a file is not a page: asking is the
                    // whole job, and letting it navigate is what did nothing.
                    NavLog.record(url, "download", "an address that names a file")
                    askDownload(
                        url, view.settings.userAgentString, null, null, -1,
                        startedByTap = true
                    )
                    return true
                }
                // A link into another site must leave with that site's own
                // identity, not the one the page we are leaving was using. The
                // name cannot be changed in place here: the engine reloads a
                // page that is loading when its name changes, so the link was
                // dropped and the page he left came back, every time he tapped
                // (a desktop Google result into a phone site). The link is
                // taken over and loaded fresh under the right name instead.
                if (request.isForMainFrame && Prefs.httpsFirst && url.startsWith("http://")) {
                    val tab = tabOf(view)
                    val host = HttpsFirst.hostOf(url)
                    if (tab != null && tab.upgradedHost == host &&
                        System.currentTimeMillis() - tab.upgradedAt < 15_000L
                    ) {
                        // The site sent the https try straight back to http: it
                        // has no https of its own, and is opened as it is.
                        Prefs.addHttpOnly(host)
                        tab.upgradedFrom = null
                        NavLog.record(url, "allowed", "the site sends https back to http")
                    } else if (tab != null) {
                        val secure = HttpsFirst.upgrade(url, Prefs.httpOnlyHosts)
                        if (secure != null) {
                            tab.upgradedFrom = url
                            tab.upgradedHost = host
                            tab.upgradedAt = System.currentTimeMillis()
                            NavLog.record(url, "allowed", "tried over https first")
                            view.post {
                                try {
                                    applyUserAgent(view, secure)
                                    view.loadUrl(secure, AgentSwitch.headersFrom(view.url))
                                } catch (e: Throwable) {
                                    CrashLog.record(this@MainActivity, "trying https first", e)
                                }
                            }
                            return true
                        }
                    }
                }
                if (request.isForMainFrame && !request.isRedirect) carryDesktop(view.url, url)
                if (AgentSwitch.needsFreshLoad(
                        request.isForMainFrame, view.settings.userAgentString, agentFor(url)
                    )
                ) {
                    if (handleUrl(url)) {
                        NavLog.record(url, "left Bab", "another app")
                        return true
                    }
                    NavLog.record(url, "allowed", "a page, loaded under its own name")
                    val from = view.url
                    view.post {
                        try {
                            applyUserAgent(view, url)
                            view.loadUrl(url, AgentSwitch.headersFrom(from))
                        } catch (e: Throwable) {
                            CrashLog.record(this@MainActivity, "loading a link under its own name", e)
                        }
                    }
                    return true
                }
                if (request.isForMainFrame) applyUserAgent(view, url)
                val sent = handleUrl(url)
                if (request.isForMainFrame) {
                    NavLog.record(url, if (sent) "left Bab" else "allowed", if (sent) "another app" else "a page")
                }
                sent
            } catch (e: Throwable) {
                // Never let a page callback take the app down.
                false
            }
        }

        @Deprecated("Kept for older WebViews")
        override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
            return try {
                if (!Prefs.googleInside && GoogleSignIn.isSignIn(url)) {
                    showSignInNotice(url)
                    openInBrowser(url)
                    return true
                }
                if (errorPageAction(view, url)) return true
                if (Extensions.looksLikeScript(url)) {
                    ExtensionPrompt.offerFromUrl(this@MainActivity, url, view.settings.userAgentString) {
                        onExtensionsChanged()
                    }
                    return true
                }
                if (FileNav.looksLikeFile(url)) {
                    askDownload(url, view.settings.userAgentString, null, null, -1, startedByTap = true)
                    return true
                }
                applyUserAgent(view, url)
                handleUrl(url)
            } catch (e: Throwable) {
                false
            }
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
            // A new page starts the count again: the number in the shield sheet
            // is what was stopped on the page he is looking at, nothing older.
            blockedHere = 0
            popupToldHere = false
            if (view === currentTab()?.web) dismissBlankCard()
            pageHost = Urls.host(url)
            pageBackground(view, url)
            // A site he gave its own text size opens at it; every other at the usual one.
            val zoom = SiteText.zoomFor(Urls.host(url))
            if (view.settings.textZoom != zoom) view.settings.textZoom = zoom
            if (url != null && !restoringTabs && !Prefs.googleInside && GoogleSignIn.isSignIn(url)) {
                // A redirect, a meta refresh or a script can land here without a
                // navigation Bab ever sees as a link. Google will not serve this
                // page to an embedded view, so the tab is taken off it and he is
                // left where he was, with the browser open beside him.
                GoogleSignIn.note(url, true, "a redirect landed on it")
                NavLog.record(url, "left Bab", "Google sign-in")
                view.stopLoading()
                showSignInNotice(url)
                openInBrowser(url)
                try {
                    if (view.canGoBack()) view.goBack()
                } catch (e: Throwable) {
                    // Nothing to go back to; the notice stands.
                }
                return
            }
            if (!url.isNullOrBlank()) Prefs.pageAgent = view.settings.userAgentString ?: ""
            // A new page starts with no touch of his on it. The card is not
            // dismissed here: a load in another tab is not him moving on, and
            // taking the card away the moment it appeared looked like nothing
            // happening at all.
            lastTouchAt = 0L
            super.onPageStarted(view, url, favicon)
            try {
                val tab = tabOf(view) ?: return
                if (tab.showingError) {
                    tab.showingError = false
                } else {
                    tab.failedUrl = null
                }
                tab.url = url ?: tab.url
                tab.links.clear()
                applyUserAgent(view, url)
                view.evaluateJavascript(LinkSniffer.SNIFFER_JS, null)
                view.evaluateJavascript(WebScripts.LONGPRESS_JS, null)
                view.evaluateJavascript(WebScripts.PASSWORDS_JS, null)
                runExtensions(view, url, atStart = true)
                hideOnPage(view, url)
                if (view === currentTab()?.web) {
                    progress.progress = 0
                    progress.visibility = View.VISIBLE
                    showPill()
                    updateChrome()
                }
            } catch (e: Throwable) {
                // A page that starts badly is not worth the app.
            }
        }

        override fun onPageFinished(view: WebView, url: String?) {
            super.onPageFinished(view, url)
            try {
            val tab = tabOf(view) ?: return
            tab.url = url ?: tab.url
            if (url != null && url.startsWith("https://") && HttpsFirst.hostOf(url) == tab.upgradedHost) {
                tab.upgradedFrom = null
            }
            if (url != null && url != "about:blank") db.addHistory(url, view.title ?: "")
            if (view === currentTab()?.web) {
                progress.visibility = View.GONE
                showPill()
                updateChrome()
            }
            // A file the page builds itself can only be read from inside the
            // page, so the reader for it is put there as soon as a page settles.
            view.evaluateJavascript(BlobSaver.GRAB_JS, null)
            if (Prefs.nightMode) {
                view.evaluateJavascript(WebScripts.DARK_JS, null)
            }
            view.evaluateJavascript(WebScripts.LONGPRESS_JS, null)
            view.evaluateJavascript(WebScripts.PASSWORDS_JS, null)
            runExtensions(view, url, atStart = false)
            hideOnPage(view, url)
            collectLinks(view)
            checkDesktop(tab, view, url)
            if (view === currentTab()?.web) checkBottomBarSoon()
            if (tab.icon == null) {
                val siteHost = Urls.host(url)
                if (siteHost.isNotEmpty()) {
                    val known = Favicons.cached(this@MainActivity, siteHost)
                    if (known != null) {
                        tab.icon = known
                        if (view === currentTab()?.web) updateChrome()
                    } else {
                        Thread {
                            val fetched = Favicons.fetch(applicationContext, siteHost)
                            if (fetched != null) {
                                tab.icon = fetched
                                runOnUiThread { if (view === currentTab()?.web) updateChrome() }
                            }
                        }.start()
                    }
                }
            }
                checkBlankPage(view, url)
            } catch (e: Throwable) {
                // Nothing on a finished page may crash the browser.
            }
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            // This runs on a network thread. It must not touch a view, ask a
            // WebView anything, or refresh the interface: doing that here is
            // what took the app down when a page loaded.
            try {
                val url = request.url.toString()
                val host = pageHost
                val kind = kindOf(request)
                if (Prefs.adsEnabled && !request.isForMainFrame && host.isNotEmpty()) {
                    val engine = adsEngine()
                    // A site's own family is left alone: a page that loses a
                    // script from its own subdomain is a page that stops working,
                    // and that is not what a shield is for.
                    if (sameSite(host, Urls.host(url))) return null
                    if (engine.size > 0 && !Prefs.adsOffFor(host) &&
                        !Playback.isPlayback(url, kind) &&
                        engine.blocks(url, host, kind)
                    ) {
                        blockedHere++
                        Ads.noteBlocked(host)
                        Playback.note(url, kind, true)
                        refreshChromeSoon()
                        return blockedResponse()
                    }
                }
                // Whatever the shield decides, the player's own traffic is
                // remembered so a video that will not start has a reason to read.
                Playback.note(url, kind, false)
                if (!request.isForMainFrame && !Prefs.googleInside && GoogleSignIn.isSignIn(url) &&
                    GoogleSignIn.framesAllowed()
                ) {
                    GoogleSignIn.note(url, true, "embedded in the page")
                    runOnUiThread {
                        showSignInNotice(url)
                        openInBrowser(url)
                    }
                    return WebResourceResponse(
                        "text/html", "utf-8", 200, "OK", emptyMap(),
                        java.io.ByteArrayInputStream(
                            ("<html><body style='font:16px sans-serif;padding:24px'>" +
                                "Google sign-in opens in your browser.</body></html>").toByteArray()
                        )
                    )
                }
                if (LinkSniffer.isDownloadable(url)) {
                    val tab = tabOf(view)
                    if (tab != null && tab.links.add(url)) refreshChromeSoon()
                }
                // Nothing is fetched here on his behalf. A page used to be asked
                // for a second time before the WebView was allowed to ask, so a
                // release asset that redirects and answers with a disposition
                // could be caught. It cost far more than it gave: the request
                // stood between his tap and the page for up to thirty-five
                // seconds, and on a host that answers once (a free forum, a
                // one-time link, anything counting requests) the second request
                // was refused, so the site never opened at all.
                //
                // The response still says it is a file when the WebView asks for
                // it, and that is what the tab's download listener is for: it
                // fires for exactly those answers, with the disposition and the
                // type, and the download question follows.
            } catch (e: Throwable) {
                // Sniffing must never get in the way of a page loading.
            }
            return null
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            try {
            if (request.isForMainFrame && fallBackToHttp(view, request.url.toString())) return
            if (request.isForMainFrame) {
                progress.visibility = View.GONE
                val failed = request.url.toString()
                val tab = tabOf(view)
                tab?.failedUrl = failed
                tab?.showingError = true
                tab?.url = failed
                view.loadDataWithBaseURL(
                    null,
                    ErrorPage.html(failed, error.description?.toString()),
                    "text/html", "utf-8", failed
                )
                if (view === currentTab()?.web) updateChrome()
            }
            } catch (e: Throwable) {
                // ignore
            }
        }

        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            handler.cancel()
            // A site whose https was only being tried has a broken certificate:
            // it is opened over http, as he asked for it, instead of refused.
            try {
                if (fallBackToHttp(view, error.url ?: "")) return
            } catch (e: Throwable) {
                // The refusal below stands.
            }
            toast("The certificate for this site is not valid, so Bab did not open it.")
        }

        override fun onRenderProcessGone(
            view: WebView,
            detail: android.webkit.RenderProcessGoneDetail?
        ): Boolean {
            // The engine behind this tab died. The tab itself lives: a fresh
            // WebView takes its place and the page he was on loads again,
            // instead of Android taking the whole app down with the page.
            val tab = tabOf(view)
            val address = tab?.address() ?: view.url
            WebEngine.rendererGone(view, detail)
            if (tab == null) return true
            tab.startScript = null
            tab.shieldScript = null
            tab.youTubeAdsScript = null
            tab.darkScript = null
            tab.desktopScript = null
            tab.cookieScript = null
            tab.shieldKey = null
            tab.asleep = false
            tab.sleepState = null
            buildWeb(tab)
            val index = tabs.indexOf(tab)
            if (index >= 0 && index == current) selectTab(index)
            if (!address.isNullOrBlank() && address != "about:blank") {
                applyUserAgent(tab.web, address)
                tab.web.loadUrl(address)
            }
            if (index == current) {
                toast("The page crashed, so Bab loaded it again.")
            }
            return true
        }
    }

    private inner class BrowserChrome : WebChromeClient() {

        /**
         * A popup is answered rather than dropped. A real link he tapped opens in
         * a tab; anything else is a window the page wanted and he did not, so it
         * is recorded and left unseen.
         */
        override fun onCreateWindow(
            view: WebView,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message
        ): Boolean {
            try {
                val probe = WebView(this@MainActivity)
                probe.settings.javaScriptEnabled = false
                probe.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        seen: WebView,
                        request: WebResourceRequest
                    ): Boolean {
                        val target = request.url.toString()
                        Playback.popup(target, isUserGesture)
                        if (target.startsWith("http")) {
                            // The touch decides, not the WebView's gesture flag.
                            // A desktop page opens its result on the way down,
                            // before the finger lifts, and a page that opens its
                            // window a moment after the touch loses the flag
                            // altogether. A window inside the tap window is his
                            // either way; a window with no touch behind it is
                            // the page's own and the guard still decides.
                            val opener = tabOf(view)
                            val his = opener != null &&
                                Popups.isHis(System.currentTimeMillis() - opener.tapAt)
                            if (his) {
                                NavLog.record(target, "opened", "a window he tapped")
                                carryDesktop(view.url, target)
                                newTab(target)
                            } else if (isUserGesture && !popupIsAd(view, target)) {
                                NavLog.record(target, "opened", "a window the page asked for")
                                carryDesktop(view.url, target)
                                newTab(target)
                            } else {
                                NavLog.record(target, "stopped", popupWhy(view, target))
                                val tell = !popupToldHere
                                popupToldHere = true
                                notePopupStopped(
                                    target,
                                    if (isUserGesture) "Bab stopped a popup"
                                    else "Bab stopped a popup the page opened by itself",
                                    tell
                                )
                            }
                        }
                        seen.destroy()
                        return true
                    }
                }
                val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                transport.webView = probe
                resultMsg.sendToTarget()
                return true
            } catch (e: Throwable) {
                CrashLog.record(this@MainActivity, "answering a popup", e)
                return false
            }
        }

        override fun onConsoleMessage(message: android.webkit.ConsoleMessage): Boolean {
            Playback.console(message.message())
            return false
        }

        override fun onProgressChanged(view: WebView, newProgress: Int) {
            if (view === currentTab()?.web) {
                progress.progress = newProgress
                progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
            }
        }

        override fun onReceivedIcon(view: WebView, icon: android.graphics.Bitmap?) {
            try {
                val tab = tabOf(view) ?: return
                if (icon == null) return
                tab.icon = icon
                Favicons.remember(this@MainActivity, Urls.host(view.url), icon)
                if (view === currentTab()?.web) updateChrome()
            } catch (e: Throwable) {
                // An icon is not worth a crash.
            }
        }

        override fun onReceivedTitle(view: WebView, title: String?) {
            val tab = tabOf(view) ?: return
            tab.title = title ?: ""
            if (view === currentTab()?.web) updateChrome()
        }

        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            if (fullscreenView != null) {
                callback.onCustomViewHidden()
                return
            }
            fullscreenView = view
            fullscreenContainer.addView(
                view,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            )
            fullscreenContainer.visibility = View.VISIBLE
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        override fun onHideCustomView() {
            fullscreenView?.let { fullscreenContainer.removeView(it) }
            fullscreenView = null
            fullscreenContainer.visibility = View.GONE
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        /** A page asking for the camera or the microphone: ask Android, then answer it. */
        override fun onPermissionRequest(request: PermissionRequest) {
            try {
                val wanted = ArrayList<String>()
                val site = Urls.host(request.origin?.toString())
                // What he blocked for this site in Settings is refused without a question.
                val asked = request.resources?.filter { resource ->
                    when (resource) {
                        PermissionRequest.RESOURCE_VIDEO_CAPTURE -> !SitePerms.isBlocked(site, SitePerms.CAMERA)
                        PermissionRequest.RESOURCE_AUDIO_CAPTURE -> !SitePerms.isBlocked(site, SitePerms.MIC)
                        else -> true
                    }
                }.orEmpty()
                asked.forEach { resource ->
                    when (resource) {
                        PermissionRequest.RESOURCE_VIDEO_CAPTURE -> wanted.add(android.Manifest.permission.CAMERA)
                        PermissionRequest.RESOURCE_AUDIO_CAPTURE -> wanted.add(android.Manifest.permission.RECORD_AUDIO)
                    }
                }
                if (wanted.isEmpty()) {
                    request.deny()
                    return
                }
                askFor(wanted) { allowed ->
                    try {
                        if (allowed) {
                            request.grant(asked.toTypedArray())
                            asked.forEach { resource ->
                                when (resource) {
                                    PermissionRequest.RESOURCE_VIDEO_CAPTURE -> SitePerms.noteAllowed(site, SitePerms.CAMERA)
                                    PermissionRequest.RESOURCE_AUDIO_CAPTURE -> SitePerms.noteAllowed(site, SitePerms.MIC)
                                }
                            }
                        } else {
                            request.deny()
                        }
                    } catch (e: Throwable) {
                        CrashLog.record(this@MainActivity, "answering a page's permission request", e)
                    }
                }
            } catch (e: Throwable) {
                CrashLog.record(this@MainActivity, "reading a page's permission request", e)
                try {
                    request.deny()
                } catch (ignored: Throwable) {
                    // Nothing left to answer.
                }
            }
        }

        /** A page asking where he is: ask Android, then answer it. */
        override fun onGeolocationPermissionsShowPrompt(
            origin: String,
            callback: GeolocationPermissions.Callback
        ) {
            val site = Urls.host(origin)
            if (SitePerms.isBlocked(site, SitePerms.LOCATION)) {
                callback.invoke(origin, false, false)
                return
            }
            val wanted = arrayListOf(
                android.Manifest.permission.ACCESS_FINE_LOCATION,
                android.Manifest.permission.ACCESS_COARSE_LOCATION
            )
            askFor(wanted) { allowed ->
                try {
                    if (allowed) SitePerms.noteAllowed(site, SitePerms.LOCATION)
                    // Remembered only while he lets it be: a site blocked later
                    // must not keep a yes the engine held on to.
                    callback.invoke(origin, allowed, false)
                } catch (e: Throwable) {
                    CrashLog.record(this@MainActivity, "answering a page's location request", e)
                }
            }
        }

        /** A page's file input, including several files and the camera. */
        override fun onShowFileChooser(
            view: WebView,
            callback: ValueCallback<Array<Uri>>,
            params: FileChooserParams
        ): Boolean {
            try {
                fileCallback?.onReceiveValue(null)
                fileCallback = callback
                cameraUri = null
                if (params.isCaptureEnabled) {
                    val sheet = Panel.sheet(this@MainActivity).title("Send a file")
                    sheet.rowIcon("Take a photo", null, R.drawable.ic_globe) { startCamera() }
                    sheet.rowIcon("Choose a file", null, R.drawable.ic_folder) { startFilePicker(params) }
                    sheet.show()
                    return true
                }
                return startFilePicker(params)
            } catch (e: Throwable) {
                CrashLog.record(this@MainActivity, "opening the file chooser for a page", e)
                fileCallback = null
                return false
            }
        }
    }

    private fun handleUrl(url: String): Boolean {
        val scheme = try {
            Uri.parse(url).scheme?.lowercase() ?: ""
        } catch (e: Exception) {
            ""
        }
        if (scheme == "http" || scheme == "https" || scheme == "about" || scheme == "data") return false
        return try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            true
        } catch (e: Exception) {
            true
        }
    }

    private fun showLinkMenu(web: WebView): Boolean {
        val message = Message.obtain()
        web.requestFocusNodeHref(message)
        val url = message.data?.getString("url")
        if (url.isNullOrEmpty()) return false
        showLinkMenuFor(url, message.data?.getString("title"))
        return true
    }

    /** The link menu, whether it came from a long press or from a tap. */
    private fun showLinkMenuFor(url: String, text: String?) {
        val sheet = Panel.sheet(this)
        val host = Urls.host(url)
        val icon = Favicons.cached(this, host) ?: Favicons.letter(host, 48)
        sheet.header(Urls.pretty(url).take(60), host, icon)
        val tiles = arrayListOf(
            Panel.Tile("New tab", R.drawable.ic_open_tab, "Open in a new tab") {
                carryDesktop(currentTab()?.web?.url, url)
                newTab(url)
            }
        )
        if (url.startsWith("http")) {
            tiles.add(Panel.Tile("Preview", R.drawable.ic_peek, "Look without leaving this page") { peek(url) })
        }
        tiles.add(Panel.Tile("Copy", R.drawable.ic_copy, "Copy link address") { copy(LinkCleaner.forSharing(url)) })
        tiles.add(Panel.Tile("Share", R.drawable.ic_share, "Share link") { share(url) })
        sheet.tiles(tiles)
        sheet.rowIcon("Open in this tab", null, R.drawable.ic_forward) { load(url) }
        sheet.rowIcon("Download link", null, R.drawable.ic_download) {
            askDownload(
                url, currentTab()?.web?.settings?.userAgentString, null, null, -1,
                startedByTap = true, explicit = true
            )
        }
        if (!text.isNullOrBlank()) {
            sheet.rowIcon("Copy link text", null, R.drawable.ic_text) { copy(text) }
        }
        sheet.rowIcon("Open in another app", null, R.drawable.ic_external) { openExternal(url) }
        sheet.show()
    }

    /** The link in a card over the page: see LinkPeek. */
    private fun peek(url: String) {
        carryDesktop(currentTab()?.web?.url, url)
        try {
            LinkPeek(
                this,
                agentFor(url),
                { request, host -> peekBlocks(request, host) },
                onOpen = { newTab(it) },
                onPrivate = { openPrivateAt(it) },
                onShare = { share(it) }
            ).show(url)
        } catch (e: Throwable) {
            CrashLog.record(this, "previewing a link", e)
            newTab(url)
        }
    }

    /** The same shield the tabs have, for the preview card. Runs on a network thread. */
    private fun peekBlocks(request: WebResourceRequest, host: String): Boolean {
        if (!Prefs.adsEnabled || host.isEmpty()) return false
        val url = request.url.toString()
        if (sameSite(host, Urls.host(url))) return false
        val engine = adsEngine()
        return engine.size > 0 && !Prefs.adsOffFor(host) && engine.blocks(url, host, kindOf(request))
    }

    private fun clipboard(): String {
        val manager = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        return manager.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString() ?: ""
    }

    private fun copy(text: String) {
        val manager = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        manager.setPrimaryClip(ClipData.newPlainText("Bab", text))
        toast("Copied")
    }

    private fun share(url: String) {
        val intent = Intent(Intent.ACTION_SEND)
        intent.type = "text/plain"
        intent.putExtra(Intent.EXTRA_TEXT, LinkCleaner.forSharing(url))
        startActivity(Intent.createChooser(intent, "Share"))
    }

    private fun openExternal(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            toast("No app on this phone can open that.")
        }
    }

    private fun openLibrary(mode: String) {
        val intent = if (mode == LibraryActivity.MODE_BOOKMARKS) {
            // The page he is on goes along, for "Bookmark this page" in a folder.
            val tab = currentTab()
            Intent(this, BookmarksActivity::class.java)
                .putExtra(BookmarksActivity.EXTRA_PAGE_URL, tab?.let { it.web.url ?: it.url }.orEmpty())
                .putExtra(BookmarksActivity.EXTRA_PAGE_TITLE, tab?.title.orEmpty())
        } else {
            Intent(this, LibraryActivity::class.java).putExtra("mode", mode)
        }
        libraryResult.launch(intent)
    }

    private fun toast(text: String) {
        Toast.makeText(this, Lang.t(text), Toast.LENGTH_SHORT).show()
    }

    /**
     * Where an address goes when Bab is handed it from outside a page: an intent
     * from another app, the share sheet, or a paste in the address bar. A file
     * is asked about or started; anything else opens as a page.
     */
    private fun openHanded(url: String) {
        try {
            when (FileNav.route(url)) {
                FileNav.Route.DOWNLOAD -> askDownload(
                    url,
                    currentTab()?.web?.settings?.userAgentString,
                    null,
                    null,
                    -1,
                    startedByTap = true
                )
                FileNav.Route.PAGE -> {
                    // Google sign-in handed back to Bab from outside goes to the
                    // browser again instead of being refused here.
                    if (!Prefs.googleInside && GoogleSignIn.isSignIn(url)) {
                        GoogleSignIn.note(url, true, "handed to Bab from outside")
                        lastHandoffAt = 0L
                        showSignInNotice(url)
                        openInBrowser(url)
                        return
                    }
                    val tab = currentTab()
                    if (tab != null && (tab.address().isNullOrEmpty() || tab.address() == "about:blank")) {
                        tab.web.loadUrl(url)
                    } else {
                        newTab(url)
                    }
                }
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "opening an address handed to Bab", e)
            toast("Bab could not open that")
        }
    }

    private fun handleIntent(intent: Intent?) {
        // A link shared from another app: the first address in what came with it.
        if (intent?.action == Intent.ACTION_SEND) {
            val shared = SharedLink.from(intent.getStringExtra(Intent.EXTRA_TEXT))
            if (shared != null) {
                openHanded(shared)
            } else {
                toast("There was no link in what was shared")
            }
            return
        }
        val data = intent?.data ?: return
        val scheme = data.scheme?.lowercase() ?: return
        if (scheme != "http" && scheme != "https") return
        openHanded(data.toString())
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /**
     * Back in Bab with a file link copied: offered once, when he turned it on.
     * The clipboard is only readable while Bab has the focus, so this is where.
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || !Prefs.clipboardLinks) return
        try {
            val clip = getSystemService(android.content.ClipboardManager::class.java)
                ?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
            val link = ClipOffer.pick(clip, Prefs.clipboardOffered) ?: return
            Prefs.clipboardOffered = link
            val name = Urls.fileNameFrom(link, null, null)
            val sheet = Panel.sheet(this)
            sheet.header("Download the copied link?", name + "\n" + Urls.pretty(link), iconRes = R.drawable.ic_download)
            sheet.rowIcon("Open it", null, R.drawable.ic_globe) { load(link) }
            sheet.buttons("Not now", "Download") { startDownload(link, null, null, name) }
            sheet.show()
        } catch (e: Throwable) {
            CrashLog.record(this, "offering a copied link", e)
        }
    }

    override fun onResume() {
        SpeedLimit.browsing = true
        super.onResume()
        if (!ringWatching) {
            ringWatching = true
            linkBadge.post(ringTick)
        }
        backdrop.refresh()
        // The sign-in switch changes the name Bab sends, and it is read again
        // here so the switch works the moment he comes back from Settings
        // instead of at the next launch.
        if (uaForGoogleInside != Prefs.googleInside) rebuildUserAgents()
        // Lists that came due while Bab sat in the background are fetched on
        // the way back, not only at the next cold start.
        if (shieldWarmed && Prefs.adsEnabled) {
            val app = applicationContext
            Thread {
                try {
                    if (Ads.due(app)) runOnUiThread { if (!isFinishing) warmShield() }
                } catch (e: Throwable) {
                    CrashLog.record(app, "checking the ad lists", e)
                }
            }.start()
        }
        // The bar's own choices may have changed in Settings.
        try {
            if (::pill.isInitialized) updateChrome()
        } catch (e: Throwable) {
            CrashLog.record(this, "refreshing the bar", e)
        }
        // Settings and the extension list are their own screens; whatever
        // changed there reaches the open tabs here.
        val mode = mixedContentMode()
        tabs.forEach { tab ->
            if (tab.web.settings.mixedContentMode != mode) tab.web.settings.mixedContentMode = mode
            // The page text size is chosen in Settings now, and holds for open tabs too.
            val zoom = SiteText.zoomFor(Urls.host(tab.address()))
            if (tab.web.settings.textZoom != zoom) tab.web.settings.textZoom = zoom
            refreshStartScript(tab)
            refreshShield(tab)
            refreshDark(tab)
            refreshYouTubeLayout(tab)
            refreshArabicAudio(tab)
            refreshCookies(tab)
        }
        if (currentTab() != null) updateChrome()
        introIfDue()
        webContainer.removeCallbacks(sleepTick)
        webContainer.postDelayed(sleepTick, 60_000L)
        if (!updateAsked && Updater.due(Prefs.updateCheckedAt, System.currentTimeMillis())) {
            updateAsked = true
            Updater.check(this, quiet = true) { found -> if (found != null && !isFinishing) Updater.offer(this, found) }
        }
    }

    /** Asked once a launch at most, and only when the last check is half a day old. */
    private var updateAsked = false

    /**
     * True when a window with no touch behind it is the page's own.
     *
     * The touch is tested by the caller, so this only ever sees a window that
     * came with no touch on the page at all. The lists name its site, or, with
     * the popup guard on, it goes to another site: the "tap anywhere" popups of
     * streaming sites are what this exists for.
     */
    private fun popupIsAd(view: WebView, target: String): Boolean {
        val tab = tabOf(view) ?: return false
        val host = Urls.host(tab.web.url ?: tab.url)
        if (!shieldOn(host)) return false
        val targetHost = Urls.host(target)
        if (sameSite(host, targetHost)) return false
        if (adsEngine().blocksPopup(target, host)) return true
        // No touch behind it: the guard is the only thing left that can stop it.
        return Prefs.popupGuard
    }

    /** Why a window was stopped: the lists named its site, or no touch was behind it. */
    private fun popupWhy(view: WebView, target: String): String {
        val tab = tabOf(view)
        val host = Urls.host(tab?.web?.url ?: tab?.url)
        return if (adsEngine().blocksPopup(target, host)) "a window on the lists"
        else "a window with no tap behind it"
    }

    /** Stops the whole tab being sent to an advertising site. */
    private fun stopAdJump(view: WebView, url: String): Boolean {
        val host = Urls.host(view.url)
        if (!shieldOn(host)) return false
        // A link he tapped is his navigation, however far it jumps: the guard is
        // for the jumps a page makes by itself, which is what "tap anywhere" ads
        // are. Swallowing a tapped link is how a search result stopped opening.
        val tab = tabOf(view)
        if (tab != null && AdJump.isHis(tab.tapOnLink, System.currentTimeMillis() - tab.tapAt)) return false
        val target = Urls.host(url)
        if (sameSite(host, target)) return false
        if (!adsEngine().blocksPopup(url, host)) return false
        NavLog.record(url, "stopped", "an ad jump")
        notePopupStopped(url, "Bab stopped a jump to an ad site")
        return true
    }

    /**
     * The two buttons on the error page. Only the page Bab drew for this tab's
     * own failure can use them, so no site can clear another one's data.
     */
    private fun errorPageAction(view: WebView, url: String): Boolean {
        val action = ErrorPage.actionOf(url) ?: return false
        val tab = tabOf(view) ?: return true
        val failed = tab.failedUrl ?: return true
        when (action) {
            ErrorPage.Action.RETRY -> view.loadUrl(failed)
            ErrorPage.Action.FRESH -> {
                // What this site keeps on the phone - its offline copy (service
                // worker), storage and the cache - goes; cookies and logins of
                // other sites stay.
                try {
                    val storage = android.webkit.WebStorage.getInstance()
                    ErrorPage.originsFor(failed).forEach { storage.deleteOrigin(it) }
                    view.clearCache(true)
                } catch (e: Throwable) {
                    CrashLog.record(this, "clearing a site's data", e)
                }
                toast("Cleared " + Urls.host(failed) + " - trying again")
                // The clearing finishes in the background; a moment is enough.
                view.postDelayed({ view.loadUrl(failed) }, 600)
            }
        }
        return true
    }

    /** An extension was added or changed from inside the browser. */
    private fun onExtensionsChanged() {
        tabs.forEach { refreshStartScript(it) }
        currentTab()?.web?.reload()
    }

    override fun onPause() {
        SpeedLimit.browsing = false
        super.onPause()
        ringWatching = false
        linkBadge.removeCallbacks(ringTick)
        webContainer.removeCallbacks(sleepTick)
        dismissPrompt()
        Prefs.lastTabs = tabs.joinToString("\n") { it.web.url ?: it.url }.trim()
        val here = currentTab()
        Prefs.lastTabsSeen = TabAutoClose.format(tabs.map {
            if (it === here) System.currentTimeMillis() else it.lastSeen
        })
        Spaces.lastTabs = Spaces.formatTabs(tabs.map { it.space to (it.web.url ?: it.url) })
        // The running total is written down here rather than on every stopped
        // request: a preference write per ad would be a write per ad.
        Prefs.adsBlockedTotal = Ads.blockedSoFar()
        AdStats.flush()
        CookieManager.getInstance().flush()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList("tabs", ArrayList(tabs.map { it.web.url ?: it.url }))
        outState.putString("tab_spaces", Spaces.formatTabs(tabs.map { it.space to (it.web.url ?: it.url) }))
    }

    override fun onStop() {
        super.onStop()
        dismissPrompt()
    }

    private var tourRunning = false

    /** "What's new" after an update, or the gesture guide when it is due. */
    private fun introIfDue() {
        if (tourRunning) return
        if (WhatsNew.due()) {
            // The list has its own way into the guide, so the guide waits for it.
            Prefs.tourSeen = GestureTour.VERSION
            webContainer.postDelayed({
                if (!isFinishing) WhatsNew.show(this) { startTour() }
            }, 700)
        } else if (Prefs.tourSeen < GestureTour.VERSION) {
            webContainer.postDelayed({ if (!isFinishing) startTour() }, 600)
        }
    }

    private fun startTour() {
        if (tourRunning) return
        tourRunning = true
        Prefs.tourSeen = GestureTour.VERSION
        closeAddress()
        if (tabsScreenShowing()) closeTabsSheet()
        val steps = listOf(
            GestureTour.Step(null, "The bar at the bottom", "Everything in Bab is a tap, a hold or a swipe on this bar. Here is what each part does."),
            GestureTour.Step(pillTitle, "The site's name", "Tap: type an address or search.\nHold: all your tabs.\nSwipe left or right: the next or previous tab."),
            GestureTour.Step(findViewById(R.id.searchButton), "The magnifier", "Tap: search.\nHold: the panel with every tool: Spaces, Add to Home, Save offline, Screenshot, Listen and more."),
            GestureTour.Step(tabCount, "Your tabs", "Tap, or pull it up: the tabs screen. Spaces are along its top; hold one to rename or remove it."),
            GestureTour.Step(findViewById(R.id.newTabButton), "New tab", "Tap: a new tab in this space.\nHold: a private tab."),
            GestureTour.Step(backButton, "Back", "Tap: back.\nHold: forward."),
            GestureTour.Step(linkBadge, "Downloads", "Tap: the download list.\nHold: the videos and files on this page."),
            GestureTour.Step(null, "That's it", "Settings › About plays this guide again whenever you want.")
        )
        try {
            GestureTour.show(this, findViewById(R.id.root), steps) { tourRunning = false }
        } catch (e: Throwable) {
            tourRunning = false
            CrashLog.record(this, "showing the gesture guide", e)
        }
    }

    /** Cookies, site storage, cache and history, minus the sites he keeps. */
    private fun clearOnExitNow() {
        try {
            val keep = ExitClean.keepList(Prefs.clearOnExitKeep)
            ExitClean.clearCookies(CookieManager.getInstance(), keep) {}
            ExitClean.clearStorage(android.webkit.WebStorage.getInstance(), keep)
            // Spaces with their own sign-ins are cleared the same way.
            if (SpaceProfiles.supported()) {
                Spaces.all().mapNotNull { it.profile }.forEach { name ->
                    try {
                        val profile = androidx.webkit.ProfileStore.getInstance().getOrCreateProfile(name)
                        ExitClean.clearCookies(profile.cookieManager, keep) {}
                        ExitClean.clearStorage(profile.webStorage, keep)
                    } catch (e: Throwable) {
                        // One space that will not clear must not stop the rest.
                    }
                }
            }
            db.clearHistory()
            tabs.firstOrNull()?.web?.clearCache(true) ?: WebView(this).apply {
                clearCache(true)
                destroy()
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "clearing on close", e)
        }
    }

    override fun onDestroy() {
        // Leaving with Back is a close: what he asked to be cleared goes now.
        if (isFinishing && Prefs.clearOnExit && !isChangingConfigurations) {
            clearOnExitNow()
        }
        if (isFinishing) PageTools.shutdown()
        super.onDestroy()
        dismissPrompt()
        Night.unwatch(nightWatcher)
        tabs.forEach { it.web.destroy() }
        tabs.clear()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Back from the tabs screen closes that screen and nothing else: he came
        // from a page, so back takes him to it.
        if (tabsOpen || tabsOverlay?.visibility == View.VISIBLE) {
            closeTabsSheet()
            return
        }
        if (fullscreenView != null) {
            (currentTab()?.web?.webChromeClient as? BrowserChrome)?.onHideCustomView()
            return
        }
        if (addressWrap.visibility == View.VISIBLE) {
            closeAddress()
            return
        }
        if (findWrap.visibility == View.VISIBLE) {
            closeFind()
            return
        }
        val tab = currentTab()
        if (tab != null && tab.web.canGoBack()) {
            goBack()
            return
        }
        if (spaceTabs().size > 1) {
            if (currentTab()?.pinned == true) {
                toast("This tab is pinned. Unpin it in the panel to close it.")
                return
            }
            closeTab(current)
            return
        }
        super.onBackPressed()
    }
}
