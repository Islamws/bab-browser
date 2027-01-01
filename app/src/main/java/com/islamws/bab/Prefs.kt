package com.islamws.bab

import android.content.Context
import android.content.SharedPreferences

/**
 * Everything Bab remembers between runs. Small and plain on purpose: no
 * database migration surprises, nothing that changes where pages are kept.
 */
object Prefs {
    private const val FILE = "bab"
    private lateinit var sp: SharedPreferences

    const val ENGINE_GOOGLE = 0
    const val ENGINE_DUCK = 1
    const val ENGINE_BING = 2

    const val BG_COLOUR = 0
    const val BG_PICTURE = 1

    fun init(ctx: Context) {
        if (!::sp.isInitialized) {
            sp = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        }
    }

    var nightMode: Boolean
        get() = sp.getBoolean("night", true)
        set(value) = sp.edit().putBoolean("night", value).apply()

    var engine: Int
        get() = sp.getInt("engine", ENGINE_GOOGLE)
        set(value) = sp.edit().putInt("engine", value).apply()

    var desktopDefault: Boolean
        get() = sp.getBoolean("desktop_default", false)
        set(value) = sp.edit().putBoolean("desktop_default", value).apply()

    var homeUrl: String
        get() = sp.getString("home", "") ?: ""
        set(value) = sp.edit().putString("home", value).apply()

    /** The app "Send to app" hands a page's link to, as "package/class"; null asks. */
    var sendApp: String?
        get() = sp.getString("send_app", null)
        set(value) = sp.edit().putString("send_app", value).apply()

    /** What was asked of TikTok and what came back, for the settings row. */
    var tiktokLast: String?
        get() = sp.getString("tiktok_last", null)
        set(value) = sp.edit().putString("tiktok_last", value?.take(4000)).apply()

    /** What was asked of YouTube and what came back, for the settings row. */
    var youtubeLast: String?
        get() = sp.getString("youtube_last", null)
        set(value) = sp.edit().putString("youtube_last", value?.take(4000)).apply()

    var bgKind: Int
        get() = sp.getInt("bg_kind", BG_COLOUR)
        set(value) = sp.edit().putInt("bg_kind", value).apply()

    var bgColor: Int
        get() = sp.getInt("bg_color", 0xFF1A1030.toInt())
        set(value) = sp.edit().putInt("bg_color", value).apply()

    var bgImage: String?
        get() = sp.getString("bg_image", null)
        set(value) = sp.edit().putString("bg_image", value).apply()

    var bgDim: Float
        get() = sp.getFloat("bg_dim", 0.45f)
        set(value) = sp.edit().putFloat("bg_dim", value).apply()

    /**
     * Off: a secure page may still load pictures, sound and video over plain
     * http, but not scripts or frames. On: everything, as older builds did.
     */
    var mixedContentAll: Boolean
        get() = sp.getBoolean("mixed_all", false)
        set(value) = sp.edit().putBoolean("mixed_all", value).apply()

    /**
     * Download hosts that refuse the page's WebView but serve a plain browser,
     * so their files are asked for that way from the start.
     */
    fun plainHost(host: String): Boolean =
        host.isNotEmpty() && sp.getStringSet("plain_hosts", emptySet())?.contains(host) == true

    fun setPlainHost(host: String, on: Boolean) {
        if (host.isEmpty()) return
        val now = HashSet(sp.getStringSet("plain_hosts", emptySet()) ?: emptySet())
        if (if (on) now.add(host) else now.remove(host)) sp.edit().putStringSet("plain_hosts", now).apply()
    }

    /** Files go out through the Chromium network stack where the phone has it. */
    var chromiumNet: Boolean
        get() = sp.getBoolean("chromium_net", true)
        set(value) = sp.edit().putBoolean("chromium_net", value).apply()

    /** When the ad lists were last fetched; 0 when never. */
    var adsUpdatedAt: Long
        get() = sp.getLong("ads_updated", 0L)
        set(value) = sp.edit().putLong("ads_updated", value).apply()

