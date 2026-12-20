package com.islamws.bab

/**
 * The two identities Bab can wear. The desktop one is a real Chrome on Windows
 * string, not the Android one with a word removed, because sites check for the
 * platform before they check anything else.
 */
object UserAgents {

    fun chromeVersion(mobileUa: String): String =
        Regex("Chrome/[0-9.]+").find(mobileUa)?.value ?: "Chrome/120.0.0.0"

    fun desktop(mobileUa: String): String =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            chromeVersion(mobileUa) + " Safari/537.36"

    fun isDesktop(ua: String): Boolean =
        ua.contains("Windows NT") || ua.contains("Macintosh") || ua.contains("X11; Linux")

    /**
     * The WebView's own name as Chrome itself would send it: without the "wv"
     * mark and the "Version/4.0" word that say "an app's WebView". This is the
     * name another browser asks with when a link is pasted into it.
     */
    /** Google's and YouTube's own sites, where his account signs in. */
    fun isGoogleSite(host: String): Boolean {
        val h = host.lowercase().removePrefix("www.")
        if (h.isEmpty()) return false
        val family = listOf("youtube.com", "youtu.be", "google.com", "gmail.com", "youtube-nocookie.com")
        if (family.any { h == it || h.endsWith(".$it") }) return true
        // google.com.eg, accounts.google.de and the rest.
        return Regex("(^|\\.)google\\.[a-z]{2,3}(\\.[a-z]{2})?$").containsMatchIn(h)
    }

    /**
     * What the page is told about the browser it is talking to, built from the
     * name Bab is sending rather than from a list of brands written down here.
     *
     * The name and the client hints have to agree: a Windows Chrome name with
     * Android hints under it is exactly the mismatch a page checks for, so the
     * hints are made from the same version, and the platform follows the name.
     */
    fun clientHints(ua: String, desktop: Boolean, platformVersion: String, model: String): String {
        val full = chromeVersion(ua).substringAfter('/', "120.0.0.0").ifBlank { "120.0.0.0" }
        val major = full.substringBefore('.')
        val platform = if (desktop) "Windows" else "Android"
        val bits = if (desktop) "64" else ""
        val brands = "[{brand:'Chromium',version:'" + major + "'},{brand:'Google Chrome',version:'" + major +
            "'},{brand:'Not.A/Brand',version:'24'}]"
        val fullList = "[{brand:'Chromium',version:'" + full + "'},{brand:'Google Chrome',version:'" + full +
            "'},{brand:'Not.A/Brand',version:'24.0.0.0'}]"
        val high = "{architecture:'" + (if (desktop) "x86" else "arm") + "',bitness:'" + bits +
            "',brands:" + brands + ",fullVersionList:" + fullList + ",mobile:" + desktop.not() +
            // A desktop hint has no model: the name it matches has no phone in it.
            ",model:'" + (if (desktop) "" else model.replace("'", "")) + "',platform:'" + platform +
            "',platformVersion:'" + platformVersion + "',uaFullVersion:'" + full + "',wow64:false}"
        return "(function(){try{" +
            "var high=" + high + ";" +
            "var data={brands:high.brands,mobile:high.mobile,platform:high.platform," +
            "getHighEntropyValues:function(){return Promise.resolve(high);}," +
            "toJSON:function(){return {brands:high.brands,mobile:high.mobile,platform:high.platform};}};" +
            "Object.defineProperty(navigator,'userAgentData',{configurable:true,get:function(){return data;}});" +
            "}catch(e){}})();"
    }

    fun plainBrowser(ua: String): String =
        ua.replace(Regex(";\\s*wv\\)"), ")")
            .replace(Regex("\\s*Version/[0-9.]+"), "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
}
