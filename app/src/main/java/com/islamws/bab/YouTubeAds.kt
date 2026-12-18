package com.islamws.bab

/**
 * YouTube's own ads, which no list can block by address: they come from the
 * same host and in the same answers as the video. So, as uBlock Origin does,
 * the page is given a script at its very start that takes the ad entries out
 * of the player's answers before the player reads them, hides the ad slots
 * in the feed and around the video, and, should an ad still begin, skips it.
 *
 * It runs only on YouTube's own pages (and the player YouTube embeds in other
 * sites), only while the shield is on and not turned off for YouTube.
 */
object YouTubeAds {

    /** The pages it is added to; YouTube's embedded player is one of them. */
    val ORIGINS: Set<String> = setOf(
        "https://www.youtube.com",
        "https://m.youtube.com",
        "https://youtube.com",
        "https://music.youtube.com",
        "https://www.youtube-nocookie.com"
    )

    /** The host the shield's per-site switch knows YouTube by. */
    const val HOST = "youtube.com"

    /** The parts of a player answer that are ads and nothing else. */
    val AD_KEYS = listOf("adPlacements", "adSlots", "playerAds", "adBreakHeartbeatParams", "adBreakParams")

    private val HIDE = listOf(
        "#masthead-ad", "ytd-ad-slot-renderer", "ytd-in-feed-ad-layout-renderer",
        "ytd-banner-promo-renderer", "ytd-promoted-sparkles-web-renderer", "ytd-promoted-video-renderer",
        "ytd-display-ad-renderer", "ytd-companion-slot-renderer", "ytd-action-companion-ad-renderer",
        "ytd-player-legacy-desktop-watch-ads-renderer", "ytd-statement-banner-renderer",
        "ytd-engagement-panel-section-list-renderer[target-id=\"engagement-panel-ads\"]",
        "ytd-rich-item-renderer:has(ytd-ad-slot-renderer)",
        "ytd-search-pyv-renderer", "ytd-merch-shelf-renderer",
        "ytm-promoted-sparkles-web-renderer", "ytm-promoted-video-renderer", "ytm-companion-ad-renderer",
        "ytm-promoted-sparkles-text-search-renderer", "ytm-ad-slot-renderer", "ad-slot-renderer",
        "ytm-rich-item-renderer:has(ad-slot-renderer)", "ytm-item-section-renderer:has(ad-slot-renderer)",
        ".ytp-ad-overlay-container", ".ytp-ad-message-container", ".ytp-ad-image-overlay"
    )

    private fun jsArray(items: List<String>): String =
        items.joinToString(",", "[", "]") { "'" + it.replace("\\", "\\\\").replace("'", "\\'") + "'" }

    val SCRIPT: String = """
(function () {
  if (window.__babYtAds) { return; }
  window.__babYtAds = 1;
  var KEYS = ${jsArray(AD_KEYS)};
  function prune(o) {
    if (!o || typeof o !== 'object') { return o; }
    try {
      for (var i = 0; i < KEYS.length; i++) { if (KEYS[i] in o) { delete o[KEYS[i]]; } }
      if (o.playerResponse && typeof o.playerResponse === 'object') { prune(o.playerResponse); }
      if (Array.isArray(o)) {
        for (var j = 0; j < o.length; j++) { if (o[j] && o[j].playerResponse) { prune(o[j].playerResponse); } }
      }
    } catch (e) {}
    return o;
  }
  var parse = JSON.parse;
  JSON.parse = function () { return prune(parse.apply(this, arguments)); };
  if (window.Response && Response.prototype.json) {
    var json = Response.prototype.json;
    Response.prototype.json = function () { return json.apply(this, arguments).then(prune); };
  }
  ['ytInitialPlayerResponse', 'playerResponse'].forEach(function (name) {
    try {
      var held = prune(window[name]);
      Object.defineProperty(window, name, {
        configurable: true,
        get: function () { return held; },
        set: function (v) { held = prune(v); }
      });
    } catch (e) {}
  });
  var css = ${jsArray(HIDE)}.join(',') + '{display:none!important}';
  function put() {
    if (document.getElementById('__babYtHide')) { return true; }
    var root = document.head || document.documentElement;
    if (!root) { return false; }
    var s = document.createElement('style');
    s.id = '__babYtHide';
    s.textContent = css;
    root.appendChild(s);
    return true;
  }
  if (!put()) { document.addEventListener('DOMContentLoaded', put); }
  setInterval(function () {
    put();
    var playing = document.querySelector('.ad-showing, .ad-interrupting');
    if (!playing) { return; }
    var skip = document.querySelector('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button');
    if (skip) { skip.click(); }
    var v = playing.querySelector('video');
    if (v && isFinite(v.duration) && v.duration > 0) { v.muted = true; v.currentTime = v.duration; }
  }, 500);
})();
""".trimIndent()
}
