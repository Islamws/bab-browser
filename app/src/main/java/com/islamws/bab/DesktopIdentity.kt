package com.islamws.bab

/**
 * What a page is told about the machine when he asks for the desktop layout.
 *
 * Desktop mode used to change the name and the width and leave everything else
 * saying "phone": the user agent said Windows while navigator.platform said
 * Linux, the screen said 360 pixels while the layout was 1280, and the pointer
 * said "no hover" while the stylesheet expected a mouse. A page that reads any
 * of those takes a branch whose markup it never built, which is how a page ends
 * up blank or throwing on a node that is not there.
 *
 * So the signals are made to agree: the platform is the one the name claims,
 * the screen is the size the page is actually laid out at, and the pointer
 * answers what a laptop answers. None of this invents a capability. It stops
 * the browser contradicting itself.
 *
 * The one thing that cannot be changed from inside a page is a CSS media query:
 * a stylesheet that hides its content behind `@media (hover: hover)` is decided
 * by the engine, not by script, and no WebView on a touch screen will match it.
 * That is the honest limit of the mode, and it is why the blank-page card
 * offers the real browser.
 */
object DesktopIdentity {

    /** The platform a Windows Chrome reports. */
    const val PLATFORM = "Win32"

    /** The pointer queries a laptop answers true or false, keyed without spaces. */
    val POINTER: Map<String, Boolean> = linkedMapOf(
        "hover:hover" to true,
        "any-hover:hover" to true,
        "pointer:fine" to true,
        "any-pointer:fine" to true,
        "hover:none" to false,
        "any-hover:none" to false,
        "pointer:coarse" to false,
        "any-pointer:coarse" to false
    )

    private fun pointerJson(): String =
        POINTER.entries.joinToString(",", "{", "}") { (key, value) -> "\"" + key + "\":" + value }

    /**
     * The identity, as one script. The screen is read from the layout rather
     * than written down, so it stays true even on a page that sets its own
     * width, and the pointer answers only ever change what a query reports,
     * never what the page can do.
     */
    val JS: String = """
        (function () {
          function define(obj, name, get) {
            try { Object.defineProperty(obj, name, { configurable: true, get: get }); } catch (e) {}
          }
          define(navigator, 'platform', function () { return '$PLATFORM'; });
          try {
            var s = window.screen;
            define(s, 'width', function () { return Math.round(window.innerWidth) || 1280; });
            define(s, 'availWidth', function () { return Math.round(window.innerWidth) || 1280; });
            define(s, 'height', function () { return Math.round(window.innerHeight) || 720; });
            define(s, 'availHeight', function () { return Math.round(window.innerHeight) || 720; });
          } catch (e) {}
          var answers = ${pointerJson()};
          var real = window.matchMedia ? window.matchMedia.bind(window) : null;
          if (!real) { return; }
          window.matchMedia = function (query) {
            var key = String(query || '').toLowerCase().replace(/\s+/g, '');
            var answer = answers[key];
            var found = real(query);
            if (answer === undefined) { return found; }
            try {
              Object.defineProperty(found, 'matches', { configurable: true, get: function () { return answer; } });
            } catch (e) {}
            return found;
          };
        })();
    """.trimIndent()
}
