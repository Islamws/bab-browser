package com.islamws.bab

/**
 * The "we use cookies" boxes that cover half a page, hidden.
 *
 * Only the boxes of the consent tools most sites use are named here, by the
 * ids and classes those tools give them, so nothing else on a page is
 * touched. Hiding a box answers nothing: the site sees no choice, which is
 * what it sees when the box is closed. A few of these tools also stop the
 * page from scrolling while their box is up; where one of them is on the
 * page, the scrolling is given back.
 */
object CookieBanners {

    val SELECTORS = listOf(
        "#onetrust-consent-sdk", "#onetrust-banner-sdk",
        "#CybotCookiebotDialog", "#CybotCookiebotDialogBodyUnderlay",
        ".fc-consent-root", "#qc-cmp2-container", "#didomi-host", "#didomi-popup",
        "#usercentrics-root", "#truste-consent-track", ".truste_overlay", ".truste_box_overlay",
        ".osano-cm-window", ".osano-cm-dialog", "#cmpbox", "#cmpbox2", ".cmpboxBG",
        "#cookie-law-info-bar", "#cookie-law-info-again", ".cli-modal-backdrop",
        ".cc-window", ".cc-banner", "#cookie-notice", ".cookie-notice-container",
        "#moove_gdpr_cookie_info_bar", "#gdpr-cookie-message", ".gdpr-cookie-notice",
        "#cookiescript_injected", "#iubenda-cs-banner", ".iubenda-cs-container",
        "#termly-code-snippet-support", "#axeptio_overlay", "#tarteaucitronRoot",
        "#klaro", ".klaro .cookie-notice", "#cookieConsent", "#cookie-consent-banner",
        "[id^=\"sp_message_container_\"]", "#ccc", "#ccc-overlay", "#hs-eu-cookie-confirmation",
        ".cky-consent-container", ".cky-overlay", "#BorlabsCookieBox", "#cmplz-cookiebanner-container"
    )

    val JS: String
        get() {
            val list = SELECTORS.joinToString(",")
            val quoted = SELECTORS.joinToString(",") { "'" + it.replace("'", "\\'") + "'" }
            return """
                (function () {
                  try {
                    var css = '$list{display:none!important;visibility:hidden!important}';
                    function style() {
                      var root = document.head || document.documentElement;
                      if (!root) { return false; }
                      if (document.getElementById('__babCookies')) { return true; }
                      var s = document.createElement('style');
                      s.id = '__babCookies';
                      s.textContent = css;
                      root.appendChild(s);
                      return true;
                    }
                    if (!style()) {
                      var w = new MutationObserver(function () { if (style()) { w.disconnect(); } });
                      w.observe(document, { childList: true, subtree: true });
                    }
                    var names = [$quoted];
                    function free() {
                      try {
                        for (var i = 0; i < names.length; i++) {
                          if (document.querySelector(names[i])) {
                            var els = [document.documentElement, document.body];
                            for (var j = 0; j < els.length; j++) {
                              var el = els[j];
                              if (el && getComputedStyle(el).overflowY === 'hidden') {
                                el.style.setProperty('overflow', 'auto', 'important');
                              }
                            }
                            return;
                          }
                        }
                      } catch (e) {}
                    }
                    document.addEventListener('DOMContentLoaded', function () {
                      free(); setTimeout(free, 1500); setTimeout(free, 4000);
                    });
                  } catch (e) {}
                })();
            """.trimIndent()
        }
}