    /** The last time a fetch of the lists was tried, worked or not. */
    var adsTriedAt: Long
        get() = sp.getLong("ads_tried", 0L)
        set(value) = sp.edit().putLong("ads_tried", value).apply()

    /** Days between fetches of the lists; 0 is by hand only. A week, as it always was. */
    var adsUpdateDays: Int
        get() = sp.getInt("ads_update_days", 7)
        set(value) = sp.edit().putInt("ads_update_days", value).apply()

    /** adblock-rust decides what to block instead of Bab's own engine. Off at first. */
    var adsRustEngine: Boolean
        get() = sp.getBoolean("ads_rust_engine", false)
        set(value) = sp.edit().putBoolean("ads_rust_engine", value).apply()

    /** On YouTube, a video with an Arabic audio track plays in Arabic. Off at first. */
    var youtubeArabicAudio: Boolean
        get() = sp.getBoolean("youtube_arabic_audio", false)
        set(value) = sp.edit().putBoolean("youtube_arabic_audio", value).apply()

    /** Fetch the lists by themselves on Wi-Fi only. Off: any network, as before. */
    var adsUpdateWifiOnly: Boolean
        get() = sp.getBoolean("ads_update_wifi", false)
        set(value) = sp.edit().putBoolean("ads_update_wifi", value).apply()

    /** Extra lists he turned on (Ads.extraSources names). None at first. */
    var adsExtraLists: Set<String>
        get() = HashSet(sp.getStringSet("ads_extra_lists", emptySet()) ?: emptySet())
        set(value) = sp.edit().putStringSet("ads_extra_lists", HashSet(value)).apply()

    /** What the shield stopped each day, the last 30 days (AdStats). */
    var adsByDay: String
        get() = sp.getString("ads_by_day", "") ?: ""
        set(value) = sp.edit().putString("ads_by_day", value).apply()

    /** What the shield stopped on each site, the busiest 100 (AdStats). */
    var adsBySite: String
        get() = sp.getString("ads_by_site", "") ?: ""
        set(value) = sp.edit().putString("ads_by_site", value).apply()

    /** Stop popups and jumps to other sites unless he tapped a real link. */
    /**
     * Google and YouTube are asked with Chrome's plain name, so his Google
     * account can be signed in inside Bab. He turns it on, knowing Google
     * asks apps not to do this and may still refuse.
     */
    /** Pulling down at the top of a page reloads it. */
    var pullToRefresh: Boolean
        get() = sp.getBoolean("pull_to_refresh", true)
        set(value) = sp.edit().putBoolean("pull_to_refresh", value).apply()

    /** A PDF link opens in Bab's own reader rather than going to Downloads. */
    var pdfInBab: Boolean
        get() = sp.getBoolean("pdf_in_bab", true)
        set(value) = sp.edit().putBoolean("pdf_in_bab", value).apply()

    /** Said once, the first time he asks a site for its desktop layout. */
    var desktopTold: Boolean
        get() = sp.getBoolean("desktop_told", false)
        set(value) = sp.edit().putBoolean("desktop_told", value).apply()

    var googleInside: Boolean
        get() = sp.getBoolean("google_inside", true)
        set(value) = sp.edit().putBoolean("google_inside", value).apply()

    var popupGuard: Boolean
        get() = sp.getBoolean("popup_guard", true)
        set(value) = sp.edit().putBoolean("popup_guard", value).apply()

    /** On from the first launch: a shield he has to find is a shield he does not have. */
    var adsEnabled: Boolean
        get() = sp.getBoolean("ads", true)
        set(value) = sp.edit().putBoolean("ads", value).apply()

    /** Everything the shield has stopped since Bab was installed. */
    var adsBlockedTotal: Long
        get() = sp.getLong("ads_blocked", 0L)
        set(value) = sp.edit().putLong("ads_blocked", value).apply()

    /** Sites where he turned blocking off; keyed by host. */
    fun adsOffFor(host: String): Boolean = sp.getStringSet("ads_off", emptySet())?.contains(host) ?: false

    /** Every site he switched the shield off for. */
    fun adsOffForSet(): Set<String> = HashSet(sp.getStringSet("ads_off", emptySet()) ?: emptySet())

