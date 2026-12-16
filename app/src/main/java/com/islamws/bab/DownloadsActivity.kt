package com.islamws.bab

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.io.File
import java.util.Locale

/**
 * The library: everything Bab has been asked to save, with how far along it is.
 * Pause, resume, cancel and open all live on the row's long press.
 *
 * This screen closed the app the moment it opened on his phone, so nothing here
 * is trusted any more. Opening it, filling it, drawing a row and reacting to a
 * tap are each wrapped: a failure puts the reason on the screen and in Settings
 * > Last crash, and the app stays open.
 */
class DownloadsActivity : AppCompatActivity() {

    private var db: Db? = null
    private var list: ListView? = null
    private var empty: TextView? = null
    private var adapter: JobAdapter? = null
    private var broken = false
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            try {
                reload()
            } catch (e: Throwable) {
                fail(e, "refreshing the list")
            }
            if (!broken) handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            Prefs.init(this)
            db = Db.get(this)
            setContentView(R.layout.activity_downloads)
            findViewById<BackdropView>(R.id.backdrop)?.refresh()
            list = findViewById(R.id.list)
            empty = findViewById(R.id.empty)
            empty?.text = "Nothing downloaded yet. Files Bab saves go to Downloads/Bab on the phone."
            findViewById<ImageView>(R.id.back)?.setOnClickListener { finish() }
            findViewById<TextView>(R.id.folder)?.setOnClickListener { openFolderApp() }
            adapter = JobAdapter(ArrayList())
            list?.adapter = adapter
            list?.setOnItemClickListener { _, _, position, _ ->
                try {
                    val job = adapter?.rows?.getOrNull(position)
                    if (job != null) {
                        if (job.status == Jobs.DONE) open(job) else showRowMenu(job)
                    }
                } catch (e: Throwable) {
                    fail(e, "opening a download")
                }
            }
            list?.setOnItemLongClickListener { _, _, position, _ ->
                try {
                    val job = adapter?.rows?.getOrNull(position)
                    if (job != null) showRowMenu(job)
                } catch (e: Throwable) {
                    fail(e, "opening a download's menu")
                }
                true
            }
        } catch (e: Throwable) {
            fail(e, "opening the downloads list")
        }
    }

    override fun onResume() {
        super.onResume()
        if (broken) return
        try {
            reload()
        } catch (e: Throwable) {
            fail(e, "filling the list")
            return
        }
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }

    override fun onDestroy() {
        broken = true
        handler.removeCallbacks(tick)
        super.onDestroy()
    }

    private fun reload() {
        val rows = db?.jobs() ?: emptyList()
        adapter?.setRows(rows)
        empty?.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
    }

    /** A failure stays on this screen instead of closing the app. */
    private fun fail(e: Throwable, label: String) {
        CrashLog.record(this, label, e)
        if (broken) return
        broken = true
        handler.removeCallbacks(tick)
        showBroken(label, e)
    }

    private fun showBroken(label: String, e: Throwable) {
        try {
            val reason = e.message ?: e.javaClass.simpleName
            val box = LinearLayout(this)
            box.orientation = LinearLayout.VERTICAL
            box.gravity = Gravity.CENTER
            box.setBackgroundColor(getColor(R.color.bg_default))
            box.setPadding(dp(28), dp(28), dp(28), dp(28))

            val title = TextView(this)
            title.text = "The downloads list could not open"
            title.setTextColor(getColor(R.color.text_primary))
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            title.gravity = Gravity.CENTER
            box.addView(title)

            val why = TextView(this)
            why.text = label + ": " + reason
            why.setTextColor(getColor(R.color.text_secondary))
            why.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            why.gravity = Gravity.CENTER
            why.setPadding(0, dp(10), 0, dp(16))
            box.addView(why)

            val copy = TextView(this)
            copy.text = "Copy the reason"
            copy.setTextColor(getColor(R.color.accent))
            copy.gravity = Gravity.CENTER
            copy.setPadding(dp(12), dp(12), dp(12), dp(12))
            copy.setOnClickListener {
                try {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val text = label + ": " + reason + "\n\n" + CrashLog.last(this).orEmpty()
                    clipboard.setPrimaryClip(ClipData.newPlainText("Bab", text))
                    toast("Copied")
                } catch (ignored: Throwable) {
                    toast("Could not copy")
                }
            }
            box.addView(copy)

            val close = TextView(this)
            close.text = "Close"
            close.setTextColor(getColor(R.color.accent))
            close.gravity = Gravity.CENTER
            close.setPadding(dp(12), dp(12), dp(12), dp(12))
            close.setOnClickListener { finish() }
            box.addView(close)

            setContentView(box)
        } catch (ignored: Throwable) {
            finish()
        }
    }

    private fun openFolderApp() {
        try {
            startActivity(Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS))
        } catch (e: Throwable) {
            toast("No file app answered")
        }
    }

    private fun open(job: Job) {
        try {
            val target = job.target
            if (target != null && target.startsWith("content://")) {
                val intent = Intent(Intent.ACTION_VIEW)
                intent.setDataAndType(Uri.parse(target), job.mime ?: "*/*")
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                startActivity(intent)
                return
            }
            if (target != null && File(target).exists()) {
                val intent = Intent(Intent.ACTION_VIEW)
                intent.setDataAndType(Uri.fromFile(File(target)), job.mime ?: "*/*")
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                startActivity(intent)
                return
            }
            toast("The file is in Downloads/Bab")
        } catch (e: Throwable) {
            toast("No app can open that file")
        }
    }

    private fun showRowMenu(job: Job) {
        try {
            val sheet = Panel.sheet(this)
            sheet.title(job.name)
            when (job.status) {
                Jobs.RUNNING -> sheet.row("Pause") { DownloadService.pause(this, job.id) }
                Jobs.PAUSED, Jobs.FAILED -> sheet.row("Resume") { DownloadService.resume(this, job.id) }
                Jobs.DONE -> sheet.row("Open") { open(job) }
                else -> sheet.row("Waiting in the queue", sub = "It starts on its own") {}
            }
            if (job.status != Jobs.DONE) {
                sheet.row("Cancel this download") {
                    DownloadService.cancel(this, job.id)
                    reload()
                }
            }
            sheet.row("Copy link") {
                try {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Bab", job.url))
                    toast("Copied")
                } catch (e: Throwable) {
                    toast("Could not copy")
                }
            }
            sheet.row("Remove from the list") {
                db?.deleteJob(job.id)
                reload()
            }
            sheet.show()
        } catch (e: Throwable) {
            fail(e, "opening a download's menu")
        }
    }

    private fun stateText(job: Job): String {
        val parts = ArrayList<String>()
        try {
            when (job.status) {
                Jobs.RUNNING -> {
                    parts.add(if (job.total > 0) (job.done * 100 / job.total).toString() + "%" else size(job.done))
                    if (job.total > 0) parts.add("of " + size(job.total))
                    val used = DownloadService.connectionsFor(job.id)
                    if (used > 0) parts.add(if (used == 1) "1 connection" else "$used connections")
                }
                Jobs.QUEUED -> parts.add("Waiting")
                Jobs.PAUSED -> parts.add("Paused")
                Jobs.DONE -> {
                    parts.add("Saved to Downloads/Bab")
                    if (!job.error.isNullOrBlank()) parts.add(job.error)
                }
                Jobs.FAILED -> parts.add(job.error ?: "Failed")
            }
            parts.add(Urls.host(job.url))
        } catch (e: Throwable) {
            CrashLog.record(this, "reading a download's state", e)
        }
        return parts.filter { it.isNotEmpty() }.joinToString("   ·   ")
    }

    private fun size(value: Long): String {
        if (value <= 0) return "0"
        val kb = value / 1024.0
        return if (kb < 1024) String.format(Locale.US, "%.0f KB", kb)
        else String.format(Locale.US, "%.1f MB", kb / 1024.0)
    }

    private fun toast(text: String) {
        try {
            Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
        } catch (ignored: Throwable) {
            // A toast is never worth a crash.
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private inner class JobAdapter(val rows: ArrayList<Job>) : BaseAdapter() {

        fun setRows(newRows: List<Job>) {
            rows.clear()
            rows.addAll(newRows)
            notifyDataSetChanged()
        }

        override fun getCount(): Int = rows.size

        override fun getItem(position: Int): Job? = rows.getOrNull(position)

        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val row = convertView ?: try {
                layoutInflater.inflate(R.layout.row_job, parent, false)
            } catch (e: Throwable) {
                CrashLog.record(this@DownloadsActivity, "building a download row", e)
                return TextView(this@DownloadsActivity)
            }
            try {
                val job = rows.getOrNull(position) ?: return row
                row.findViewById<TextView>(R.id.rowTitle)?.text = Urls.readableName(job.name)
                row.findViewById<TextView>(R.id.rowSubtitle)?.text = stateText(job)
                val bar = row.findViewById<ProgressBar>(R.id.rowProgress)
                if (bar != null) {
                    if (job.status == Jobs.RUNNING && job.total > 0) {
                        bar.visibility = View.VISIBLE
                        bar.isIndeterminate = false
                        bar.progress = ((job.done * 100) / job.total).toInt()
                    } else if (job.status == Jobs.RUNNING) {
                        bar.visibility = View.VISIBLE
                        bar.isIndeterminate = true
                    } else if (job.status == Jobs.DONE) {
                        bar.visibility = View.GONE
                    } else {
                        bar.visibility = View.VISIBLE
                        bar.isIndeterminate = false
                        bar.progress = if (job.total > 0) ((job.done * 100) / job.total).toInt() else 0
                    }
                }
            } catch (e: Throwable) {
                CrashLog.record(this@DownloadsActivity, "drawing a download row", e)
            }
            return row
        }
    }
}
