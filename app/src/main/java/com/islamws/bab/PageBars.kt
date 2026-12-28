package com.islamws.bab

/**
 * The colour of a page at its top and bottom edges, so the status bar and
 * the navigation bar can wear it instead of a plain band. The page is asked
 * what is drawn just under each edge, and the first solid background from
 * that element up to the page itself is the colour.
 */
object PageBars {

    const val JS = """(function(){try{
function solid(bg){return !!bg&&bg!=='transparent'&&!/^rgba\([^)]*,\s*0(\.0+)?\)${'$'}/.test(bg);}
function at(y){var w=window.innerWidth;var el=document.elementFromPoint(w*0.5,y);
while(el){var bg=getComputedStyle(el).backgroundColor;if(solid(bg)){return bg;}el=el.parentElement;}
var b=document.body&&getComputedStyle(document.body).backgroundColor;if(solid(b)){return b;}
var r=getComputedStyle(document.documentElement).backgroundColor;return solid(r)?r:'rgb(255, 255, 255)';}
var h=window.innerHeight;if(!h){return '';}
return at(2)+'|'+at(h-2);}catch(e){return '';}})()"""

    /** "rgb(…)|rgb(…)" as the top and bottom colours; nulls for anything unreadable. */
    fun parse(result: String?): Pair<Int?, Int?> {
        val parts = result?.split('|') ?: return null to null
        if (parts.size != 2) return null to null
        return BottomStrip.parse(parts[0]) to BottomStrip.parse(parts[1])
    }

    /** True when dark icons read better on [color] than light ones. */
    fun isLight(color: Int): Boolean {
        val l = 0.299 * ((color shr 16) and 0xFF) + 0.587 * ((color shr 8) and 0xFF) + 0.114 * (color and 0xFF)
        return l > 160
    }
}