    fun setAdsOffFor(host: String, off: Boolean) {
        val now = HashSet(sp.getStringSet("ads_off", emptySet()) ?: emptySet())
        if (off) now.add(host) else now.remove(host)
        sp.edit().putStringSet("ads_off", now).apply()
    }

    /** 0 means Bab decides; anything else is a fixed number he chose. */
    var connections: Int
        get() = sp.getInt("connections", 0)
        set(value) = sp.edit().putInt("connections", value).apply()

    /** How many downloads may run at once. */
    var maxConcurrent: Int
        get() = sp.getInt("max_concurrent", 2)
        set(value) = sp.edit().putInt("max_concurrent", value.coerceIn(1, 4)).apply()

    /**
     * A link from a page shown as on a computer opens as on a computer too,
     * on any site, without saving that choice for the site it goes to.
     */
    /** A video playing in a tab he leaves goes on in a small window in a corner. */
    var miniPlayer: Boolean
        get() = sp.getBoolean("mini_player", true)
        set(value) = sp.edit().putBoolean("mini_player", value).apply()

    /** The phone stays awake while a download is moving. */
    var keepAwake: Boolean
        get() = sp.getBoolean("keep_awake", false)
        set(value) = sp.edit().putBoolean("keep_awake", value).apply()

    /** Downloads go slower while he is browsing in Bab: the ceiling in KB/s, 0 for off. */
    var browsingSpeedKb: Int
        get() = sp.getInt("browsing_speed_kb", 0)
        set(value) = sp.edit().putInt("browsing_speed_kb", value).apply()

    var carryDesktop: Boolean
        get() = sp.getBoolean("carry_desktop", false)
        set(value) = sp.edit().putBoolean("carry_desktop", value).apply()

    /** Finished downloads leave the list at once; their files stay. */
    var removeFinished: Boolean
        get() = sp.getBoolean("remove_finished", false)
        set(value) = sp.edit().putBoolean("remove_finished", value).apply()

    /** When Bab opens with a file link on the clipboard, it offers to download it. */
    var clipboardLinks: Boolean
        get() = sp.getBoolean("clipboard_links", false)
        set(value) = sp.edit().putBoolean("clipboard_links", value).apply()

    /** The last copied link Bab offered, so the same one is not offered twice. */
    var clipboardOffered: String
        get() = sp.getString("clipboard_offered", "") ?: ""
        set(value) = sp.edit().putString("clipboard_offered", value).apply()

    /** The ceiling for all downloads together, in KB per second; 0 means none. */
    var maxSpeedKb: Int
        get() = sp.getInt("max_speed_kb", 0)
        set(value) = sp.edit().putInt("max_speed_kb", value.coerceAtLeast(0)).apply()

    /** The bar's extra buttons, as [BarActions] keys; empty is the bar as it always was. */
    var barButtons: String
        get() = sp.getString("bar_buttons", "") ?: ""
        set(value) = sp.edit().putString("bar_buttons", value).apply()

    /** What a swipe up / down on the bar does; empty is nothing, as before. */
    var swipeUpAction: String
        get() = sp.getString("swipe_up_action", "") ?: ""
        set(value) = sp.edit().putString("swipe_up_action", value).apply()

    var swipeDownAction: String
        get() = sp.getString("swipe_down_action", "") ?: ""
        set(value) = sp.edit().putString("swipe_down_action", value).apply()

    /** The bar shows the page's title instead of the site's name. */
    var barShowsTitle: Boolean
        get() = sp.getBoolean("bar_shows_title", false)
        set(value) = sp.edit().putBoolean("bar_shows_title", value).apply()

    /** Shortcuts on the tabs screen, as [BarActions] keys. */
    var tabShortcuts: String
        get() = sp.getString("tab_shortcuts", "") ?: ""
        set(value) = sp.edit().putString("tab_shortcuts", value).apply()

    /** Pulling the bar up bends it and offers a new tab on a + above it. */
    var pullForNewTab: Boolean
        get() = sp.getBoolean("pull_for_new_tab", true)
        set(value) = sp.edit().putBoolean("pull_for_new_tab", value).apply()

