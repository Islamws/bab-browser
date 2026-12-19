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
  // The element silenced for an ad, and what it said about being muted before,
  // so the real video is never left playing silent.
  var silenced = null;
  var wasMuted = false;
  // Which ad is playing, and how hard that one ad has been pushed. The player
  // reuses one element for a whole ad break, so the count belongs to the ad,
  // not to the break: the fourth ad of a break is still jumped, and the next ad
  // starts again from nothing.
  var adNow = "";
  var lastTime = 0;
  var jumps = 0;
  var tryingSince = 0;
  // An ad that will not jump is left alone rather than asked every half second
  // for ever. Waiting for an ad to load is not a try, so a slow one is not
  // abandoned before it has a length to jump to.
  var GIVE_UP_MS = 6000;
  var MAX_JUMPS = 3;
  function giveBackSound() {
    if (!silenced) { return; }
    try { silenced.muted = wasMuted; } catch (e) {}
    silenced = null;
    wasMuted = false;
    adNow = "";
    lastTime = 0;
    jumps = 0;
    tryingSince = 0;
  }
  // What tells one ad from the next when the player keeps the same element.
  function adName(v) {
    var src = "";
    try { src = v.currentSrc || v.src || ""; } catch (e) {}
    var len = "live";
    try { if (isFinite(v.duration)) { len = String(Math.round(v.duration * 10)); } } catch (e) {}
    return src + "|" + len;
  }
  setInterval(function () {
    put();
    var playing = document.querySelector('.ad-showing, .ad-interrupting');
    if (!playing) { giveBackSound(); return; }
    var skip = document.querySelector('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button');
    if (skip) { skip.click(); }
    var v = playing.querySelector('video');
    if (!v) { giveBackSound(); return; }
    if (silenced !== v) {
      giveBackSound();
      silenced = v;
      wasMuted = v.muted === true;
      try { v.muted = true; } catch (e) {}
    }
    // A new ad in the same player: a new source, a new length, or the media
    // starting again from the top.
    var now = 0;
    try { now = v.currentTime || 0; } catch (e) {}
    var name = adName(v);
    if (name !== adNow || now + 2 < lastTime) {
      adNow = name;
      jumps = 0;
      tryingSince = Date.now();
    }
    lastTime = now;
    if (jumps >= MAX_JUMPS) { return; }
    if (tryingSince > 0 && Date.now() - tryingSince > GIVE_UP_MS) { return; }
    try {
      var end = v.duration;
      // A live stream has no end, and an ad that has not loaded far enough has
      // no length yet or nothing it will seek in.
      if (!isFinite(end) || end <= 0) { return; }
      if (!v.seekable || v.seekable.length < 1) { return; }
      v.currentTime = end;
      jumps++;
    } catch (e) {}
  }, 500);
})();
""".trimIndent()
}
