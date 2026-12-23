package com.islamws.bab

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import java.io.File

class SettingsActivity : AppCompatActivity() {

    private lateinit var db: Db
    private lateinit var container: LinearLayout

    private val pickFolder =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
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
                build()
                toast("Downloads go to the folder you picked")
            }
        }

    private val pickBackup =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) importBackup(uri)
        }

    private val pickPicture =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) savePicture(uri)
        }

    private val palette = listOf(
        "Black" to 0xFF000000.toInt(),
        "Charcoal" to 0xFF121212.toInt(),
        "Midnight" to 0xFF1A1030.toInt(),
        "Navy" to 0xFF0D1B2A.toInt(),
        "Forest" to 0xFF0B2E2A.toInt(),
        "Olive" to 0xFF1B2A10.toInt(),
        "Coffee" to 0xFF2E1A0B.toInt(),
        "Wine" to 0xFF3A0D1E.toInt(),
        "Slate" to 0xFF263238.toInt(),
        "Indigo" to 0xFF311B92.toInt(),
        "Ocean" to 0xFF0D47A1.toInt(),
        "Emerald" to 0xFF004D40.toInt(),
        "Magenta" to 0xFF880E4F.toInt(),
        "Rust" to 0xFFBF360C.toInt()
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        db = Db.get(this)
        setContentView(R.layout.activity_settings)
        container = findViewById(R.id.settingsList)
        findViewById<ImageView>(R.id.back)?.setOnClickListener { finish() }
        findViewById<TextView>(R.id.screenTitle)?.let { Grouped.bigTitle(this, it) }
        findViewById<BackdropView>(R.id.backdrop)?.refresh()
        Night.applyBars(this)
        build()
        when (intent?.getStringExtra("open")) {
            "passwords" -> showPasswords()
            "lists" -> showLists()
            "update" -> updateLists()
            "extensions" -> startActivity(Intent(this, ExtensionsActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        build()
    }

    /** The card the rows being built now go into. */
    private var card: Grouped.Card? = null

    private fun build() {
        container.removeAllViews()
        card = null
        findViewById<BackdropView>(R.id.backdrop)?.refresh()
        val crash = CrashLog.report(this)

        section("Browsing")
        switchRow("Night mode", "Dark pages; off keeps a site's own colours", Prefs.nightMode) { on ->
            Night.set(on)
        }
        row("Search engine", engineName(Prefs.engine)) { chooseEngine() }
        switchRow("Search suggestions", "Suggestions from the search engine as you type", Prefs.searchSuggestions) { on ->
            Prefs.searchSuggestions = on
        }
        row(
            "Home page",
            if (Prefs.homeUrl.isBlank()) "New tab" else Urls.pretty(Prefs.homeUrl)
        ) { editHome() }
        switchRow("Desktop site everywhere", "Off by default; you can set it per site", Prefs.desktopDefault) { on ->
            Prefs.desktopDefault = on
        }
        switchRow("Pull down to reload", "At the top of a page, pull it down to reload it", Prefs.pullToRefresh) { on ->
            Prefs.pullToRefresh = on
        }
        switchRow("Open PDFs in Bab", "Off saves a PDF link to Downloads instead", Prefs.pdfInBab) { on ->
            Prefs.pdfInBab = on
        }
        switchRow("Sleep unused tabs", "A tab left alone for 30 minutes lets its page go and wakes where it was", Prefs.sleepTabs) { on ->
            Prefs.sleepTabs = on
        }
        switchRow("Try https first", "An http:// link opens securely when the site can", Prefs.httpsFirst) { on ->
            Prefs.httpsFirst = on
            if (!on) Prefs.clearHttpOnly()
        }
        switchRow("Hide cookie boxes", "The \"we use cookies\" pop-ups of the common consent tools", Prefs.hideCookieBanners) { on ->
            Prefs.hideCookieBanners = on
        }
        row("Check for updates", "You have Bab 1.0." + BuildConfig.VERSION_CODE) {
            Updater.check(this, quiet = false) { found ->
                if (found != null) Updater.offer(this, found)
                else toast("Bab is up to date")
            }
        }
        switchRow(
            "Ask before downloading",
            "Off saves a file the moment you tap its link",
            Prefs.askBeforeDownload
        ) { on -> Prefs.askBeforeDownload = on }
        row("Page text size", Prefs.textZoom.toString() + "% on every page") { chooseTextSize() }
        row("Reader text size", Prefs.readerSize.toString() + "pt when reader mode is on") { chooseReaderSize() }
        row("Reader look", ReaderLook.name(Prefs.readerLook)) { chooseReaderLook() }
        row("Tab appearance", TabStyles.name(Prefs.tabStyle)) { chooseTabStyle() }
        row("Tabs screen", TabScreens.name(Prefs.tabsLook)) { chooseTabsLook() }
        row("Send to app", SendApp.pickedName(this) ?: "Ask the first time") {
            SendApp.pick(this, onChange = { build() })
        }
        // A video that will not start leaves nothing to look at; this says what
        // the player asked for and whether Bab stood in its way.
        row("Extensions", extensionsSummary()) {
            startActivity(Intent(this, ExtensionsActivity::class.java))
        }
        switchRow(
            "Sign in to Google inside Bab",
            "Every site gets Chrome's plain name, so Google lets you sign in",
            Prefs.googleInside
        ) { on -> Prefs.googleInside = on }
        switchRow(
            "Insecure content on secure pages",
            "Off lets in pictures and video only; on also lets in scripts",
            Prefs.mixedContentAll
        ) { on -> Prefs.mixedContentAll = on }
        Playback.line()?.let { seen -> row("Last video request", seen) }
        Playback.lastPopup()?.let { seen -> row("Last popup the page asked for", seen) }
        Playback.lastPageError()?.let { seen -> row("Last page error", seen) }
        GoogleSignIn.line()?.let { seen -> row("Last sign-in handoff", seen) }
        row("Navigation record", "The last pages Bab allowed or stopped, and why") { showNavLog() }
        TikTok.summary(Prefs.tiktokLast)?.let { seen ->
            row("Last TikTok post read", seen) { showTikTokRecord() }
        }
        YouTube.summary(Prefs.youtubeLast)?.let { seen ->
            row("Last YouTube video read", seen) { showYouTubeRecord() }
        }
        backgroundRow()

        section("Shield")
        switchRow(
            "Ad blocking",
            "Ads and trackers, and YouTube's own ads",
            Prefs.adsEnabled
        ) { on ->
            Prefs.adsEnabled = on
            if (on && (!Ads.rulesFile(this).exists() || Ads.stale())) {
                updateLists()
            } else {
                toast(if (on) "Ad blocking on" else "Ad blocking off")
            }
        }
        row("Sites where it is off", adsOffSummary()) { showAdsOffSites() }
        row("Blocked so far", Ads.blockedSoFar().toString() + " requests") {}
        switchRow(
            "Popup guard",
            "Popups open only after a tap on a link; stops the tap-anywhere ads",
            Prefs.popupGuard
        ) { on -> Prefs.popupGuard = on }
        row("Update ad lists", listsUpdatedLine()) { updateLists() }
        row("Which lists Bab uses", "Third-party lists, their own licence lines") { showLists() }

        section("Downloads")
        switchRow(
            "Download on Wi-Fi only",
            "A download waits for Wi-Fi and starts by itself when it is back",
            Prefs.wifiOnly
        ) { on -> Prefs.wifiOnly = on }
        row(
            "Downloads at once",
            Prefs.maxConcurrent.toString() + " at the same time, the rest wait in the queue"
        ) { chooseConcurrent() }
        row(
            "Connections per download",
            if (Prefs.connections == 0) "Bab decides, up to 16" else "Fixed at ${Prefs.connections}"
        ) { chooseConnections() }
        row(
            "Maximum speed",
            if (Prefs.maxSpeedKb <= 0) "No limit" else Prefs.maxSpeedKb.toString() + " KB/s for everything together"
        ) { chooseSpeed() }
        row(
            "Save downloads in",
            PublicStorage.whereNow(this)
        ) { chooseFolder() }
        if (Net.chromiumAvailable()) {
            switchRow(
                "Download with the browser's own network",
                "Chromium, as Chrome and the pages use; off uses Android's",
                Prefs.chromiumNet
            ) { on -> Prefs.chromiumNet = on }
        }
                row("Open the download list", "Everything saved, still going, and failed") {
            startActivity(Intent(this, DownloadsActivity::class.java))
        }

        section("Your stuff")
        row("Bookmarks", db.bookmarkCount().toString() + " saved") {
            openLibrary(LibraryActivity.MODE_BOOKMARKS)
        }
        row("History", db.historyCount().toString() + " pages visited") {
            openLibrary(LibraryActivity.MODE_HISTORY)
        }
        row(
            "Saved passwords",
            savedPasswordsSummary()
        ) { showPasswords() }
        row("Export bookmarks and history", "One file you can keep or move") { exportBackup() }
        row("Import a backup", "Adds what is in the file to this phone") {
            pickBackup.launch(arrayOf("application/json", "text/plain", "*/*"))
        }
        row("Clear history", "Removes the pages you visited") {
            db.clearHistory()
            toast("History cleared")
            build()
        }

        section("Privacy")
        switchRow(
            "Lock private tabs",
            "Your fingerprint, face or PIN before a private tab opens",
            Prefs.lockPrivate
        ) { on -> Prefs.lockPrivate = on }
        switchRow(
            "Lock saved passwords",
            "Your fingerprint, face or PIN before they show",
            Prefs.lockPasswords
        ) { on -> Prefs.lockPasswords = on }
        switchRow(
            "Clear when Bab closes",
            "Cookies, site data, cache and history; tabs and bookmarks stay",
            Prefs.clearOnExit
        ) { on -> Prefs.clearOnExit = on }
        row("Sites kept signed in", keptSummary()) { editKept() }
        row("Site permissions", sitePermsSummary()) { showSitePerms() }
        row("Text size by site", siteTextSummary()) { showSiteText() }

        section("Spaces and apps")
        row("Spaces", spacesSummary()) { showSpacesList() }
        row("Web apps on the Home screen", webAppsSummary()) { showWebApps() }

        section("About")
        row("What's new", "What this version of Bab added") { WhatsNew.show(this) }
        row("Gesture guide", "How the bar at the bottom works") {
            toast("Open a page: the guide plays over it")
            Prefs.tourSeen = 0
            finish()
        }
        row(
            "Last crash",
            crashLine(crash)
        ) { showCrash(crash) }
        row("Bab ${BuildConfig.VERSION_NAME}", "Build ${BuildConfig.VERSION_CODE}") {}
    }

    /** A new rounded card, with its name over it; the rows after it go inside. */
    private fun section(title: String) {
        container.addView(Grouped.label(this, title))
        val next = Grouped.Card(this)
        container.addView(next.view, next.params())
        card = next
    }

    /** The card rows go into, started if no section has been yet. */
    private fun currentCard(): Grouped.Card = card ?: Grouped.Card(this).also { made ->
        container.addView(made.view, made.params())
        card = made
    }

    /** Each setting's picture, by its name. */
    private fun iconFor(title: String): Int {
        val t = title.lowercase()
        return when {
            t.startsWith("lock ") -> R.drawable.ic_fingerprint
            t.startsWith("clear when") -> R.drawable.ic_delete
            t.startsWith("sites kept") -> R.drawable.ic_globe
            t.startsWith("site permissions") -> R.drawable.ic_shield
            t.startsWith("text size by site") -> R.drawable.ic_text_size
            t == "spaces" -> R.drawable.ic_spaces
            t.startsWith("web apps") -> R.drawable.ic_home_add
            t.startsWith("what's new") -> R.drawable.ic_info
            t.startsWith("gesture") -> R.drawable.ic_bolt
            t.startsWith("night") -> R.drawable.ic_moon
            t.startsWith("search") -> R.drawable.ic_search
            t.startsWith("home") -> R.drawable.ic_globe
            t.startsWith("desktop") -> R.drawable.ic_desktop
            t.startsWith("ask before") -> R.drawable.ic_download
            t.contains("text size") -> R.drawable.ic_text
            t.startsWith("tab appearance") -> R.drawable.ic_layers
            t.startsWith("extensions") -> R.drawable.ic_extension
            t.startsWith("send to app") -> R.drawable.ic_send
            t.startsWith("pull down") -> R.drawable.ic_refresh
            t.contains("pdf") -> R.drawable.ic_pdf
            t.startsWith("insecure") -> R.drawable.ic_shield
            t.contains("video") || t.contains("youtube") || t.contains("tiktok") -> R.drawable.ic_video
            t.contains("popup") -> R.drawable.ic_open_tab
            t.startsWith("sign in to google") -> R.drawable.ic_key
            t.contains("sign-in") -> R.drawable.ic_key
            t.contains("page error") || t.contains("crash") -> R.drawable.ic_info
            t.startsWith("background") -> R.drawable.ic_palette
            t.startsWith("ad blocking") -> R.drawable.ic_shield
            t.startsWith("sites where") -> R.drawable.ic_globe
            t.contains("ad lists") -> R.drawable.ic_refresh
            t.contains("which lists") -> R.drawable.ic_doc
            t.contains("wi-fi") -> R.drawable.ic_wifi
            t.contains("at once") -> R.drawable.ic_layers
            t.startsWith("connections") -> R.drawable.ic_link
            t.contains("speed") -> R.drawable.ic_bolt
            t.startsWith("save downloads") -> R.drawable.ic_folder
            t.contains("network") -> R.drawable.ic_globe
            t.contains("download list") -> R.drawable.ic_download
            t.startsWith("bookmarks") -> R.drawable.ic_bookmarks
            t.startsWith("history") || t.startsWith("clear history") -> R.drawable.ic_history
            t.contains("password") -> R.drawable.ic_key
            t.startsWith("export") -> R.drawable.ic_share
            t.startsWith("import") -> R.drawable.ic_download
            t.startsWith("bab ") -> R.drawable.ic_info
            else -> R.drawable.ic_gear
        }
    }

    /** The page text size every page opens at, the same scale the panel shows. */
    private fun chooseTextSize() {
        val sheet = Panel.sheet(this)
        sheet.title("Page text size")
        var percent = QuickPanel.TEXT_MIN
        while (percent <= QuickPanel.TEXT_MAX) {
            val value = percent
            sheet.row(
                value.toString() + "%",
                sub = when {
                    value == 100 -> "Normal"
                    value < 100 -> "Smaller than normal"
                    else -> "Larger than normal"
                },
                trailing = if (Prefs.textZoom == value) "Used" else null
            ) {
                Prefs.textZoom = value
                build()
                toast("Text size " + value + "%")
            }
            percent += 10
        }
        sheet.show()
    }

    private fun chooseReaderLook() {
        val sheet = Panel.sheet(this)
        sheet.title("Reader look")
        ReaderLook.names.forEachIndexed { index, name ->
            val sub = when (index) {
                ReaderLook.FOLLOW -> "Light or dark, as Bab is"
                ReaderLook.PAPER -> "A warm page with book type, for long reads"
                else -> null
            }
            sheet.row(name, sub = sub, trailing = if (ReaderLook.clamp(Prefs.readerLook) == index) "Used" else null) {
                Prefs.readerLook = index
                build()
            }
        }
        sheet.show()
    }

    private fun chooseReaderSize() {
        val sheet = Panel.sheet(this)
        sheet.title("Reader text size")
        for (size in 14..28 step 2) {
            sheet.row(
                size.toString() + "pt",
                trailing = if (Prefs.readerSize == size) "Used" else null
            ) {
                Prefs.readerSize = size
                build()
                toast("Reader text " + size + "pt")
            }
        }
        sheet.show()
    }

    private fun adsOffSummary(): String {
        val off = adsOffSites()
        return when {
            off.isEmpty() -> "Every site is covered"
            off.size == 1 -> off[0]
            else -> off.size.toString() + " sites, the first is " + off[0]
        }
    }

    private fun adsOffSites(): List<String> {
        val set = Prefs.adsOffForSet()
        return set.sorted()
    }

    /** The sites he switched the shield off for, each one back on with a tap. */
    private fun showAdsOffSites() {
        val sheet = Panel.sheet(this)
        sheet.title("Sites where the shield is off")
        val off = adsOffSites()
        if (off.isEmpty()) {
            sheet.row("None", sub = "Every site gets the shield") {}
        } else {
            off.forEach { host ->
                sheet.row(host, sub = "Tap to turn the shield back on") {
                    Prefs.setAdsOffFor(host, false)
                    build()
                }
            }
            sheet.row("Turn it back on everywhere") {
                off.forEach { host -> Prefs.setAdsOffFor(host, false) }
                build()
            }
        }
        sheet.show()
    }

    private fun openLibrary(mode: String) {
        val intent = Intent(this, LibraryActivity::class.java)
        intent.putExtra("mode", mode)
        startActivity(intent)
    }

    /** The line worth reading first: what went wrong, not the timestamp. */
    /** The line under "Last crash": when, which build, and whether it is news. */
    private fun crashLine(crash: CrashLog.Report?): String {
        if (crash == null) return "No errors recorded"
        val whenText = crash.shortReadable()
        return if (crash.fromThisBuild()) {
            whenText + " · " + CrashLog.firstLine(crash)
        } else {
            whenText + " · older build, " + crash.buildLabel()
        }
    }

    private fun extensionsSummary(): String {
        val all = Extensions.list(this)
        val on = all.count { it.enabled }
        return when {
            all.isEmpty() -> "None installed"
            on == all.size -> all.size.toString() + " installed"
            else -> all.size.toString() + " installed, " + on + " on"
        }
    }

    private fun savedPasswordsSummary(): String {
        return try {
            val count = Passwords.list(this).size
            when (count) {
                0 -> "None saved"
                1 -> "1 saved"
                else -> count.toString() + " saved"
            }
        } catch (e: Throwable) {
            "None saved"
        }
    }

    /** What is saved, with the site and user name, and a way to delete each one. */
    private fun showPasswords() {
        if (Prefs.lockPasswords) {
            BabLock.ask(this, "Show saved passwords", ok = { showPasswordsNow() }, no = {})
            return
        }
        showPasswordsNow()
    }

    private fun showPasswordsNow() {
        val sheet = Panel.sheet(this).title("Saved passwords")
        val saved = Passwords.list(this)
        if (saved.isEmpty()) {
            sheet.row("None saved", sub = "Bab offers to save one when you log in") {}
            sheet.show()
            return
        }
        saved.forEach { entry ->
            sheet.row(
                Passwords.site(entry.host),
                sub = if (entry.user.isBlank()) "Password only" else entry.user
            ) {
                val ask = Panel.sheet(this).title("Delete this login?")
                ask.row(Passwords.site(entry.host), sub = entry.user) {
                    Passwords.delete(this, entry)
                    build()
                    toast("Deleted")
                }
                ask.row("Keep it") {}
                ask.show()
            }
        }
        sheet.row("Delete all saved logins") {
            Passwords.clear(this)
            build()
            toast("All saved logins deleted")
        }
        sheet.show()
    }

    /** Writes the file to the cache and hands it to whatever he picks. */
    private fun exportBackup() {
        try {
            val folder = File(cacheDir, "backups")
            if (!folder.exists()) folder.mkdirs()
            val file = File(folder, Backup.fileName())
            file.writeText(Backup.export(db))
            val uri = androidx.core.content.FileProvider.getUriForFile(
                this,
                BuildConfig.APPLICATION_ID + ".files",
                file
            )
            val intent = Intent(Intent.ACTION_SEND)
            intent.type = "application/json"
            intent.putExtra(Intent.EXTRA_STREAM, uri)
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(intent, "Keep the backup"))
        } catch (e: Throwable) {
            CrashLog.record(this, "exporting the backup", e)
            toast("Bab could not make the file")
        }
    }

    private fun importBackup(uri: Uri) {
        try {
            val text = contentResolver.openInputStream(uri)?.use { input ->
                input.readBytes().toString(Charsets.UTF_8)
            }
            if (text.isNullOrBlank()) {
                toast("That file is empty")
                return
            }
            val (bookmarks, history) = Backup.import(db, text)
            build()
            toast("Added " + bookmarks + " bookmarks and " + history + " pages")
        } catch (e: Throwable) {
            CrashLog.record(this, "importing a backup", e)
            toast("That file is not a Bab backup")
        }
    }

    private fun showCrash(crash: CrashLog.Report?) {
        val sheet = Panel.sheet(this).solid()
        if (crash == null) {
            sheet.title("Last crash")
            sheet.row("No errors recorded", sub = "Nothing has gone wrong on this phone") {}
            sheet.show()
            return
        }
        sheet.titleWithIcon("Last crash", R.drawable.ic_copy) { copyCrash(crash.text) }
        sheet.row("When", sub = crash.readable() + "  ·  " + crash.buildLabel()) {}
        if (crash.fromThisBuild()) {
            sheet.row(
                "This build",
                sub = "Bab " + BuildConfig.VERSION_NAME + ", the one running now"
            ) {}
        } else {
            sheet.row(
                "From an older build",
                sub = "Nothing here is from this build. Clear it if the app is fine now"
            ) {}
        }
        sheet.row("Copy the report") { copyCrash(crash.text) }
        sheet.row("Clear it") {
            val cleared = CrashLog.clear(this)
            sheet.dismiss()
            build()
            toast(if (cleared) "Cleared" else "Could not clear it")
        }
        crash.text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(12)
            .forEach { line -> sheet.row(line.take(90), sub = null) {} }
        sheet.show()
    }

    private fun copyCrash(crash: String) {
        try {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Bab crash", crash))
            toast("Copied")
        } catch (e: Throwable) {
            toast("Could not copy")
        }
    }

    private fun engineName(engine: Int): String = when (engine) {
        Prefs.ENGINE_DUCK -> "DuckDuckGo"
        Prefs.ENGINE_BING -> "Bing"
        else -> "Google"
    }

    private fun colourName(value: Int): String {
        val match = palette.firstOrNull { it.second == value }
        return match?.first ?: "Colour"
    }

    /**
     * Everything the last TikTok read sent and got, because a challenge is only
     * diagnosable from the request that met it: the status, the address it ended
     * at, the cookies it held and the first line of what came back.
     */
    /** What each player answered the last time Bab tried a YouTube video. */
    private fun showYouTubeRecord() {
        val text = Prefs.youtubeLast ?: return
        val sheet = Panel.sheet(this)
        sheet.title("Last YouTube video read")
        val body = TextView(this)
        body.text = text
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        body.setTextColor(getColor(R.color.text_secondary))
        body.setPadding(dp(16), dp(4), dp(16), dp(12))
        body.setTextIsSelectable(true)
        sheet.view(body)
        sheet.row("Close") {}
        sheet.show()
    }

    private fun showTikTokRecord() {
        val text = Prefs.tiktokLast ?: return
        val sheet = Panel.sheet(this)
        sheet.title("Last TikTok post read")
        val body = TextView(this)
        body.text = text
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        body.setTextColor(getColor(R.color.text_secondary))
        body.setPadding(dp(16), dp(4), dp(16), dp(12))
        body.setTextIsSelectable(true)
        sheet.view(body)
        sheet.row("Close") {}
        sheet.show()
    }

    /**
     * A setting in the current card. A short answer ("Google", "On") sits on
     * the right beside the arrow; a longer one reads under the name.
     */
    private fun row(title: String, sub: String?, onClick: (() -> Unit)? = null): LinearLayout {
        val short = sub != null && onClick != null && sub.length <= SHORT_VALUE
        val row = Grouped.row(
            this,
            iconFor(title),
            title,
            sub = if (short) null else sub,
            value = if (short) sub else null,
            onClick = onClick
        )
        currentCard().add(row)
        return row
    }

    private fun switchRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        currentCard().add(Grouped.switchRow(this, iconFor(title), title, sub, checked, onChange))
    }

    private fun chooseEngine() {
        val sheet = Panel.sheet(this).title("Search engine")
        sheet.row("Google", trailing = if (Prefs.engine == Prefs.ENGINE_GOOGLE) "Used" else null) {
            Prefs.engine = Prefs.ENGINE_GOOGLE
            build()
        }
        sheet.row("DuckDuckGo", trailing = if (Prefs.engine == Prefs.ENGINE_DUCK) "Used" else null) {
            Prefs.engine = Prefs.ENGINE_DUCK
            build()
        }
        sheet.row("Bing", trailing = if (Prefs.engine == Prefs.ENGINE_BING) "Used" else null) {
            Prefs.engine = Prefs.ENGINE_BING
            build()
        }
        sheet.show()
    }

    private fun editHome() {
        val sheet = Panel.sheet(this).title("Home page")
        sheet.input("Address, or leave empty for a new tab", Prefs.homeUrl) { text ->
            Prefs.homeUrl = if (text.isBlank()) "" else Urls.normalize(text, Prefs.engine)
            build()
        }
        sheet.row("Clear") {
            Prefs.homeUrl = ""
            build()
        }
        sheet.show()
    }

    /**
     * The background row, with a small preview of what is behind the app right
     * now, so a colour or a picture can be judged here instead of going back to
     * the browser to look at it.
     */
    private fun backgroundRow() {
        val row = row(
            "Background",
            if (Prefs.bgKind == Prefs.BG_PICTURE) "Your picture, dimmed behind the app" else colourName(Prefs.bgColor)
        ) { chooseBackground() }
        try {
            val preview = BackdropView(this)
            // Beside the arrow, where the value of other rows sits.
            row.addView(preview, maxOf(0, row.childCount - 1), LinearLayout.LayoutParams(dp(52), dp(32)))
            preview.refresh()
        } catch (e: Throwable) {
            CrashLog.record(this, "showing the background preview", e)
        }
    }

    /**
     * The tab shapes, each with a small live preview beside it so the choice is
     * made by looking rather than by guessing and going back to the browser.
     */
    private fun chooseTabStyle() {
        val sheet = Panel.sheet(this).title("Tab appearance")
        TabStyles.names.forEachIndexed { index, name ->
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(16), dp(10), dp(16), dp(10))
            val tv = TypedValue()
            theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
            row.setBackgroundResource(tv.resourceId)
            row.addView(TabStyles.preview(this, index, "tab"))
            val texts = LinearLayout(this)
            texts.orientation = LinearLayout.VERTICAL
            texts.setPadding(dp(14), 0, 0, 0)
            val main = TextView(this)
            main.text = name
            main.setTextColor(getColor(R.color.text_primary))
            main.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            texts.addView(main)
            if (Prefs.tabStyle == index) {
                val used = TextView(this)
                used.text = "Used"
                used.setTextColor(getColor(R.color.text_secondary))
                used.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                texts.addView(used)
            }
            row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.setOnClickListener {
                Prefs.tabStyle = index
                build()
                toast("Tabs: " + name)
            }
            sheet.add(row)
        }
        sheet.show()
    }

    /** How the screen of open tabs looks. */
    private fun chooseTabsLook() {
        val sheet = Panel.sheet(this).title("Tabs screen")
        TabScreens.names.forEachIndexed { index, name ->
            sheet.row(name, sub = TabScreens.descriptions[index], trailing = if (Prefs.tabsLook == index) "Used" else null) {
                Prefs.tabsLook = index
                build()
                toast("Tabs screen: " + name)
            }
        }
        sheet.show()
    }

    /** The ceiling for all downloads together, or none. */
    /** How many downloads run together, from one to four. */
    private fun chooseConcurrent() {
        val sheet = Panel.sheet(this)
        sheet.title("Downloads at once")
        for (count in 1..4) {
            sheet.row(
                count.toString() + (if (count == 1) " at a time" else " at a time"),
                sub = when (count) {
                    1 -> "One after another, easiest on a slow connection"
                    4 -> "Four together, fastest, uses the most data at once"
                    else -> null
                },
                trailing = if (Prefs.maxConcurrent == count) "Used" else null
            ) {
                Prefs.maxConcurrent = count
                build()
                toast(count.toString() + " at a time")
            }
        }
        sheet.show()
    }

    private fun chooseSpeed() {
        val sheet = Panel.sheet(this).title("Maximum speed")
        val options = listOf(0 to "No limit", 512 to "512 KB/s", 1024 to "1 MB/s", 2048 to "2 MB/s", 5120 to "5 MB/s")
        options.forEach { option ->
            sheet.row(
                option.second,
                sub = if (Prefs.maxSpeedKb == option.first) "Used" else null
            ) {
                Prefs.maxSpeedKb = option.first
                build()
            }
        }
        sheet.show()
    }

    private fun chooseFolder() {
        val sheet = Panel.sheet(this).title("Save downloads in")
        sheet.row("Downloads/Bab", sub = if (Prefs.saveFolder.isEmpty()) "Used" else "The app's own choice") {
            Prefs.saveFolder = ""
            build()
        }
        sheet.row("Pick a folder") { pickFolder.launch(null) }
        sheet.show()
    }

    private fun chooseBackground() {
        val sheet = Panel.sheet(this).title("Background")
        palette.forEach { (name, value) ->
            sheet.row(
                name,
                trailing = if (Prefs.bgKind == Prefs.BG_COLOUR && Prefs.bgColor == value) "Used" else null
            ) {
                Prefs.bgKind = Prefs.BG_COLOUR
                Prefs.bgColor = value
                build()
            }
        }
        sheet.row("Picture from the gallery") { pickPicture.launch("image/*") }
        if (Prefs.bgKind == Prefs.BG_PICTURE) {
            sheet.row("Remove the picture") {
                Prefs.bgKind = Prefs.BG_COLOUR
                Prefs.bgImage = null
                build()
            }
        }
        sheet.show()
    }

    private fun savePicture(uri: Uri) {
        try {
            val dir = File(filesDir, "backgrounds")
            if (!dir.exists()) dir.mkdirs()
            val target = File(dir, "bg_${System.currentTimeMillis()}.jpg")
            contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            Prefs.bgImage = target.absolutePath
            Prefs.bgKind = Prefs.BG_PICTURE
            build()
            toast("Background set")
        } catch (e: Exception) {
            toast("Bab could not use that picture.")
        }
    }

    private fun chooseConnections() {
        val sheet = Panel.sheet(this).title("Connections per download")
        sheet.row("Bab decides", sub = "Few for small files, up to 16 for large ones",
            trailing = if (Prefs.connections == 0) "Used" else null) {
            Prefs.connections = 0
            build()
        }
        listOf(4, 16, 32).forEach { number ->
            sheet.row(
                "$number connections",
                sub = if (number == 32) "Aggressive: only worth it on a big file and a fast line"
                else "Fixed, for comparing speeds on the same file",
                trailing = if (Prefs.connections == number) "Used" else null
            ) {
                Prefs.connections = number
                build()
            }
        }
        sheet.row("How to compare", sub = "Download the same file three times and read the speed in the notification") {}
        sheet.show()
    }

    private fun listsUpdatedLine(): String {
        val at = Prefs.adsUpdatedAt
        if (at == 0L) return "Never fetched; fetched when you turn blocking on"
        val days = ((System.currentTimeMillis() - at) / (24L * 60 * 60 * 1000)).toInt()
        val whenText = when (days) {
            0 -> "today"
            1 -> "yesterday"
            else -> "$days days ago"
        }
        return "Fetched $whenText; again by itself every week"
    }

    /**
     * The last main-frame navigations and what Bab did with each: allowed,
     * stopped, or left for another app. This is the record that answers "why did
     * that link not open" with a fact instead of a guess.
     */
    private fun showNavLog() {
        val steps = NavLog.recent()
        val sheet = Panel.sheet(this).title("Navigation record")
        if (steps.isEmpty()) {
            sheet.row("Nothing recorded yet", sub = "Open a page and come back") {}
        }
        steps.forEach { step ->
            sheet.row(step.host + "   ·   " + step.what, sub = step.why) {}
        }
        if (steps.isNotEmpty()) {
            sheet.row("Clear the record") {
                NavLog.clear()
                build()
            }
        }
        sheet.show()
    }

    private fun updateLists() {
        toast("Fetching the lists")
        Thread {
            val result = Ads.update(this)
            runOnUiThread {
                toast(result.second + "   ·   " + result.first + " rules")
                build()
            }
        }.start()
    }

    private fun showLists() {
        val sheet = Panel.sheet(this).title("The lists Bab uses")
        sheet.row("These are third-party lists", sub = "Fetched when you update them, never built into the app") {}
        val notes = Ads.notes(this)
        if (notes.isEmpty()) {
            sheet.row("No lists fetched yet", sub = "Use Update ad lists") {}
        } else {
            notes.forEach { line ->
                if (line.startsWith("  ")) {
                    sheet.row(line.trim(), sub = null) {}
                } else {
                    sheet.row(line) {}
                }
            }
        }
        sheet.show()
    }

    private fun keptSummary(): String {
        val keep = ExitClean.keepList(Prefs.clearOnExitKeep)
        return if (keep.isEmpty()) "None: every site is cleared" else keep.joinToString(", ")
    }

    private fun editKept() {
        val sheet = Panel.sheet(this)
        sheet.title("Sites kept signed in when Bab clears, separated by spaces")
        val field = sheet.input("gmail.com facebook.com", ExitClean.keepList(Prefs.clearOnExitKeep).joinToString(" ")) { typed ->
            Prefs.clearOnExitKeep = ExitClean.keepList(typed).joinToString("\n")
            build()
        }
        sheet.row("Save") {
            Prefs.clearOnExitKeep = ExitClean.keepList(field.text.toString()).joinToString("\n")
            build()
        }
        sheet.show()
    }

    private fun sitePermsSummary(): String {
        val n = SitePerms.all().size
        return if (n == 0) "No site has asked yet" else n.toString() + if (n == 1) " site" else " sites"
    }

    /** Every site that asked for the camera, the microphone or his location. */
    private fun showSitePerms() {
        val all = SitePerms.all()
        val sheet = Panel.sheet(this)
        sheet.title("Site permissions")
        if (all.isEmpty()) {
            sheet.row("No site has asked yet", sub = "A site that asks for the camera, microphone or location shows here") {}
        }
        all.forEach { (site, perms) ->
            val line = perms.entries.joinToString("  ·  ") { (what, state) ->
                SitePerms.label(what) + (if (state == SitePerms.BLOCKED) " blocked" else " allowed")
            }
            sheet.row(site, sub = line) {
                val one = Panel.sheet(this)
                one.title(site)
                perms.forEach { (what, state) ->
                    val blocked = state == SitePerms.BLOCKED
                    one.row(
                        (if (blocked) "Allow " else "Block ") + SitePerms.label(what).lowercase(),
                        sub = if (blocked) "Now blocked" else "Now allowed"
                    ) {
                        SitePerms.set(site, what, if (blocked) SitePerms.ALLOWED else SitePerms.BLOCKED)
                        build()
                    }
                }
                one.row("Forget this site", sub = "It asks again next time") {
                    SitePerms.forget(site)
                    build()
                }
                one.show()
            }
        }
        sheet.show()
    }

    private fun siteTextSummary(): String {
        val n = SiteText.all().size
        return if (n == 0) "Every site at " + Prefs.textZoom + "%" else n.toString() + if (n == 1) " site has its own" else " sites have their own"
    }

    private fun showSiteText() {
        val all = SiteText.all()
        val sheet = Panel.sheet(this)
        sheet.title("Text size by site")
        if (all.isEmpty()) {
            sheet.row("None yet", sub = "\"Text here\" in the panel sets a size for the site you are on") {}
        }
        all.toSortedMap().forEach { (site, percent) ->
            sheet.row(site, sub = percent.toString() + "%  ·  tap to use the usual size") {
                SiteText.set(site, null)
                build()
            }
        }
        sheet.show()
    }

    private fun spacesSummary(): String {
        val n = Spaces.all().size
        return if (n <= 1) "Only Main. Make one from the tabs screen" else n.toString() + " spaces"
    }

    private fun showSpacesList() {
        val sheet = Panel.sheet(this)
        sheet.title("Spaces  ·  hold a space on the tabs screen to rename or remove it")
        Spaces.all().forEach { item ->
            sheet.row(item.name, sub = if (item.isMain) "Always here" else if (item.isolated) "Its own sign-ins" else "Shares sign-ins with Main") {}
        }
        sheet.show()
    }

    private fun webAppsSummary(): String {
        val n = WebApps.all(this).size
        return if (n == 0) "\"Add to Home\" in the panel makes one" else n.toString() + if (n == 1) " app" else " apps"
    }

    private fun showWebApps() {
        val apps = WebApps.all(this)
        val sheet = Panel.sheet(this)
        sheet.title("Web apps on the Home screen")
        if (apps.isEmpty()) {
            sheet.row("None yet", sub = "Open a site, then \"Add to Home\" in the panel") {}
        }
        apps.forEach { app ->
            sheet.row(app.name, sub = Urls.prettyReadable(app.start)) {
                val one = Panel.sheet(this)
                one.title(app.name)
                one.row("Open") { startActivity(WebApps.launchIntent(this, app)) }
                one.row("Remove", sub = "Its Home screen icon stops working; remove it there too") {
                    WebApps.remove(this, app.id)
                    build()
                }
                one.show()
            }
        }
        sheet.show()
    }

    private fun toast(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    }

    private companion object {
        /** Up to this long, a row's answer fits on its right. */
        const val SHORT_VALUE = 22
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
