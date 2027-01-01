package com.islamws.bab

/**
 * YouTube's watch page, laid out the way he asked for it: no comments at all,
 * and the videos that come after the one playing shown as a grid of cards, the
 * way the home page shows them, instead of one narrow column down the side.
 *
 * This is a stylesheet and nothing else. It moves nothing, removes nothing and
 * reads nothing, and every rule is scoped to the watch page, so the home page,
 * search and the player itself are left exactly as YouTube made them. If
 * YouTube renames a part, that rule simply stops matching and the page goes
 * back to looking like YouTube: a stylesheet cannot leave a half-built page
 * behind the way a script that moves elements around can.
 *
 * It runs only on YouTube's own pages, and only while he has it switched on.
 */
object YouTubeLayout {

    /** The pages it is added to: the same ones the shield knows YouTube by. */
    val ORIGINS: Set<String> = YouTubeAds.ORIGINS

    /** The host the setting knows YouTube by. */
    const val HOST = YouTubeAds.HOST

    /**
     * What is hidden: the comments and the doorway to them, on the watch page
     * only, in both the desktop and the phone layout.
     */
    val HIDE: List<String> = listOf(
        "ytd-watch-flexy ytd-comments",
        "ytd-watch-flexy ytd-comments-header-renderer",
        "ytd-watch-flexy ytd-comment-thread-renderer",
        "ytd-watch-flexy #comments",
        "ytm-watch ytm-comments",
        "ytm-watch ytm-comments-entry-point-header-renderer",
        "ytm-watch ytm-comment-thread-renderer"
    )

    /**
     * The grid: the videos after the player, as cards rather than rows. The
     * columns are counted by the browser from a minimum card width, so the
     * same rules work on a phone and on a wide screen.
     */
    val GRID: String = """
        ytd-watch-flexy ytd-watch-next-secondary-results-renderer #items {
          display: grid !important;
          grid-template-columns: repeat(auto-fill, minmax(230px, 1fr)) !important;
          gap: 14px !important;
          align-items: start !important;
        }
        ytd-watch-flexy ytd-watch-next-secondary-results-renderer ytd-compact-video-renderer {
          display: block !important;
          width: auto !important;
          min-width: 0 !important;
          margin: 0 !important;
        }
        ytd-watch-flexy ytd-watch-next-secondary-results-renderer ytd-compact-video-renderer #dismissible {
          display: block !important;
        }
        ytd-watch-flexy ytd-watch-next-secondary-results-renderer ytd-thumbnail {
          width: 100% !important;
          min-width: 0 !important;
        }
        ytd-watch-flexy ytd-watch-next-secondary-results-renderer .details {
          margin: 8px 0 0 0 !important;
          padding: 0 !important;
        }
        ytm-watch ytm-item-section-renderer[section-identifier="related-items"] #contents {
          display: grid !important;
          grid-template-columns: 1fr 1fr !important;
          gap: 10px !important;
          align-items: start !important;
        }
    """.trimIndent()

    /** Whether the sheet belongs on this site at all. */
    fun shouldApply(host: String, enabled: Boolean): Boolean {
        if (!enabled) return false
        val clean = host.lowercase().removePrefix("www.").trim()
        if (clean.isEmpty()) return false
        return clean == HOST || clean.endsWith("." + HOST)
    }

    /** The whole stylesheet, comments first and the grid after it. */
    fun css(): String = HIDE.joinToString(",") + "{display:none!important}\n" + GRID

    private fun jsString(text: String): String =
        "'" + text.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "\\n") + "'"

    val SCRIPT: String = """
        (function () {
          if (window.__babYtLayout) { return; }
          window.__babYtLayout = 1;
          var css = ${jsString(css())};
          function put() {
            if (document.getElementById('__babYtLayout')) { return true; }
            var root = document.head || document.documentElement;
            if (!root) { return false; }
            var s = document.createElement('style');
            s.id = '__babYtLayout';
            s.textContent = css;
            root.appendChild(s);
            return true;
          }
          if (!put()) { document.addEventListener('DOMContentLoaded', put); }
          // YouTube rebuilds parts of its page as it goes, and a rebuild can
          // take the sheet with it. It is put back, and nothing else is done.
          try {
            var watch = new MutationObserver(function () { put(); });
            watch.observe(document.documentElement, { childList: true });
          } catch (e) {}
        })();
    """.trimIndent()
}
