package com.islamws.bab

import android.app.DownloadManager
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
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.util.Locale

class DownloadsActivity : AppCompatActivity() {

    private lateinit var db: Db
    private lateinit var list: ListView
    private lateinit var empty: TextView
    private lateinit var adapter: DownloadAdapter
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
        findViewById<ImageView>(R.id.back).setOnClickListener { finish() }
        findViewById<TextView>(R.id.folder).setOnClickListener {
            try {
                startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
            } catch (e: Exception) {
                Toast.makeText(this, "No file app answered", Toast.LENGTH_SHORT).show()
            }
        }
        adapter = DownloadAdapter(ArrayList(), HashMap())
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ ->
            open(adapter.rows[position])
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
        val rows = db.downloads()
        adapter.setData(rows, statuses(rows))
        empty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun manager(): DownloadManager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    private fun statuses(rows: List<DownloadRow>): Map<Long, String> {
        val out = HashMap<Long, String>()
        if (rows.isEmpty()) return out
        val ids = rows.map { it.dmId }.toLongArray()
        try {
            manager().query(DownloadManager.Query().setFilterById(*ids)).use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID))
                    val status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    val soFar = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    val percent = if (total > 0) (soFar * 100 / total).toInt() else 0
                    out[id] = when (status) {
                        DownloadManager.STATUS_SUCCESSFUL -> "Saved to Downloads"
                        DownloadManager.STATUS_RUNNING ->
                            "$percent%  ·  ${bytes(soFar)} of ${bytes(total)}"
                        DownloadManager.STATUS_PAUSED -> "Paused"
                        DownloadManager.STATUS_PENDING -> "Waiting"
                        DownloadManager.STATUS_FAILED -> "Failed"
                        else -> ""
                    }
                }
            }
        } catch (e: Exception) {
            // The list still shows what we know.
        }
        return out
    }

    private fun bytes(value: Long): String {
        if (value <= 0) return "unknown"
        val kb = value / 1024.0
        return if (kb < 1024) {
            String.format(Locale.US, "%.0f KB", kb)
        } else {
            String.format(Locale.US, "%.1f MB", kb / 1024.0)
        }
    }

    private fun open(row: DownloadRow) {
        try {
            val uri = manager().getUriForDownloadedFile(row.dmId)
            if (uri == null) {
                Toast.makeText(this, "Still downloading", Toast.LENGTH_SHORT).show()
                return
            }
            val intent = Intent(Intent.ACTION_VIEW)
            intent.setDataAndType(uri, row.mime ?: "*/*")
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "No app can open that file", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showRowMenu(row: DownloadRow) {
        val sheet = Panel.sheet(this)
        sheet.title(row.name)
        sheet.row("Open") { open(row) }
        sheet.row("Copy link") {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Bab", row.url))
            Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
        }
        sheet.row("Cancel and forget") {
            try {
                manager().remove(row.dmId)
            } catch (e: Exception) {
                // Already gone from the manager.
            }
            db.forgetDownload(row.dmId)
            reload()
        }
        sheet.show()
    }

    private inner class DownloadAdapter(
        val rows: ArrayList<DownloadRow>,
        private var status: Map<Long, String>
    ) : BaseAdapter() {

        fun setData(newRows: List<DownloadRow>, newStatus: Map<Long, String>) {
            rows.clear()
            rows.addAll(newRows)
            status = newStatus
            notifyDataSetChanged()
        }

        override fun getCount(): Int = rows.size

        override fun getItem(position: Int): DownloadRow = rows[position]

        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val view = convertView ?: layoutInflater.inflate(R.layout.row_entry, parent, false)
            val row = rows[position]
            view.findViewById<TextView>(R.id.rowTitle).text = row.name
            val state = status[row.dmId] ?: ""
            val host = Urls.host(row.url)
            view.findViewById<TextView>(R.id.rowSubtitle).text =
                if (state.isEmpty()) host else "$state   ·   $host"
            return view
        }
    }
}
