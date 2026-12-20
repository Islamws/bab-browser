package com.islamws.bab

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Pages kept to read later. When the page has an article the reader can find,
 * the article itself is kept, so it can be read later without a connection;
 * otherwise only the address is kept. The newest first, a hundred at most.
 */
object ReadLater {

    const val KEEP = 100

    class Item(val url: String, val title: String, val saved: Long, val html: String?)

    private fun file(context: Context) = File(context.filesDir, "read_later.json")

    @Synchronized
    fun all(context: Context): List<Item> = try {
        val f = file(context)
        if (!f.exists()) emptyList() else {
            val array = JSONArray(f.readText())
            (0 until array.length()).mapNotNull { i ->
                array.optJSONObject(i)?.let {
                    Item(it.optString("url"), it.optString("title"), it.optLong("saved"),
                        if (it.has("html")) it.optString("html") else null)
                }
            }
        }
    } catch (e: Throwable) {
        emptyList()
    }

    @Synchronized
    fun add(context: Context, item: Item) {
        val list = merged(all(context), item)
        write(context, list)
    }

    @Synchronized
    fun remove(context: Context, url: String) {
        write(context, all(context).filter { it.url != url })
    }

    /** The new item first, any older copy of the same address dropped, and the list kept short. */
    fun merged(list: List<Item>, item: Item): List<Item> =
        (listOf(item) + list.filter { it.url != item.url }).take(KEEP)

    private fun write(context: Context, list: List<Item>) {
        try {
            val array = JSONArray()
            list.forEach { item ->
                val obj = JSONObject()
                obj.put("url", item.url)
                obj.put("title", item.title)
                obj.put("saved", item.saved)
                if (item.html != null) obj.put("html", item.html)
                array.put(obj)
            }
            val f = file(context)
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(array.toString())
            tmp.renameTo(f)
        } catch (e: Throwable) {
            CrashLog.record(context, "keeping a page to read later", e)
        }
    }
}
