package com.islamws.bab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Site icons, kept so a site looks like itself: the one the page reports first,
 * then the site's own favicon.ico, and a plain letter only when neither works.
 */
object Favicons {

    private val memory = HashMap<String, Bitmap>()

    private fun folder(ctx: Context): File {
        val dir = File(ctx.filesDir, "favicons")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun key(host: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(host.toByteArray())
        return digest.joinToString("") { String.format("%02x", it) }
    }

    fun cached(ctx: Context, host: String): Bitmap? {
        if (host.isEmpty()) return null
        memory[host]?.let { return it }
        return try {
            val file = File(folder(ctx), key(host) + ".png")
            if (!file.exists()) return null
            val bitmap = BitmapFactory.decodeFile(file.absolutePath)
            if (bitmap != null) memory[host] = bitmap
            bitmap
        } catch (e: Exception) {
            null
        }
    }

    fun remember(ctx: Context, host: String, bitmap: Bitmap?) {
        if (host.isEmpty() || bitmap == null || bitmap.width < 2 || bitmap.height < 2) return
        memory[host] = bitmap
        try {
            File(folder(ctx), key(host) + ".png").outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } catch (e: Exception) {
            // A missing icon is not worth a problem.
        }
    }

    /** The site's own /favicon.ico, for the sites that never report one. */
    fun fetch(ctx: Context, host: String): Bitmap? {
        if (host.isEmpty()) return null
        cached(ctx, host)?.let { return it }
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL("https://$host/favicon.ico").openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                instanceFollowRedirects = true
            }
            connection.connect()
            if (connection.responseCode !in 200..299) return null
            val bytes = connection.inputStream.readBytes()
            if (bytes.size > 512 * 1024) return null
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            remember(ctx, host, bitmap)
            bitmap
        } catch (e: Exception) {
            null
        } finally {
            try {
                connection?.disconnect()
            } catch (ignored: Exception) {
                // already gone
            }
        }
    }

    /** The last resort: a round badge with the site's first letter. */
    fun letter(host: String, size: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val background = Paint(Paint.ANTI_ALIAS_FLAG)
        background.color = colourFor(host)
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, background)
        val text = Paint(Paint.ANTI_ALIAS_FLAG)
        text.color = Color.WHITE
        text.textSize = size * 0.55f
        text.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        text.textAlign = Paint.Align.CENTER
        val letter = (host.firstOrNull { it.isLetterOrDigit() } ?: '?').uppercaseChar().toString()
        val bounds = Rect()
        text.getTextBounds(letter, 0, letter.length, bounds)
        canvas.drawText(letter, size / 2f, size / 2f + bounds.height() / 2f, text)
        return bitmap
    }

    private fun colourFor(host: String): Int {
        var hash = 0
        host.forEach { hash = hash * 31 + it.code }
        val palette = intArrayOf(
            0xFF7E57C2.toInt(), 0xFF42A5F5.toInt(), 0xFF26A69A.toInt(),
            0xFF66BB6A.toInt(), 0xFFFF8A65.toInt(), 0xFFF06292.toInt()
        )
        return palette[(hash and 0x7fffffff) % palette.size]
    }
}
