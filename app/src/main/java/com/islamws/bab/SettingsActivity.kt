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
                toast(getString(R.string.settings_downloads_folder_picked))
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
        addSearchBox()
        findViewById<ImageView>(R.id.back)?.setOnClickListener { finish() }
        findViewById<TextView>(R.id.screenTitle)?.let { Grouped.bigTitle(this, it) }
        findViewById<BackdropView>(R.id.backdrop)?.refresh()
        Night.applyBars(this)
        build()
        when (intent?.getStringExtra("open")) {
            "passwords" -> showPasswords()
            "lists" -> showLists()
            "shieldStats" -> showShieldStats()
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

        section(getString(R.string.settings_section_browsing))
        row(R.drawable.ic_translate, if (Lang.arabic()) "اللغة" else "Language", Lang.name(Prefs.language)) { chooseLanguage() }
        switchRow(R.drawable.ic_moon, getString(R.string.settings_night_mode), getString(R.string.settings_night_mode_sub), Prefs.nightMode) { on ->
            Night.set(on)
        }
        row(R.drawable.ic_search, getString(R.string.settings_search_engine), engineName(Prefs.engine)) { chooseEngine() }
        switchRow(R.drawable.ic_search, getString(R.string.settings_search_suggestions), getString(R.string.settings_search_suggestions_sub), Prefs.searchSuggestions) { on ->
            Prefs.searchSuggestions = on
        }
        row(
            R.drawable.ic_globe,
            getString(R.string.settings_home_page),
            if (Prefs.homeUrl.isBlank()) getString(R.string.settings_home_page_new_tab) else Urls.pretty(Prefs.homeUrl)
        ) { editHome() }
        switchRow(R.drawable.ic_desktop, getString(R.string.settings_desktop_site), getString(R.string.settings_desktop_site_sub), Prefs.desktopDefault) { on ->
            Prefs.desktopDefault = on
        }
        switchRow(R.drawable.ic_refresh, getString(R.string.settings_pull_to_reload), getString(R.string.settings_pull_to_reload_sub), Prefs.pullToRefresh) { on ->
            Prefs.pullToRefresh = on
        }
        switchRow(R.drawable.ic_pdf, getString(R.string.settings_open_pdfs), getString(R.string.settings_open_pdfs_sub), Prefs.pdfInBab) { on ->
            Prefs.pdfInBab = on
        }
        switchRow(R.drawable.ic_moon, getString(R.string.settings_sleep_tabs), getString(R.string.settings_sleep_tabs_sub), Prefs.sleepTabs) { on ->
            Prefs.sleepTabs = on
        }
        row(R.drawable.ic_layers, getString(R.string.settings_auto_close_tabs), autoCloseLabel(Prefs.autoCloseTabsDays)) { chooseAutoClose() }
        switchRow(R.drawable.ic_copy, getString(R.string.settings_clean_links), getString(R.string.settings_clean_links_sub), Prefs.cleanLinks) { on ->
            Prefs.cleanLinks = on
        }
        switchRow(R.drawable.ic_shield, getString(R.string.settings_https_first), getString(R.string.settings_https_first_sub), Prefs.httpsFirst) { on ->
            Prefs.httpsFirst = on
            if (!on) Prefs.clearHttpOnly()
            build()
        }
        if (Prefs.httpsFirst) {
            switchRow(
                R.drawable.ic_shield,
                "HTTPS-Only: ask first",
                "When a site has no https, Bab asks before opening it",
                Prefs.httpsAsk
            ) { on -> Prefs.httpsAsk = on }
        }
        switchRow(R.drawable.ic_shield, getString(R.string.settings_hide_cookies), getString(R.string.settings_hide_cookies_sub), Prefs.hideCookieBanners) { on ->
            Prefs.hideCookieBanners = on
        }
        row(R.drawable.ic_refresh, getString(R.string.settings_check_updates), getString(R.string.settings_check_updates_sub, BuildConfig.VERSION_NAME)) {
            Updater.check(this, quiet = false) { found ->
                if (found != null) Updater.offer(this, found)
                else toast(getString(R.string.settings_up_to_date))
            }
        }
        switchRow(
            R.drawable.ic_download,
            getString(R.string.settings_ask_download),
            getString(R.string.settings_ask_download_sub),
            Prefs.askBeforeDownload
        ) { on -> Prefs.askBeforeDownload = on }
        row(R.drawable.ic_text, getString(R.string.settings_page_text_size), getString(R.string.settings_page_text_size_sub, Prefs.textZoom)) { chooseTextSize() }
        row(R.drawable.ic_text, getString(R.string.settings_reader_text_size), getString(R.string.settings_reader_text_size_sub, Prefs.readerSize)) { chooseReaderSize() }
        row(R.drawable.ic_reader, getString(R.string.settings_reader_look), ReaderLook.name(Prefs.readerLook)) { chooseReaderLook() }
        row(R.drawable.ic_layers, getString(R.string.settings_tab_appearance), TabStyles.name(Prefs.tabStyle)) { chooseTabStyle() }
        row(R.drawable.ic_layers, getString(R.string.settings_tabs_screen), TabScreens.name(Prefs.tabsLook)) { chooseTabsLook() }
        row(R.drawable.ic_send, getString(R.string.settings_send_to_app), SendApp.pickedName(this) ?: getString(R.string.settings_send_to_app_ask)) {
            SendApp.pick(this, onChange = { build() })
        }
        // A video that will not start leaves nothing to look at; this says what
        // the player asked for and whether Bab stood in its way.
        row(R.drawable.ic_extension, getString(R.string.settings_extensions), extensionsSummary()) {
            startActivity(Intent(this, ExtensionsActivity::class.java))
        }
        switchRow(
            R.drawable.ic_key,
            getString(R.string.settings_google_inside),
            getString(R.string.settings_google_inside_sub),
            Prefs.googleInside
        ) { on -> Prefs.googleInside = on }
        switchRow(
            R.drawable.ic_shield,
            getString(R.string.settings_insecure_content),
            getString(R.string.settings_insecure_content_sub),
            Prefs.mixedContentAll
        ) { on -> Prefs.mixedContentAll = on }
        Playback.line()?.let { seen -> row(R.drawable.ic_video, getString(R.string.settings_last_video_request), seen) }
        Playback.lastPopup()?.let { seen -> row(R.drawable.ic_open_tab, getString(R.string.settings_last_popup), seen) }
        Playback.lastPageError()?.let { seen -> row(R.drawable.ic_info, getString(R.string.settings_last_page_error), seen) }
        GoogleSignIn.line()?.let { seen -> row(R.drawable.ic_key, getString(R.string.settings_last_signin), seen) }
        row(R.drawable.ic_history, getString(R.string.settings_navigation_record), getString(R.string.settings_navigation_record_sub)) { showNavLog() }
        TikTok.summary(Prefs.tiktokLast)?.let { seen ->
            row(R.drawable.ic_video, getString(R.string.settings_last_tiktok), seen) { showTikTokRecord() }
        }
        YouTube.summary(Prefs.youtubeLast)?.let { seen ->
            row(R.drawable.ic_video, getString(R.string.settings_last_youtube), seen) { showYouTubeRecord() }
        }
        backgroundRow()

        section(getString(R.string.settings_section_shield))
        switchRow(
            R.drawable.ic_shield,
            getString(R.string.settings_ad_blocking),
            getString(R.string.settings_ad_blocking_sub),
            Prefs.adsEnabled
        ) { on ->
            Prefs.adsEnabled = on
            if (on && (!Ads.rulesFile(this).exists() || Ads.stale())) {
                updateLists()
            } else {
                toast(getString(if (on) R.string.settings_ad_blocking_on else R.string.settings_ad_blocking_off))
            }
        }
        row(R.drawable.ic_globe, getString(R.string.settings_sites_shield_off), adsOffSummary()) { showAdsOffSites() }
        row(R.drawable.ic_shield, getString(R.string.settings_blocked_so_far), getString(R.string.settings_blocked_count, Ads.blockedSoFar())) { showShieldStats() }
        switchRow(
            R.drawable.ic_open_tab,
            getString(R.string.settings_popup_guard),
            getString(R.string.settings_popup_guard_sub),
            Prefs.popupGuard
        ) { on -> Prefs.popupGuard = on }
        row(R.drawable.ic_refresh, getString(R.string.settings_update_lists), listsUpdatedLine()) { updateLists() }
        row(R.drawable.ic_refresh, "Fetch the lists by themselves", updateEveryLabel(Prefs.adsUpdateDays)) { chooseUpdateEvery() }
        switchRow(
            R.drawable.ic_refresh,
            "Fetch on Wi-Fi only",
            "Saves mobile data; by hand still works anywhere",
            Prefs.adsUpdateWifiOnly
        ) { on -> Prefs.adsUpdateWifiOnly = on }
        Ads.extraSources.forEach { source ->
            switchRow(R.drawable.ic_shield, source.name, source.what, source.name in Prefs.adsExtraLists) { on ->
                Prefs.adsExtraLists = if (on) Prefs.adsExtraLists + source.name else Prefs.adsExtraLists - source.name
                if (Prefs.adsEnabled) updateLists()
            }
        }
        row(R.drawable.ic_doc, getString(R.string.settings_which_lists), getString(R.string.settings_which_lists_sub)) { showLists() }

        section("Bar & gestures")
        row(R.drawable.ic_grid, "Bar buttons", barButtonsLine()) { chooseBarButtons() }
        row(R.drawable.ic_forward, "Swipe up on the bar", BarActions.label(Prefs.swipeUpAction.ifEmpty { null })) {
            chooseSwipe(up = true)
        }
        row(R.drawable.ic_later, "Swipe down on the bar", BarActions.label(Prefs.swipeDownAction.ifEmpty { null })) {
            chooseSwipe(up = false)
        }
        switchRow(R.drawable.ic_reader, "Page title on the bar", "Instead of the site's name", Prefs.barShowsTitle) { on ->
            Prefs.barShowsTitle = on
        }
        switchRow(R.drawable.ic_plus, "Pull the bar up for a new tab", "The bar bends under your finger; let go on the + above it", Prefs.pullForNewTab) { on ->
            Prefs.pullForNewTab = on
        }
        row(R.drawable.ic_bookmarks, "Tabs screen shortcuts", shortcutsLine()) { chooseTabShortcuts() }
        switchRow(R.drawable.ic_moon, "Reduce motion", "Bab's animations end at once, and the bar does not buzz", Prefs.reduceMotion) { on ->
            Prefs.reduceMotion = on
        }

        section(getString(R.string.settings_section_downloads))
        switchRow(
            R.drawable.ic_wifi,
            getString(R.string.settings_wifi_only),
            getString(R.string.settings_wifi_only_sub),
            Prefs.wifiOnly
        ) { on -> Prefs.wifiOnly = on }
        row(
            R.drawable.ic_layers,
            getString(R.string.settings_downloads_at_once),
            getString(R.string.settings_downloads_at_once_sub, Prefs.maxConcurrent)
        ) { chooseConcurrent() }
        row(
            R.drawable.ic_link,
            getString(R.string.settings_connections),
            if (Prefs.connections == 0) getString(R.string.settings_connections_auto)
            else getString(R.string.settings_connections_fixed, Prefs.connections)
        ) { chooseConnections() }
        row(
            R.drawable.ic_bolt,
            getString(R.string.settings_max_speed),
            if (Prefs.maxSpeedKb <= 0) getString(R.string.settings_max_speed_none)
            else getString(R.string.settings_max_speed_value, Prefs.maxSpeedKb)
        ) { chooseSpeed() }
        row(
            R.drawable.ic_key,
            "Site logins",
            SiteLogins.list(this).size.let { if (it == 0) "For servers that ask for a user name and password" else "$it saved" }
        ) { showSiteLogins() }
        row(R.drawable.ic_share, "Export download links", "A text file, one link a line, to bring back with Add link") { exportLinks() }
        row(
            R.drawable.ic_folder,
            getString(R.string.settings_save_downloads_in),
            PublicStorage.whereNow(this)
        ) { chooseFolder() }
        if (Net.chromiumAvailable()) {
            switchRow(
                R.drawable.ic_globe,
                getString(R.string.settings_browser_network),
                getString(R.string.settings_browser_network_sub),
                Prefs.chromiumNet
            ) { on -> Prefs.chromiumNet = on }
        }
                row(R.drawable.ic_download, getString(R.string.settings_open_download_list), getString(R.string.settings_open_download_list_sub)) {
            startActivity(Intent(this, DownloadsActivity::class.java))
        }

        section(getString(R.string.settings_section_your_stuff))
        row(R.drawable.ic_bookmarks, getString(R.string.settings_bookmarks), getString(R.string.settings_bookmarks_count, db.bookmarkCount())) {
            openLibrary(LibraryActivity.MODE_BOOKMARKS)
        }
        row(R.drawable.ic_history, getString(R.string.settings_history), getString(R.string.settings_history_count, db.historyCount())) {
            openLibrary(LibraryActivity.MODE_HISTORY)
        }
        row(
            R.drawable.ic_key,
            getString(R.string.settings_saved_passwords),
            savedPasswordsSummary()
        ) { showPasswords() }
        row(R.drawable.ic_share, getString(R.string.settings_export_backup), getString(R.string.settings_export_backup_sub)) { exportBackup() }
        row(R.drawable.ic_download, getString(R.string.settings_import_backup), getString(R.string.settings_import_backup_sub)) {
            pickBackup.launch(arrayOf("application/json", "text/html", "text/plain", "*/*"))
        }
        // The phone's own Google backup: off until he turns it on.
        switchRow(
            R.drawable.ic_refresh,
            "Back up to Google",
            "Bookmarks, history, open tabs and settings come back on a new phone with the same Google account",
            Prefs.cloudBackup
        ) { on ->
            Prefs.cloudBackup = on
            if (on) {
                requestCloudBackup()
                Panel.sheet(this).title("Back up to Google").row(
                    "Android backs Bab up once a day while the phone charges on Wi-Fi. " +
                        "Check that the phone's own backup is on: Settings › Google › Backup. " +
                        "Cookies, site logins and downloads stay on this phone."
                ).show()
            }
            build()
        }
        if (Prefs.cloudBackup) {
            switchRow(
                R.drawable.ic_key,
                "Include saved passwords",
                "Only when Google encrypts the backup with your screen lock",
                Prefs.cloudBackupPasswords
            ) { on ->
                Prefs.cloudBackupPasswords = on
                requestCloudBackup()
            }
        }
        row(R.drawable.ic_history, getString(R.string.settings_clear_history), getString(R.string.settings_clear_history_sub)) {
            db.clearHistory()
            toast(getString(R.string.settings_history_cleared))
            build()
        }

        section(getString(R.string.settings_section_privacy))
        switchRow(
            R.drawable.ic_fingerprint,
            getString(R.string.settings_lock_private),
            getString(R.string.settings_lock_private_sub),
            Prefs.lockPrivate
        ) { on -> Prefs.lockPrivate = on }
        switchRow(
            R.drawable.ic_fingerprint,
            getString(R.string.settings_lock_passwords),
            getString(R.string.settings_lock_passwords_sub),
            Prefs.lockPasswords
        ) { on -> Prefs.lockPasswords = on }
        switchRow(
            R.drawable.ic_delete,
            getString(R.string.settings_clear_on_exit),
            getString(R.string.settings_clear_on_exit_sub),
            Prefs.clearOnExit
        ) { on -> Prefs.clearOnExit = on }
        row(R.drawable.ic_globe, getString(R.string.settings_sites_kept), keptSummary()) { editKept() }
        row(R.drawable.ic_shield, getString(R.string.settings_site_permissions), sitePermsSummary()) { showSitePerms() }
        row(R.drawable.ic_text_size, getString(R.string.settings_text_size_by_site), siteTextSummary()) { showSiteText() }

        section(getString(R.string.settings_section_spaces))
        row(R.drawable.ic_spaces, getString(R.string.settings_spaces), spacesSummary()) { showSpacesList() }
        row(R.drawable.ic_home_add, getString(R.string.settings_web_apps), webAppsSummary()) { showWebApps() }

        section(getString(R.string.settings_section_about))
        row(R.drawable.ic_info, getString(R.string.settings_whats_new), getString(R.string.settings_whats_new_sub)) { WhatsNew.show(this) }
        row(R.drawable.ic_bolt, getString(R.string.settings_gesture_guide), getString(R.string.settings_gesture_guide_sub)) {
            toast("Open a page: the guide plays over it")
            Prefs.tourSeen = 0
            finish()
        }
        row(
            R.drawable.ic_info,
            getString(R.string.settings_last_crash),
            crashLine(crash)
        ) { showCrash(crash) }
        row("Bab ${BuildConfig.VERSION_NAME}", "Build ${BuildConfig.VERSION_CODE}") {}
        if (settingsQuery.isNotBlank()) applySearch()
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
        val intent = if (mode == LibraryActivity.MODE_BOOKMARKS) Intent(this, BookmarksActivity::class.java)
        else Intent(this, LibraryActivity::class.java).putExtra("mode", mode)
        startActivity(intent)
    }

    /** The line worth reading first: what went wrong, not the timestamp. */
    /** The line under "Last crash": when, which build, and whether it is news. */
    private fun crashLine(crash: CrashLog.Report?): String {
        if (crash == null) return getString(R.string.settings_no_errors)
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

    private fun barButtonsLine(): String {
        val keys = BarActions.decode(Prefs.barButtons, BarActions.MAX_BUTTONS)
        return if (keys.isEmpty()) "None, the bar as it was" else keys.joinToString(", ") { BarActions.label(it) }
    }

    private fun shortcutsLine(): String {
        val keys = BarActions.decode(Prefs.tabShortcuts, BarActions.MAX_SHORTCUTS)
        return if (keys.isEmpty()) "None" else keys.joinToString(", ") { BarActions.label(it) }
    }

    /** Ready-made sets first, then each button with a tick, up to three. */
    private fun chooseBarButtons() {
        val sheet = Panel.sheet(this).title("Bar buttons")
        val now = BarActions.decode(Prefs.barButtons, BarActions.MAX_BUTTONS)
        BarActions.PRESETS.forEach { (name, keys) ->
            sheet.row(
                name,
                sub = if (keys.isEmpty()) "No extra buttons" else keys.joinToString(", ") { BarActions.label(it) },
                trailing = if (keys == now) "Used" else null
            ) {
                Prefs.barButtons = BarActions.encode(keys)
                build()
            }
        }
        sheet.row("Choose your own", sub = "Up to " + BarActions.MAX_BUTTONS + " buttons, in the order you tick them") {
            pickActions("Bar buttons", BarActions.MAX_BUTTONS, { Prefs.barButtons }) { Prefs.barButtons = it }
        }
        sheet.show()
    }

    private fun chooseTabShortcuts() {
        pickActions("Tabs screen shortcuts", BarActions.MAX_SHORTCUTS, { Prefs.tabShortcuts }) { Prefs.tabShortcuts = it }
    }

    /** A list with ticks; a tap adds or takes away, and the sheet opens again to show it. */
    private fun pickActions(title: String, most: Int, read: () -> String, write: (String) -> Unit) {
        val sheet = Panel.sheet(this).title(title)
        val now = BarActions.decode(read(), most)
        sheet.row("Clear", sub = "None") {
            write("")
            build()
        }
        BarActions.CHOICES.forEach { choice ->
            val at = now.indexOf(choice.key)
            sheet.row(choice.label, trailing = if (at >= 0) "✓ " + (at + 1) else null) {
                val next = BarActions.toggle(now, choice.key, most)
                if (next == now && at < 0) toast("Up to $most. Take one away first.")
                write(BarActions.encode(next))
                build()
                pickActions(title, most, read, write)
            }
        }
        sheet.show()
    }

    private fun chooseSwipe(up: Boolean) {
        val sheet = Panel.sheet(this).title(if (up) "Swipe up on the bar" else "Swipe down on the bar")
        val now = if (up) Prefs.swipeUpAction else Prefs.swipeDownAction
        sheet.row("Off", sub = "As it was", trailing = if (now.isEmpty()) "Used" else null) {
            if (up) Prefs.swipeUpAction = "" else Prefs.swipeDownAction = ""
            build()
        }
        BarActions.CHOICES.forEach { choice ->
            sheet.row(choice.label, trailing = if (now == choice.key) "Used" else null) {
                if (up) Prefs.swipeUpAction = choice.key else Prefs.swipeDownAction = choice.key
                build()
            }
        }
        sheet.show()
    }

    // ---- Searching the settings --------------------------------------------

    private var settingsQuery = ""

    /** The box over the list; what he types narrows it to the rows that say it. */
    private fun addSearchBox() {
        val parent = container.parent as? LinearLayout ?: return
        val box = android.widget.EditText(this)
        box.hint = if (Lang.arabic()) "دوّر في الإعدادات" else "Search settings"
        box.setSingleLine(true)
        box.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15f)
        box.setTextColor(getColor(R.color.text_primary))
        box.setHintTextColor(getColor(R.color.text_secondary))
        box.background = android.graphics.drawable.GradientDrawable().apply {
            setColor(0x14000000)
            cornerRadius = 16f * resources.displayMetrics.density
        }
        val pad = (14 * resources.displayMetrics.density).toInt()
        box.setPadding(pad, pad * 3 / 4, pad, pad * 3 / 4)
        box.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun afterTextChanged(t: android.text.Editable?) {
                settingsQuery = t?.toString().orEmpty()
                applySearch()
            }
        })
        val params = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        params.setMargins(pad + pad / 7, pad / 3, pad + pad / 7, pad / 2)
        parent.addView(box, parent.indexOfChild(container), params)
    }

    private fun textOf(view: View): String {
        if (view is TextView) return view.text?.toString().orEmpty()
        if (view !is android.view.ViewGroup) return ""
        val out = StringBuilder()
        for (i in 0 until view.childCount) out.append(textOf(view.getChildAt(i))).append(' ')
        return out.toString()
    }

    /** Rows that do not say what he typed are hidden, and a card left empty goes with its name. */
    private fun applySearch() {
        val query = settingsQuery.trim()
        var label: View? = null
        for (i in 0 until container.childCount) {
            val child = container.getChildAt(i)
            if (child is TextView) {
                label = child
                continue
            }
            val card = child as? LinearLayout ?: continue
            val labelHit = query.isNotEmpty() && SettingsSearch.matches(textOf(label ?: card), query)
            var any = false
            for (r in 0 until card.childCount) {
                val row = card.getChildAt(r)
                val text = textOf(row)
                val show = when {
                    query.isEmpty() -> true
                    text.isBlank() -> false
                    else -> labelHit || SettingsSearch.matches(text, query)
                }
                row.visibility = if (show) View.VISIBLE else View.GONE
                if (show && text.isNotBlank()) any = true
            }
            val showCard = query.isEmpty() || any
            card.visibility = if (showCard) View.VISIBLE else View.GONE
            label?.visibility = if (showCard) View.VISIBLE else View.GONE
            label = null
        }
    }

    /** Logins for servers that ask before handing over a file. */
    private fun showSiteLogins() {
        if (Prefs.lockPasswords) {
            BabLock.ask(this, "Show site logins", ok = { showSiteLoginsNow() }, no = {})
            return
        }
        showSiteLoginsNow()
    }

    private fun showSiteLoginsNow() {
        val sheet = Panel.sheet(this).title("Site logins")
        sheet.row("Add a login", sub = "Sent only to that site, and only over https") { addSiteLogin() }
        SiteLogins.list(this).forEach { entry ->
            sheet.row(entry.host, sub = entry.user) {
                val ask = Panel.sheet(this).title("Delete this login?")
                ask.row(entry.host, sub = entry.user) {
                    SiteLogins.delete(this, entry.host)
                    build()
                    toast("Deleted")
                }
                ask.row("Keep it") {}
                ask.show()
            }
        }
        sheet.show()
    }

    private fun addSiteLogin() {
        val sheet = Panel.sheet(this).title("Add a login")
        val site = sheet.input("Site, for example files.example.com", "") {}
        val user = sheet.input("User name", "") {}
        val pass = sheet.input("Password", "") {}
        pass.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        sheet.row("Save") {
            val ok = SiteLogins.save(this, site.text.toString(), user.text.toString().trim(), pass.text.toString())
            sheet.dismiss()
            if (ok) {
                build()
                toast("Saved")
            } else {
                toast("A site and a user name are needed")
            }
        }
        sheet.show()
    }

    /** Every download's link in one text file, handed to whatever he picks. */
    private fun exportLinks() {
        try {
            val jobs = db.jobs()
            if (jobs.isEmpty()) {
                toast("Nothing downloaded yet")
                return
            }
            val stamp = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date())
            val folder = File(cacheDir, "backups")
            if (!folder.exists()) folder.mkdirs()
            val file = File(folder, "bab-links-" + stamp.replace(' ', '-').replace(':', '-') + ".txt")
            file.writeText(LinkList.export(jobs, stamp))
            val uri = androidx.core.content.FileProvider.getUriForFile(this, BuildConfig.APPLICATION_ID + ".files", file)
            val intent = Intent(Intent.ACTION_SEND)
            intent.type = "text/plain"
            intent.putExtra(Intent.EXTRA_STREAM, uri)
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(intent, "Keep the links"))
        } catch (e: Throwable) {
            CrashLog.record(this, "exporting the download links", e)
            toast("Bab could not make the file")
        }
    }

    /** Writes the file to the cache and hands it to whatever he picks. */
    /** Tells Android Bab has something new for its next backup. */
    private fun requestCloudBackup() {
        try {
            android.app.backup.BackupManager(this).dataChanged()
        } catch (e: Throwable) {
            CrashLog.record(this, "asking for a Google backup", e)
        }
    }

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
                toast(getString(R.string.settings_import_empty))
                return
            }
            val (bookmarks, history) = Backup.import(db, text)
            build()
            toast(getString(R.string.settings_import_done, bookmarks, history))
        } catch (e: Throwable) {
            CrashLog.record(this, "importing a backup", e)
            toast(getString(R.string.settings_import_refused))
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
    private fun row(title: String, sub: String?, onClick: (() -> Unit)? = null): LinearLayout =
        row(iconFor(title), title, sub, onClick)

    /**
     * A row whose picture is named outright, for the rows whose words come
     * from the string resources: a translated title cannot be matched
     * against English words to find its icon.
     */
    private fun row(icon: Int, title: String, sub: String?, onClick: (() -> Unit)? = null): LinearLayout {
        val short = sub != null && onClick != null && sub.length <= SHORT_VALUE
        val row = Grouped.row(
            this,
            icon,
            title,
            sub = if (short) null else sub,
            value = if (short) sub else null,
            onClick = onClick
        )
        currentCard().add(row)
        return row
    }

    private fun switchRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        switchRow(iconFor(title), title, sub, checked, onChange)
    }

    private fun switchRow(icon: Int, title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        currentCard().add(Grouped.switchRow(this, icon, title, sub, checked, onChange))
    }

    private fun autoCloseLabel(days: Int): String =
        if (days <= 0) getString(R.string.settings_auto_close_off) else getString(R.string.settings_auto_close_days, days)

    /** Off, or the days a tab may go unopened before it closes by itself. */
    private fun chooseAutoClose() {
        val sheet = Panel.sheet(this).title(getString(R.string.settings_auto_close_tabs))
        TabAutoClose.CHOICES.forEach { days ->
            sheet.row(autoCloseLabel(days), trailing = if (Prefs.autoCloseTabsDays == days) "Used" else null) {
                Prefs.autoCloseTabsDays = days
                build()
            }
        }
        sheet.show()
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
            R.drawable.ic_palette,
            getString(R.string.settings_background),
            if (Prefs.bgKind == Prefs.BG_PICTURE) getString(R.string.settings_background_picture) else colourName(Prefs.bgColor)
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

    /** Bab's own words in Arabic or English, or as the phone has them. */
    private fun chooseLanguage() {
        val sheet = Panel.sheet(this).title(if (Lang.arabic()) "اللغة" else "Language")
        for (choice in listOf(Lang.PHONE, Lang.ARABIC, Lang.ENGLISH)) {
            sheet.row(Lang.name(choice), trailing = if (Prefs.language == choice) "✓" else null) {
                if (Prefs.language == choice) return@row
                Prefs.language = choice
                Lang.applyAppLocale()
                // Every open screen is drawn again in the new words.
                recreate()
            }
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
        val again = when (Prefs.adsUpdateDays) {
            0 -> "by hand only"
            1 -> "again by itself every day"
            7 -> "again by itself every week"
            else -> "again by itself every " + Prefs.adsUpdateDays + " days"
        }
        return "Fetched $whenText; $again"
    }

    private fun updateEveryLabel(days: Int): String = when (days) {
        0 -> "By hand only"
        1 -> "Every day"
        7 -> "Every week"
        else -> "Every $days days"
    }

    /** How often the lists are fetched without being asked. */
    private fun chooseUpdateEvery() {
        val sheet = Panel.sheet(this).title("Fetch the lists by themselves")
        listOf(1, 3, 7, 0).forEach { days ->
            sheet.row(updateEveryLabel(days), trailing = if (Prefs.adsUpdateDays == days) "Used" else null) {
                Prefs.adsUpdateDays = days
                build()
            }
        }
        sheet.show()
    }

    /** What the shield did: the days, the busiest sites, the data it saved. */
    private fun showShieldStats() {
        val days = AdStats.days()
        val today = AdStats.dayKey()
        val total = Ads.blockedSoFar()
        val sheet = Panel.sheet(this).title("What the shield did")
        sheet.row("Today", sub = AdStats.lastDays(days, today, 1).toString() + " requests") {}
        sheet.row("Last 7 days", sub = AdStats.lastDays(days, today, 7).toString() + " requests") {}
        sheet.row("Last 30 days", sub = AdStats.lastDays(days, today, 30).toString() + " requests") {}
        sheet.row("Since Bab was installed", sub = "$total requests") {}
        sheet.row("Data saved", sub = AdStats.savedText(total) + " (an estimate)") {}
        val sites = AdStats.sites().entries.take(10)
        if (sites.isNotEmpty()) {
            sheet.row("Sites with the most ads", sub = null) {}
            sites.forEach { (host, n) -> sheet.row(host, trailing = n.toString()) {} }
        }
        sheet.row("Clear this record", sub = "The running total stays") {
            AdStats.clear()
            toast("Cleared")
        }
        sheet.show()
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
        Toast.makeText(this, Lang.t(text), Toast.LENGTH_SHORT).show()
    }

    private companion object {
        /** Up to this long, a row's answer fits on its right. */
        const val SHORT_VALUE = 22
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
