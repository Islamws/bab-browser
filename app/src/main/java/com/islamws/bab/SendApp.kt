package com.islamws.bab

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/**
 * "Send to app": the page's link goes straight to the one app he picked, such
 * as a downloader, with one tap. The first time he picks it from the apps that
 * take a shared link; Bab remembers it, and Settings changes it. Nothing else
 * is sent but the address, exactly as the system's own Share does.
 */
object SendApp {

    /** An app that takes a shared link: its name and the screen that receives it. */
    class Target(val label: String, val component: ComponentName)

    fun intentFor(url: String, component: ComponentName?): Intent {
        val intent = Intent(Intent.ACTION_SEND)
        intent.type = "text/plain"
        intent.putExtra(Intent.EXTRA_TEXT, url)
        if (component != null) intent.component = component
        return intent
    }

    /** What is kept in Prefs: "package/class", or nothing. */
    fun encode(component: ComponentName): String = component.flattenToString()

    fun decode(saved: String?): ComponentName? =
        if (saved.isNullOrBlank()) null else ComponentName.unflattenFromString(saved)

    /** The apps that take a shared link, Bab itself left out, by name. */
    fun targets(context: Context): List<Target> {
        val pm = context.packageManager
        return try {
            pm.queryIntentActivities(intentFor("https://example.com", null), 0)
                .filter { it.activityInfo.packageName != context.packageName }
                .map { info ->
                    Target(
                        info.loadLabel(pm).toString(),
                        ComponentName(info.activityInfo.packageName, info.activityInfo.name)
                    )
                }
                .distinctBy { it.component }
                .sortedBy { it.label.lowercase() }
        } catch (e: Throwable) {
            emptyList()
        }
    }

    /** The picked app's name, or null when none is picked or it was removed. */
    fun pickedName(context: Context): String? {
        val component = decode(Prefs.sendApp) ?: return null
        return targets(context).firstOrNull { it.component == component }?.label
    }

    /** Sends to the picked app; asks first when there is none or it is gone. */
    fun send(activity: Activity, url: String) {
        val component = decode(Prefs.sendApp)
        if (component != null) {
            try {
                activity.startActivity(intentFor(url, component))
                // Where it went, said out loud: a wrong destination is then
                // visible at the moment it goes wrong, not after it has landed.
                val name = pickedName(activity)
                toast(activity, if (name != null) "Sent to " + name else "Sent")
                return
            } catch (e: Throwable) {
                Prefs.sendApp = null
            }
        }
        pick(activity, afterPick = { target -> start(activity, url, target) })
    }

    private fun start(activity: Activity, url: String, target: Target) {
        try {
            activity.startActivity(intentFor(url, target.component))
            toast(activity, "Sent to " + target.label)
        } catch (e: Throwable) {
            toast(activity, target.label + " could not take the link")
        }
    }

    private fun toast(activity: Activity, text: String) {
        android.widget.Toast.makeText(activity, Lang.t(text), android.widget.Toast.LENGTH_SHORT).show()
    }

    /** The list of apps to send to. The one he taps is remembered. */
    fun pick(activity: Activity, afterPick: ((Target) -> Unit)? = null, onChange: () -> Unit = {}) {
        val all = targets(activity)
        // Reached from the send control it is a question about this link; from
        // Settings it is about every link, and says so.
        val sheet = Panel.sheet(activity).title(if (afterPick != null) "Send this link to…" else "Send links to")
        if (all.isEmpty()) {
            sheet.row("No app on this phone takes a shared link")
        }
        all.forEach { target ->
            val on = target.component == decode(Prefs.sendApp)
            sheet.row(target.label, trailing = if (on) "✓" else null) {
                Prefs.sendApp = encode(target.component)
                onChange()
                afterPick?.invoke(target)
            }
        }
        if (afterPick == null && Prefs.sendApp != null) {
            sheet.row("Ask me next time") {
                Prefs.sendApp = null
                onChange()
            }
        }
        sheet.show()
    }
}
