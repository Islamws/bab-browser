package com.islamws.bab

import android.app.Activity

/**
 * "What's new": shown once after Bab is updated to a version that added
 * something, and any time from Settings › About.
 */
object WhatsNew {

    /** Raised with each release that has something to tell. */
    const val VERSION = 1

    val items = listOf(
        "Spaces" to "Keep tabs in groups like Work or Films, each with its colour. A space can have its own sign-ins. Tabs screen › + Space.",
        "Add to Home screen" to "Any site as an app: its own icon, its own window in Recents, no address bar. Panel › Add to Home.",
        "Save offline" to "Keep a page, pictures and all, to read with no connection. Panel › Save offline, then Offline pages.",
        "Full-page screenshot" to "The whole page, top to bottom, in one picture in Downloads/Bab/Screenshots.",
        "Listen" to "Bab reads the page out loud, Arabic or English, and carries on while you do something else.",
        "Voice search" to "The microphone in the address bar.",
        "Fingerprint lock" to "For private tabs and saved passwords. Settings › Privacy.",
        "Clear when Bab closes" to "Cookies, site data, cache and history, except the sites you keep. Off unless you turn it on.",
        "Site permissions" to "Which site has your camera, microphone or location, and take it back. Settings › Privacy.",
        "Text size for one site" to "Panel › Text here. Every other site keeps the usual size.",
        "Already-open tabs" to "Typing a page that is open in another tab takes you to it.",
        "PDF reader" to "Go to a page by its number, and search the words (Android 15 and later).",
        "Markdown files" to ".md files open formatted, in Bab's colours.",
        "Gesture guide" to "A short tour of the bar at the bottom. Settings › About plays it again."
    )

    /** Due when this phone has not seen this version's list yet. */
    fun due(): Boolean = Prefs.whatsNewSeen < VERSION

    fun show(activity: Activity, then: () -> Unit = {}) {
        Prefs.whatsNewSeen = VERSION
        val sheet = Panel.sheet(activity)
        sheet.bigTitle("What's new in Bab")
        sheet.title("Bab " + BuildConfig.VERSION_NAME)
        items.forEach { (title, text) -> sheet.row(title, sub = text) {} }
        sheet.row("Take the gesture guide", sub = "A minute on the bar at the bottom") {
            Prefs.tourSeen = 0
            then()
        }
        sheet.show()
    }
}
