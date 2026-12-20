package com.islamws.bab

/**
 * A page that loaded and drew nothing.
 *
 * Some sites will not run inside an app's own browser: the page arrives, its
 * scripts decide the visitor is in one, and nothing is ever drawn. Bab cannot
 * tell that apart from a page that is merely slow, so this is only ever said
 * after the page has settled, and only when it is empty by every measure at
 * once: it carries scripts, it has no words to read, and it has nothing to look
 * at or press. A page with a picture, a field or a single button is a page with
 * something on it, and Bab stays quiet about it.
 */
object BlankPage {

    /** How many script tags a page needs before "nothing drawn" means a shell. */
    const val MIN_SCRIPTS = 3

    /** Fewer words than this and the page has no text worth reading at all. */
    const val MAX_TEXT = 40

    /** True when a settled page has scripts and nothing else to show. */
    fun looksBlank(scripts: Int, textLength: Int, media: Int, elements: Int): Boolean =
        scripts >= MIN_SCRIPTS && textLength < MAX_TEXT && media == 0 && elements > 0

    /**
     * Counts what the page is made of and changes nothing: words, things to look
     * at or press, elements, script tags. Four numbers, pipe separated, because
     * a page's own script could not care less about the format and the app only
     * has to split a string.
     */
    const val MEASURE_JS: String = """
        (function () {
          try {
            var b = document.body;
            if (!b) { return '0|0|0|0'; }
            var text = (b.innerText || '').replace(/\s+/g, ' ').trim();
            var media = b.querySelectorAll(
              'img,video,canvas,svg,iframe,object,embed,input,button,select,textarea'
            ).length;
            var elements = b.getElementsByTagName('*').length;
            var scripts = document.getElementsByTagName('script').length;
            return scripts + '|' + text.length + '|' + media + '|' + elements;
          } catch (e) {
            return '0|0|0|0';
          }
        })();
    """.trimIndent()
}