    /** Bab's own animations end at once and the bar does not buzz. */
    var reduceMotion: Boolean
        get() = sp.getBoolean("reduce_motion", false)
        set(value) = sp.edit().putBoolean("reduce_motion", value).apply()

    /** [reduceMotion], false before Prefs is ready (a test, an early view). */
    fun reduceMotionSafe(): Boolean = ::sp.isInitialized && reduceMotion

    /** A ceiling for one file alone, in KB per second; 0 means only the general one. */
    fun jobSpeedKb(id: Long): Int = if (!::sp.isInitialized) 0 else sp.getInt("job_speed_" + id, 0)

    fun setJobSpeedKb(id: Long, kb: Int) {
        if (kb <= 0) sp.edit().remove("job_speed_" + id).apply()
        else sp.edit().putInt("job_speed_" + id, kb).apply()
    }

    /** A folder he picked for saved files; empty means Downloads/Bab. */
    var saveFolder: String
        get() = sp.getString("save_folder", "") ?: ""
        set(value) = sp.edit().putString("save_folder", value).apply()

    /**
     * How big the clock on the new-tab page is, in sp.
     *
     * The ceiling is far above where it started: he pointed at the mockup's
     * clock and his own page read smaller than it, so the slider goes up to a
     * size that fills the width, and the clock shrinks itself rather than run
     * off the edge. A stored size from an older build is kept as it was.
     */
    var clockSize: Int
        get() = sp.getInt("clock_size", 128)
        set(value) = sp.edit().putInt("clock_size", value.coerceIn(44, 240)).apply()

    /** Which face the clock uses, 0 to 3. */
    var clockStyle: Int
        get() = sp.getInt("clock_style", 0)
        set(value) = sp.edit().putInt("clock_style", value.coerceIn(0, 3)).apply()

    /** False means a 12 hour clock, which is what he asked for. */
    /** The clock in the colours of the sky at this hour, rather than the fixed sunset. */
    var clockSky: Boolean
        get() = sp.getBoolean("clock_sky", true)
        set(value) = sp.edit().putBoolean("clock_sky", value).apply()

    var clock24: Boolean
        get() = sp.getBoolean("clock_24", false)
        set(value) = sp.edit().putBoolean("clock_24", value).apply()

    /** The sites he put on the new-tab page, one address per line. */
    /** How many tiles fit in a row: 3, 4 or 5. */
    var tileColumns: Int
        get() = sp.getInt("tile_columns", 4)
        set(value) = sp.edit().putInt("tile_columns", value.coerceIn(3, 5)).apply()

    /** How far the clock sits from where it starts, in dp, when he moves it. */
    var clockOffset: Int
        get() = sp.getInt("clock_offset", 0)
        set(value) = sp.edit().putInt("clock_offset", value).apply()

    var shortcuts: String
        get() = sp.getString("shortcuts", "") ?: ""
        set(value) = sp.edit().putString("shortcuts", value).apply()

    /** Whether the new-tab page shows the clock widget. */
    var showClock: Boolean
        get() = sp.getBoolean("show_clock", true)
        set(value) = sp.edit().putBoolean("show_clock", value).apply()

    /** How a tab is drawn, one of TabStyles. */
    var tabStyle: Int
        get() = sp.getInt("tab_style", TabStyles.CHIP)
        set(value) = sp.edit().putInt("tab_style", value).apply()

    /** When Bab last asked GitHub for a newer build. */
    var updateCheckedAt: Long
        get() = sp.getLong("update_checked_at", 0L)
        set(value) = sp.edit().putLong("update_checked_at", value).apply()

    /** Tabs left alone for half an hour let their page go. */
    var sleepTabs: Boolean
        get() = sp.getBoolean("sleep_tabs", true)
        set(value) = sp.edit().putBoolean("sleep_tabs", value).apply()

    /** http:// links are tried over https first. */
    /** YouTube without comments, and the videos after the player as a grid. */
    var youtubeLayout: Boolean
        get() = sp.getBoolean("youtube_layout", true)
        set(value) = sp.edit().putBoolean("youtube_layout", value).apply()

