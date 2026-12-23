package com.islamws.bab

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Sites put on the Home screen as apps. Each opens in a window of its own
 * (WebAppActivity), with no address bar, its own card in Recents, and its own
 * name and icon, read from the site's web app manifest when it has one.
 */
object WebApps {

    data class App(
        val id: String,
        val name: String,
        val start: String,
        /** The host the app stays on; a link elsewhere opens in Bab. */
        val scope: String,
        val colour: Int
    )

    /** What the page and its manifest say the app is. */
    data class Found(
        val name: String,
        val start: String,
        val colour: Int?,
        val icons: List<Icon>
    )

    data class Icon(val url: String, val size: Int, val maskable: Boolean)

    private const val FILE = "bab_webapps"
    private var sp: SharedPreferences? = null

    private fun prefs(ctx: Context): SharedPreferences =
        sp ?: ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).also { sp = it }

    fun all(ctx: Context): List<App> = parse(prefs(ctx).getString("list", "") ?: "")

    fun find(ctx: Context, id: String?): App? = all(ctx).firstOrNull { it.id == id }

    fun save(ctx: Context, app: App) {
        val rest = all(ctx).filter { it.id != app.id }
        prefs(ctx).edit().putString("list", format(rest + app)).apply()
    }

    fun remove(ctx: Context, id: String) {
        prefs(ctx).edit().putString("list", format(all(ctx).filter { it.id != id })).apply()
        try {
            ShortcutManagerCompat.disableShortcuts(ctx, listOf(id), "Removed in Bab")
        } catch (e: Throwable) {
            // The icon stays on the Home screen; it opens nothing any more.
        }
        try {
            iconFile(ctx, id).delete()
        } catch (e: Throwable) {
        }
    }

    fun format(list: List<App>): String = list.joinToString("\n") {
        listOf(it.id, Spaces.clean(it.name), it.start, it.scope, it.colour.toString()).joinToString("\t")
    }

    fun parse(text: String): List<App> = text.split('\n').mapNotNull { line ->
        val p = line.split('\t')
        if (p.size < 5 || p[0].isBlank()) return@mapNotNull null
        App(p[0], p[1], p[2], p[3], p[4].toIntOrNull() ?: Color.DKGRAY)
    }

    /** One app per site: adding the same site again updates it. */
    fun idFor(url: String): String = "webapp_" + DesktopSite.key(Urls.host(url)).replace(Regex("[^a-z0-9.-]"), "_")

    /**
     * Reads a manifest. Relative addresses are taken from where the manifest
     * is, as browsers do; a start address on another site is not taken.
     */
    fun readManifest(json: String, manifestUrl: String, pageUrl: String): Found? {
        val root = MiniJson.parse(json) as? Map<*, *> ?: return null
        val name = (MiniJson.text(root["short_name"]) ?: MiniJson.text(root["name"]))?.trim().orEmpty()
        val startRaw = MiniJson.text(root["start_url"])
        val start = startRaw?.let { resolve(manifestUrl, it) }
            ?.takeIf { Urls.host(it) == Urls.host(pageUrl) } ?: pageUrl
        val colour = MiniJson.text(root["theme_color"])?.let { parseColour(it) }
        val icons = MiniJson.list(root["icons"]).mapNotNull { item ->
            val map = item as? Map<*, *> ?: return@mapNotNull null
            val src = MiniJson.text(map["src"]) ?: return@mapNotNull null
            val size = biggest(MiniJson.text(map["sizes"]))
            val purpose = MiniJson.text(map["purpose"]).orEmpty()
            Icon(resolve(manifestUrl, src) ?: return@mapNotNull null, size, purpose.contains("maskable"))
        }
        return Found(name, start, colour, icons)
    }

    /** "48x48 192x192" → 192; "any" (a drawing) counts as large. */
    fun biggest(sizes: String?): Int {
        if (sizes.isNullOrBlank()) return 0
        if (sizes.trim().equals("any", true)) return 512
        return sizes.split(' ').mapNotNull { it.lowercase().substringBefore('x').toIntOrNull() }.maxOrNull() ?: 0
    }

    /** The icon to use: the largest plain one, a maskable one if that is all. */
    fun pickIcon(icons: List<Icon>): Icon? {
        val usable = icons.filter { !it.url.endsWith(".svg", true) }
        return usable.filter { !it.maskable }.maxByOrNull { it.size }
            ?: usable.maxByOrNull { it.size }
    }

    fun resolve(base: String, href: String): String? = try {
        val out = URL(URL(base), href).toString()
        if (out.startsWith("http://") || out.startsWith("https://")) out else null
    } catch (e: Throwable) {
        null
    }

    fun parseColour(text: String): Int? = try {
        val t = text.trim()
        if (t.startsWith("#") && t.length == 4) {
            Color.parseColor("#" + t[1] + t[1] + t[2] + t[2] + t[3] + t[3])
        } else {
            Color.parseColor(t)
        }
    } catch (e: Throwable) {
        null
    }

    /** Fetches a small text (a manifest) or a picture; null if it fails or is too big. */
    fun fetch(url: String, agent: String?, limit: Int = 2_000_000): ByteArray? = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.instanceFollowRedirects = true
        if (!agent.isNullOrBlank()) c.setRequestProperty("User-Agent", agent)
        try {
            if (c.responseCode !in 200..299) null else c.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16384)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > limit) return@use null
                }
                out.toByteArray()
            }
        } finally {
            c.disconnect()
        }
    } catch (e: Throwable) {
        null
    }

    fun decode(bytes: ByteArray?): Bitmap? = try {
        bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    } catch (e: Throwable) {
        null
    }

    /**
     * The Home screen icon: the site's picture on a rounded square of its
     * colour, sized for an adaptive icon so the launcher's mask does not cut it.
     */
    fun adaptive(picture: Bitmap?, colour: Int, letterFrom: String, maskable: Boolean): Bitmap {
        val size = 432
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        if (picture != null && maskable) {
            canvas.drawBitmap(picture, null, RectF(0f, 0f, size.toFloat(), size.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
            return out
        }
        val bg = Paint(Paint.ANTI_ALIAS_FLAG)
        bg.color = if (picture == null) colour else Color.WHITE
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bg)
        if (picture != null) {
            // The safe zone of an adaptive icon is the middle two thirds.
            val inner = size * 0.5f
            val left = (size - inner) / 2f
            canvas.drawBitmap(picture, null, RectF(left, left, left + inner, left + inner), Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            val text = Paint(Paint.ANTI_ALIAS_FLAG)
            text.color = Color.WHITE
            text.textSize = size * 0.36f
            text.textAlign = Paint.Align.CENTER
            text.isFakeBoldText = true
            val letter = letterFrom.trim().take(1).uppercase().ifEmpty { "B" }
            canvas.drawText(letter, size / 2f, size / 2f - (text.descent() + text.ascent()) / 2f, text)
        }
        return out
    }

    fun iconFile(ctx: Context, id: String): File = File(File(ctx.filesDir, "webapps").apply { mkdirs() }, "$id.png")

    fun launchIntent(ctx: Context, app: App): Intent =
        Intent(ctx, WebAppActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            // The address is what makes each app its own card in Recents.
            .setData(Uri.parse("bab-app://" + app.id))
            .putExtra(WebAppActivity.EXTRA_ID, app.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Asks the launcher to put the app on the Home screen. False when it cannot. */
    fun pin(ctx: Context, app: App, icon: Bitmap): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(ctx)) return false
        save(ctx, app)
        try {
            iconFile(ctx, app.id).outputStream().use { icon.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } catch (e: Throwable) {
        }
        val info = ShortcutInfoCompat.Builder(ctx, app.id)
            .setShortLabel(app.name.take(24).ifEmpty { Urls.host(app.start) })
            .setLongLabel(app.name.ifEmpty { Urls.host(app.start) })
            .setIcon(IconCompat.createWithAdaptiveBitmap(icon))
            .setIntent(launchIntent(ctx, app))
            .build()
        return try {
            ShortcutManagerCompat.requestPinShortcut(ctx, info, null)
        } catch (e: Throwable) {
            false
        }
    }
}
