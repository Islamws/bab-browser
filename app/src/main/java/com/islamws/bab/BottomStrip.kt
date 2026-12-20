package com.islamws.bab

/**
 * Finding a toolbar a page keeps at the bottom of the screen, and its colour.
 *
 * The page is asked what sits just above the bottom edge at three points
 * across. If that belongs to something fixed or sticky, full width, short and
 * touching the bottom, it is a toolbar the pill would cover, and its colour is
 * the first solid background found from the touched element up to it.
 */
object BottomStrip {

    const val JS = """(function(){try{
function solid(bg){return !!bg&&bg!=='transparent'&&!/^rgba\([^)]*,\s*0(\.0+)?\)${'$'}/.test(bg);}
var h=window.innerHeight,w=window.innerWidth;if(!h||!w){return '';}
var xs=[w*0.5,w*0.2,w*0.8];
for(var i=0;i<xs.length;i++){
var el=document.elementFromPoint(xs[i],h-24);var fixed=null;var n=el;
while(n&&n!==document.documentElement&&n!==document.body){var cs=getComputedStyle(n);
if(cs.position==='fixed'||cs.position==='sticky'){fixed=n;break;}n=n.parentElement;}
if(!fixed){continue;}
var r=fixed.getBoundingClientRect();
if(r.bottom<h-4||r.height>h*0.3||r.width<w*0.6){continue;}
var c=el;while(c){var bg=getComputedStyle(c).backgroundColor;
if(solid(bg)){return bg;}
if(c===fixed){break;}c=c.parentElement;}
var body=getComputedStyle(document.body).backgroundColor;if(solid(body)){return body;}
var root=getComputedStyle(document.documentElement).backgroundColor;return solid(root)?root:'rgb(255, 255, 255)';}
return '';}catch(e){return '';}})()"""

    /** "rgb(1, 2, 3)" or "rgba(1, 2, 3, 0.9)" as an opaque colour; null for nothing or see-through. */
    fun parse(css: String?): Int? {
        val text = css?.trim() ?: return null
        val match = Regex("^rgba?\\(([^)]*)\\)$").find(text) ?: return null
        val parts = match.groupValues[1].split(',', ' ', '/').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size < 3) return null
        val r = parts[0].toFloatOrNull() ?: return null
        val g = parts[1].toFloatOrNull() ?: return null
        val b = parts[2].toFloatOrNull() ?: return null
        val a = parts.getOrNull(3)?.toFloatOrNull() ?: 1f
        if (a < 0.5f) return null
        fun c(v: Float) = v.toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (c(r) shl 16) or (c(g) shl 8) or c(b)
    }
}