    var httpsFirst: Boolean
        get() = sp.getBoolean("https_first", true)
        set(value) = sp.edit().putBoolean("https_first", value).apply()

    /** Sites found to have no working https. */
    val httpOnlyHosts: Set<String>
        get() = sp.getStringSet("http_only_hosts", emptySet())?.toSet() ?: emptySet()

    fun addHttpOnly(host: String) {
        if (host.isEmpty()) return
        val next = (httpOnlyHosts + host).toList().takeLast(500).toSet()
        sp.edit().putStringSet("http_only_hosts", next).apply()
    }

    /**
     * Ask before a site is opened without https (HTTPS-Only). Off: a site
     * with no https opens over http by itself, as it always did.
     */
    var httpsAsk: Boolean
        get() = sp.getBoolean("https_ask", false)
        set(value) = sp.edit().putBoolean("https_ask", value).apply()

    fun clearHttpOnly() {
        sp.edit().remove("http_only_hosts").apply()
    }

    /** The consent boxes of the common cookie tools are hidden. */
    var hideCookieBanners: Boolean
        get() = sp.getBoolean("hide_cookie_banners", true)
        set(value) = sp.edit().putBoolean("hide_cookie_banners", value).apply()

    /** How the reader looks; see ReaderLook. */
    var readerLook: Int
        get() = sp.getInt("reader_look", ReaderLook.FOLLOW)
        set(value) = sp.edit().putInt("reader_look", ReaderLook.clamp(value)).apply()

    var readerSize: Int
        get() = sp.getInt("reader_size", 18)
        set(value) = sp.edit().putInt("reader_size", value.coerceIn(12, 30)).apply()

    /** Page text size in percent, 50 to 200. Every page opens at this size. */
    var textZoom: Int
        get() = sp.getInt("text_zoom", 100).coerceIn(50, 200)
        set(value) = sp.edit().putInt("text_zoom", value.coerceIn(50, 200)).apply()

    /**
     * A download question is not state to keep. An older build could leave one
     * behind; this wipes anything of that shape so the next launch is clean.
     */
    fun clearStoredPrompt(context: Context) {
        try {
            val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            val editor = prefs.edit()
            listOf(
                "pending_download", "download_pending", "download_prompt",
                "prompt_url", "prompt_name", "pending_prompt"
            ).forEach { key -> editor.remove(key) }
            editor.apply()
        } catch (e: Throwable) {
            // Nothing to clear.
        }
    }

    /** Whether Bab asks before saving a file. On unless he turns it off. */
    var askBeforeDownload: Boolean
        get() = sp.getBoolean("ask_before_download", true)
        set(value) = sp.edit().putBoolean("ask_before_download", value).apply()

    /**
     * Addresses Bab has finished a download from. Kept beside the download list
     * so the question is never asked twice for the same file, even after the
     * rows have been cleared.
     */
    fun rememberFinished(url: String) {
        val key = SavedFile.comparable(url)
        if (key.isEmpty()) return
        try {
            val known = LinkedHashSet(sp.getStringSet("finished_urls", emptySet()) ?: emptySet())
            known.remove(key)
            known.add(key)
            // Only the recent ones matter, and a set that grows for ever is a leak.
            val trimmed = if (known.size > 300) {
                LinkedHashSet(known.toList().takeLast(300))
            } else {
                known
            }
            sp.edit().putStringSet("finished_urls", trimmed).apply()
        } catch (e: Throwable) {
            // Remembering is a convenience; never fail a download over it.
        }
    }

    fun finishedBefore(url: String): Boolean {
        val key = SavedFile.comparable(url)
        if (key.isEmpty()) return false
        return try {
            (sp.getStringSet("finished_urls", emptySet()) ?: emptySet()).contains(key)
        } catch (e: Throwable) {
            false
        }
    }

    /** Connection caps learned from hosts that throttled Bab, "host=cap" lines. */
    var serverCaps: String
        get() = sp.getString("server_caps", "") ?: ""
        set(value) = sp.edit().putString("server_caps", value).apply()

    /** Times he set for downloads to start by themselves, one line each. */
    var schedules: String
        get() = sp.getString("schedules", "") ?: ""
        set(value) = sp.edit().putString("schedules", value).apply()

