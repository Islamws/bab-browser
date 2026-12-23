package com.islamws.bab

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.ImageView
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.text.DateFormat
import java.util.Date

class LibraryActivity : AppCompatActivity() {

    companion object {
        const val MODE_HISTORY = "history"
        const val MODE_BOOKMARKS = "bookmarks"
    }

    private lateinit var db: Db
    private lateinit var list: ListView
    private lateinit var empty: TextView
    private lateinit var filter: EditText
    private lateinit var adapter: EntryAdapter
    private var mode = MODE_HISTORY

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        db = Db.get(this)
        setContentView(R.layout.activity_library)
        mode = intent.getStringExtra("mode") ?: MODE_HISTORY

        list = findViewById(R.id.list)
        empty = findViewById(R.id.empty)
        filter = findViewById(R.id.filter)
        findViewById<ImageView>(R.id.back).setOnClickListener { finish() }

        findViewById<TextView>(R.id.title).text = if (mode == MODE_BOOKMARKS) "Bookmarks" else "History"
        val action = findViewById<TextView>(R.id.action)
        action.text = if (mode == MODE_BOOKMARKS) "" else "Clear"
        action.setOnClickListener {
            if (mode == MODE_HISTORY) {
                db.clearHistory()
                reload()
            }
        }

        adapter = EntryAdapter(ArrayList())
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ ->
            open(adapter.getItem(position))
        }
        list.setOnItemLongClickListener { _, _, position, _ ->
            showRowMenu(adapter.getItem(position))
            true
        }
        filter.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = reload()
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        reload()
    }

    private fun reload() {
        val query = filter.text.toString().trim()
        val rows = when {
            mode == MODE_BOOKMARKS && query.isEmpty() -> db.bookmarks()
            mode == MODE_BOOKMARKS -> db.bookmarks().filter {
                it.url.contains(query, true) || it.title.contains(query, true)
            }
            query.isEmpty() -> db.history()
            else -> db.searchHistory(query)
        }
        adapter.setItems(rows)
        empty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
        empty.text = if (mode == MODE_BOOKMARKS) "No bookmarks yet" else "Nothing in history yet"
    }

    private fun open(entry: Entry) {
        val data = Intent()
        data.putExtra("url", entry.url)
        setResult(RESULT_OK, data)
        finish()
    }

    private fun showRowMenu(entry: Entry) {
        val sheet = Panel.sheet(this)
        sheet.title(entry.title.ifBlank { Urls.pretty(entry.url) })
        sheet.row("Open") { open(entry) }
        sheet.row("Copy link") {
            val manager = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            manager.setPrimaryClip(ClipData.newPlainText("Bab", entry.url))
            Toast.makeText(this, Lang.t("Copied"), Toast.LENGTH_SHORT).show()
        }
        if (mode == MODE_BOOKMARKS) {
            sheet.row("Remove bookmark") {
                db.removeBookmark(entry.url)
                reload()
            }
        } else {
            sheet.row("Remove from history") {
                db.deleteHistory(entry.url)
                reload()
            }
        }
        sheet.show()
    }

    private inner class EntryAdapter(private val items: ArrayList<Entry>) : BaseAdapter() {

        fun setItems(newItems: List<Entry>) {
            items.clear()
            items.addAll(newItems)
            notifyDataSetChanged()
        }

        override fun getCount(): Int = items.size

        override fun getItem(position: Int): Entry = items[position]

        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val view = convertView ?: layoutInflater.inflate(R.layout.row_entry, parent, false)
            val entry = items[position]
            view.findViewById<TextView>(R.id.rowTitle).text =
                entry.title.ifBlank { Urls.pretty(entry.url) }
            val stamp = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(Date(entry.time))
            view.findViewById<TextView>(R.id.rowSubtitle).text = Urls.pretty(entry.url) + "   ·   " + stamp
            return view
        }
    }
}
