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
    private lateinit var action: TextView
    /** The history pages loaded so far, and whether there are older ones. */
    private var loaded = 0
    private var hasMore = false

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
        action = findViewById(R.id.action)
        action.text = if (mode == MODE_BOOKMARKS) "" else Lang.t("Clear")
        action.setOnClickListener {
            if (mode == MODE_HISTORY) askClear()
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
        // Older history comes in as he nears the end of what is loaded.
        list.setOnScrollListener(object : android.widget.AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: android.widget.AbsListView?, state: Int) {}
            override fun onScroll(view: android.widget.AbsListView?, first: Int, visible: Int, total: Int) {
                if (mode == MODE_HISTORY && hasMore && total > 0 && first + visible >= total - HistoryPaging.AHEAD) {
                    loadMore()
                }
            }
        })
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
            else -> historyPage(query, 0)
        }
        if (mode == MODE_HISTORY) {
            loaded = rows.size
            hasMore = rows.size >= HistoryPaging.PAGE
            // With a search in the box, Clear removes only what it found.
            action.text = Lang.t(if (query.isEmpty()) "Clear" else "Clear these")
        }
        adapter.setItems(rows)
        empty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
        empty.text = Lang.t(
            when {
                mode == MODE_BOOKMARKS -> "No bookmarks yet"
                query.isNotEmpty() -> "Nothing in history matches"
                else -> "Nothing in history yet"
            }
        )
    }

    private fun historyPage(query: String, offset: Int): List<Entry> =
        if (query.isEmpty()) db.history(HistoryPaging.PAGE, offset)
        else db.searchHistory(query, HistoryPaging.PAGE, offset)

    private fun loadMore() {
        hasMore = false
        val more = historyPage(filter.text.toString().trim(), loaded)
        loaded += more.size
        hasMore = more.size >= HistoryPaging.PAGE
        if (more.isNotEmpty()) adapter.addItems(more)
    }

    /** Asks first, and says how much goes: everything, or only what the search found. */
    private fun askClear() {
        val query = filter.text.toString().trim()
        val count = db.countHistory(query)
        if (count == 0) {
            Toast.makeText(this, Lang.t("Nothing to clear"), Toast.LENGTH_SHORT).show()
            return
        }
        val sheet = Panel.sheet(this)
        if (query.isEmpty()) {
            sheet.title(Lang.t("Clear all history?"))
            sheet.row(Lang.t("Clear all"), sub = HistoryPaging.pages(count)) {
                db.clearHistory()
                reload()
            }
        } else {
            sheet.title(Lang.t("Clear only these?"))
            sheet.row(Lang.t("Clear these"), sub = HistoryPaging.pages(count) + " · “" + query + "”") {
                db.deleteHistoryMatching(query)
                reload()
            }
        }
        sheet.row(Lang.t("Keep")) {}
        sheet.show()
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
            manager.setPrimaryClip(ClipData.newPlainText("Bab", LinkCleaner.forSharing(entry.url)))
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

        fun addItems(more: List<Entry>) {
            val seen = items.mapTo(HashSet()) { it.url }
            items.addAll(more.filter { seen.add(it.url) })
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