    /** The name the last page was loaded with, for a pasted link. */
    var pageAgent: String
        get() = sp.getString("page_agent", "") ?: ""
        set(value) = sp.edit().putString("page_agent", value).apply()

    /** Downloads wait for Wi-Fi when this is on. */
    var wifiOnly: Boolean
        get() = sp.getBoolean("wifi_only", false)
        set(value) = sp.edit().putBoolean("wifi_only", value).apply()

    /** Asked once for the notification permission, never nagged. */
    var notificationAsked: Boolean
        get() = sp.getBoolean("notification_asked", false)
        set(value) = sp.edit().putBoolean("notification_asked", value).apply()

    /** True when the last run ended in a crash, so this start is a safe one. */
    var crashedLastRun: Boolean
        get() = sp.getBoolean("crashed_last_run", false)
        set(value) = sp.edit().putBoolean("crashed_last_run", value).apply()

    /** Whether he has already been told, for this site, that sign-in leaves Bab. */
    fun signInNoticeShown(host: String): Boolean =
        sp.getBoolean("signin_notice_" + host, false)

    fun signInNoticeShown(host: String, shown: Boolean) {
        sp.edit().putBoolean("signin_notice_" + host, shown).apply()
    }

    /** Whether Bab is in the phone's Google backup. Off until he turns it on. */
    var cloudBackup: Boolean
        get() = sp.getBoolean("cloud_backup", false)
        set(value) = sp.edit().putBoolean("cloud_backup", value).apply()

    /** Whether saved passwords go with it, when the backup is encrypted. */
    var cloudBackupPasswords: Boolean
        get() = sp.getBoolean("cloud_backup_passwords", true)
        set(value) = sp.edit().putBoolean("cloud_backup_passwords", value).apply()

    /** Copied and shared links lose their tracking tags (see LinkCleaner). Off unless he turns it on. */
    var cleanLinks: Boolean
        get() = sp.getBoolean("clean_links", false)
        set(value) = sp.edit().putBoolean("clean_links", value).apply()

    /** Tabs not opened for this many days close by themselves; 0 is off (see TabAutoClose). */
    var autoCloseTabsDays: Int
        get() = sp.getInt("auto_close_tabs_days", 0)
        set(value) = sp.edit().putInt("auto_close_tabs_days", value).apply()

    /** When each remembered tab was last opened, in the order of lastTabs. */
    var lastTabsSeen: String
        get() = sp.getString("last_tabs_seen", "") ?: ""
        set(value) = sp.edit().putString("last_tabs_seen", value).apply()

    /** How the bookmarks screen looks: BookmarkLook.TILES (the first) or FOLDERS. */
    var bookmarksView: String
        get() = sp.getString("bookmarks_view", BookmarkLook.TILES) ?: BookmarkLook.TILES
        set(value) = sp.edit().putString("bookmarks_view", value).apply()

    /** Bookmark folders he made, kept while they are still empty. */
    var bookmarkFoldersMade: String
        get() = sp.getString("bookmark_folders_made", "") ?: ""
        set(value) = sp.edit().putString("bookmark_folders_made", value).apply()

    /** Open tabs are remembered as a newline separated list of URLs. */
    var lastTabs: String
        get() = sp.getString("last_tabs", "") ?: ""
        set(value) = sp.edit().putString("last_tabs", value).apply()

    /** Ask for the phone's lock before a private tab opens. Off unless he turns it on. */
    var lockPrivate: Boolean
        get() = sp.getBoolean("lock_private", false)
        set(value) = sp.edit().putBoolean("lock_private", value).apply()

    /** Ask for the phone's lock before saved passwords show. Off unless he turns it on. */
    var lockPasswords: Boolean
        get() = sp.getBoolean("lock_passwords", false)
        set(value) = sp.edit().putBoolean("lock_passwords", value).apply()

    /** Clear cookies, site data, cache and history when Bab closes. Off unless he turns it on. */
    var clearOnExit: Boolean
        get() = sp.getBoolean("clear_on_exit", false)
        set(value) = sp.edit().putBoolean("clear_on_exit", value).apply()

