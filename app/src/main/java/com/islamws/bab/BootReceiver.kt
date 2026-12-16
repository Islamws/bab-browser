package com.islamws.bab

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * After a reboot or an update, anything that was downloading is put back in the
 * queue and picked up again. If the phone will not let the service start from
 * here, the jobs stay queued and Bab carries on the next time it is opened.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        try {
            Prefs.init(context)
            DownloadService.resumeAnythingPending(context)
            // Alarms do not survive a reboot: the times he set are set again.
            Scheduler.reschedule(context)
        } catch (e: Throwable) {
            // A reboot is not worth a crash.
        }
    }
}
