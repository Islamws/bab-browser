package com.islamws.bab

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import java.io.File

/**
 * What Bab already has on disk. A link he has downloaded once should not ask
 * again as if it were new: the row is there, and the file can be opened from
 * the prompt instead of saved a second time.
 */
object SavedFile {

    /**
     * The finished download for this address, if there is one. The fragment is
     * dropped because it never changes which file a link points at; the query
     * is kept because on these sites it often does.
     */
    fun finishedFor(jobs: List<Job>, url: String): Job? {
        val wanted = comparable(url)
        if (wanted.isEmpty()) return null
        return jobs.firstOrNull { it.status == Jobs.DONE && comparable(it.url) == wanted }
    }

    /**
     * Downloads of this same file still in the list and not finished: the same
     * link, or the same file name (a site hands out a new link on every tap).
     */
    fun unfinishedFor(jobs: List<Job>, url: String, name: String): List<Job> {
        val wantedUrl = comparable(url)
        val wantedName = name.trim().lowercase()
        return jobs.filter { job ->
            job.status != Jobs.DONE && (
                (wantedUrl.isNotEmpty() && comparable(job.url) == wantedUrl) ||
                    (wantedName.isNotEmpty() && job.name.trim().lowercase() == wantedName)
                )
        }
    }

    fun comparable(url: String): String =
        url.substringBefore('#').trim().lowercase()

    /** Opens a finished download in whatever app can show it. */
    fun open(activity: Activity, job: Job): Boolean {
        val target = job.target ?: return false
        return try {
            if (Prefs.pdfInBab && PdfReader.isPdf(job.name, job.mime)) {
                PdfActivity.openFile(activity, target, job.name)
                return true
            }
            val intent = Intent(Intent.ACTION_VIEW)
            if (target.startsWith("content://")) {
                intent.setDataAndType(Uri.parse(target), job.mime ?: "*/*")
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                val file = File(target)
                if (!file.exists()) {
                    Toast.makeText(activity, Lang.t("The file is not there any more"), Toast.LENGTH_SHORT).show()
                    return false
                }
                intent.setDataAndType(Uri.fromFile(file), job.mime ?: "*/*")
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.startActivity(intent)
            true
        } catch (e: Throwable) {
            CrashLog.record(activity, "opening a saved file", e)
            Toast.makeText(activity, Lang.t("No app can open that file"), Toast.LENGTH_SHORT).show()
            false
        }
    }
}