    /** The sites "clear when Bab closes" leaves signed in, one per line. */
    var clearOnExitKeep: String
        get() = sp.getString("clear_on_exit_keep", "") ?: ""
        set(value) = sp.edit().putString("clear_on_exit_keep", value).apply()

    /** The version whose "What's new" he has seen; 0 on a phone that never ran Bab. */
    var whatsNewSeen: Int
        get() = sp.getInt("whats_new_seen", 0)
        set(value) = sp.edit().putInt("whats_new_seen", value).apply()

    /** The gesture tour he has seen, by its number, so a new tour shows once. */
    var tourSeen: Int
        get() = sp.getInt("tour_seen", 0)
        set(value) = sp.edit().putInt("tour_seen", value).apply()

    /** The panel's tiles in the order he set; empty is Bab's own order. */
    var quickOrder: List<String>
        get() = (sp.getString("quick_order", "") ?: "").split(',').filter { it.isNotBlank() }
        set(value) = sp.edit().putString("quick_order", value.joinToString(",")).apply()

    /** The panel's tiles he hid. */
    var quickHidden: Set<String>
        get() = (sp.getString("quick_hidden", "") ?: "").split(',').filter { it.isNotBlank() }.toSet()
        set(value) = sp.edit().putString("quick_hidden", value.joinToString(",")).apply()

    /** The clock's look, by name (see ClockLook.THEMES): hours over minutes first. */
    var clockTheme: String
        get() = sp.getString("clock_theme", "stacked") ?: "stacked"
        set(value) = sp.edit().putString("clock_theme", value).apply()

    /** The clock's face, by name (see ClockLook.FACES). */
    var clockFace: String
        get() = sp.getString("clock_face", "round") ?: "round"
        set(value) = sp.edit().putString("clock_face", value).apply()

    /** The clock's colours, by name (see ClockLook.PALETTES). */
    var clockPalette: String
        get() = sp.getString("clock_palette", "ocean") ?: "ocean"
        set(value) = sp.edit().putString("clock_palette", value).apply()

    /** "04" rather than "4". */
    var clockLeadingZero: Boolean
        get() = sp.getBoolean("clock_zero", true)
        set(value) = sp.edit().putBoolean("clock_zero", value).apply()

    /** AM or PM beside a 12 hour clock. */
    var clockAmPm: Boolean
        get() = sp.getBoolean("clock_ampm", true)
        set(value) = sp.edit().putBoolean("clock_ampm", value).apply()

    /** The day and the date under the clock. */
    var clockDate: Boolean
        get() = sp.getBoolean("clock_date", true)
        set(value) = sp.edit().putBoolean("clock_date", value).apply()

    /** The clock in the middle (0) or at the start of the line (1). */
    var clockAlign: Int
        get() = sp.getInt("clock_align", ClockLook.CENTRE)
        set(value) = sp.edit().putInt("clock_align", value).apply()

    /**
     * He asked for a 12 hour clock. A phone that once switched to 24 hours is
     * put back once; after that the 12h / 24h choice is his again.
     */
    fun twelveHoursOnce() {
        if (sp.getBoolean("clock_12_once", false)) return
        sp.edit().putBoolean("clock_24", false).putBoolean("clock_12_once", true).apply()
    }

    /** Ask the search engine for suggestions while he types, as Google's own box does. */
    var searchSuggestions: Boolean
        get() = sp.getBoolean("search_suggestions", true)
        set(value) = sp.edit().putBoolean("search_suggestions", value).apply()

    /** How the tabs screen looks, one of TabScreens; the grid unless he picks another. */
    var tabsLook: Int
        get() = TabScreens.clamp(sp.getInt("tabs_look", TabScreens.GRID))
        set(value) = sp.edit().putInt("tabs_look", TabScreens.clamp(value)).apply()

    /** Bab's own words: the phone's language (0), English (1) or Arabic (2). */
    var language: Int
        get() = sp.getInt("language", Lang.PHONE).coerceIn(0, 2)
        set(value) = sp.edit().putInt("language", value.coerceIn(0, 2)).apply()
}
