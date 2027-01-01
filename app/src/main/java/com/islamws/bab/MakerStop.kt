package com.islamws.bab

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/**
 * Phones whose maker has a switch of its own for what may run out of sight:
 * when the phone stopped Bab's downloads, the downloads list says once what
 * can be done about it, and only after it happened. After Prism's phone app
 * (MIT), written anew for Bab.
 */
object MakerStop {

    private val MAKERS = setOf("xiaomi", "redmi", "poco", "oppo", "realme", "oneplus", "huawei", "honor", "vivo")

    fun strictMaker(manufacturer: String = Build.MANUFACTURER ?: ""): Boolean =
        manufacturer.lowercase() in MAKERS

    fun isXiaomi(manufacturer: String = Build.MANUFACTURER ?: ""): Boolean =
        manufacturer.lowercase() in setOf("xiaomi", "redmi", "poco")

    /** Downloads left running by a process the phone ended. */
    fun noticed(context: Context, count: Int) {
        if (count <= 0 || !strictMaker()) return
        try {
            context.getSharedPreferences("bab_maker_stop", Context.MODE_PRIVATE)
                .edit().putLong("at", System.currentTimeMillis()).apply()
        } catch (e: Throwable) {
            // Only the advice is lost.
        }
    }

    /** Show the card: it happened and he has not closed the card yet. */
    fun pending(context: Context): Boolean = try {
        val sp = context.getSharedPreferences("bab_maker_stop", Context.MODE_PRIVATE)
        sp.getLong("at", 0L) > 0L && !sp.getBoolean("closed", false)
    } catch (e: Throwable) {
        false
    }

    fun close(context: Context) {
        context.getSharedPreferences("bab_maker_stop", Context.MODE_PRIVATE)
            .edit().putBoolean("closed", true).apply()
    }

    /** What the card says for this phone. */
    fun advice(): String = if (isXiaomi()) {
        "Your phone stopped Bab's downloads in the background. Turn on Autostart for Bab, and set its Battery saver to No restrictions"
    } else {
        "Your phone stopped Bab's downloads in the background. Let Bab run in the background and set its battery use to Unrestricted"
    }

    /** The maker's own page when it has one, else Bab's page in Settings. */
    fun open(context: Context) {
        val tries = ArrayList<Intent>()
        if (isXiaomi()) {
            tries.add(Intent().setComponent(ComponentName(
                "com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"
            )))
        }
        tries.add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)))
        for (intent in tries) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (e: Throwable) {
                // The next one.
            }
        }
    }
}
