package com.islamws.bab

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * A time he set has come. Whatever was due starts now, and the next one is set
 * before this finishes, so a schedule is never left without its alarm.
 */
class ScheduleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        try {
            Prefs.init(context)
            val db = Db.get(context)
            val due = Schedules.takeDue(context, System.currentTimeMillis() + 60_000L)
            due.forEach { item ->
                when (item.kind) {
                    Schedules.KIND_QUEUE -> {
                        db.requeuePaused()
                        DownloadService.resumeAll(context)
                    }
                    Schedules.KIND_STOP -> {
                        // Everything stops; nothing is deleted, every file can resume.
                        DownloadService.pauseAll(context)
                    }
                    Schedules.KIND_JOB -> {
                        db.setJobStatus(item.jobId, Jobs.QUEUED)
                        DownloadService.resume(context, item.jobId)
                    }
                }
            }
        } catch (e: Throwable) {
            CrashLog.record(context, "starting a scheduled download", e)
        } finally {
            Scheduler.reschedule(context)
        }
    }
}
