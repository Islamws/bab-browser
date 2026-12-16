package com.islamws.bab

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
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
 */
class DownloadsActivity : AppCompatActivity() {

    private lateinit var db: Db
    private lateinit var list: ListView
    private lateinit var empty: TextView
    private lateinit var adapter: JobAdapter
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            reload()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        db = Db.get(this)
        setContentView(R.layout.activity_downloads)
        list = findViewById(R.id.list)
        empty = findViewById(R.id.empty)
        empty.text = "Nothing downloaded yet. Files Bab saves go to Downloads/Bab on the phone."
        findViewById<ImageView>(R.id.back).setOnClickListener { finish() }
        findViewById<TextView>(R.id.folder).setOnClickListener {
            try {
                startActivity(Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS))
            } catch (e: Exception) {
                Toast.makeText(this, "No file app answered", Toast.LENGTH_SHORT).show()
            }
        }
        adapter = JobAdapter(ArrayList())
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ ->
            val job = adapter.rows[position]
            if (job.status == Jobs.DONE) open(job) else showRowMenu(job)
        }
        list.setOnItemLongClickListener { _, _, position, _ ->
            showRowMenu(adapter.rows[position])
            true
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }

    private fun reload() {
        val rows = db.jobs()
        adapter.setRows(rows)
        empty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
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
            Toast.makeText(this, "The file is in Downloads/Bab", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "No app can open that file", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showRowMenu(job: Job) {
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
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Bab", job.url))
            Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
        }
        sheet.row("Remove from the list") {
            db.deleteJob(job.id)
            reload()
        }
        sheet.show()
    }

    private fun stateText(job: Job): String {
        val parts = ArrayList<String>()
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
        return parts.filter { it.isNotEmpty() }.joinToString("   ·   ")
    }

    private fun size(value: Long): String {
        if (value <= 0) return "0"
        val kb = value / 1024.0
        return if (kb < 1024) String.format(Locale.US, "%.0f KB", kb)
        else String.format(Locale.US, "%.1f MB", kb / 1024.0)
    }

    private inner class JobAdapter(val rows: ArrayList<Job>) : BaseAdapter() {

        fun setRows(newRows: List<Job>) {
            rows.clear()
            rows.addAll(newRows)
            notifyDataSetChanged()
        }

        override fun getCount(): Int = rows.size

        override fun getItem(position: Int): Job = rows[position]

        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val view = convertView ?: layoutInflater.inflate(R.layout.row_job, parent, false)
            val job = rows[position]
            view.findViewById<TextView>(R.id.rowTitle).text = job.name
            view.findViewById<TextView>(R.id.rowSubtitle).text = stateText(job)
            val bar = view.findViewById<ProgressBar>(R.id.rowProgress)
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
            return view
        }
    }
}
