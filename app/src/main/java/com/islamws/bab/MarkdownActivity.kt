package com.islamws.bab

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/**
 * A Markdown file (.md) shown as a formatted page, in Bab's colours, from
 * Bab's own lists or from another app's "Open with". The page runs no script;
 * a link in it opens in Bab.
 */
class MarkdownActivity : AppCompatActivity() {

    private lateinit var web: WebView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        val dark = Night.isOn()
        web = WebView(this)
        web.setBackgroundColor(if (dark) Color.parseColor("#121216") else Color.WHITE)
        web.settings.javaScriptEnabled = false
        web.settings.allowFileAccess = false
        web.settings.allowContentAccess = false
        web.settings.textZoom = Prefs.textZoom
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url
                if (url.scheme == "http" || url.scheme == "https") {
                    startActivity(Intent(Intent.ACTION_VIEW, url).setClass(this@MarkdownActivity, MainActivity::class.java))
                } else if (url.scheme == "mailto") {
                    try {
                        startActivity(Intent(Intent.ACTION_SENDTO, url))
                    } catch (e: Throwable) {
                    }
                }
                return true
            }
        }
        val root = FrameLayout(this)
        root.addView(web, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.fitsSystemWindows = true
        setContentView(root)
        Night.applyBars(this)

        val uri = intent?.data
        if (uri == null) {
            finish()
            return
        }
        val name = nameOf(uri) ?: "Document.md"
        title = name
        Thread {
            val text = try {
                contentResolver.openInputStream(uri)?.use { input ->
                    val bytes = input.readBytes().let { if (it.size > 4_000_000) it.copyOf(4_000_000) else it }
                    String(bytes, Charsets.UTF_8)
                }
            } catch (e: Throwable) {
                null
            }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                if (text == null) {
                    Toast.makeText(this, Lang.t("Bab could not read this file"), Toast.LENGTH_LONG).show()
                    finish()
                    return@runOnUiThread
                }
                web.loadDataWithBaseURL("about:blank", Markdown.page(text, name, dark), "text/html", "utf-8", null)
            }
        }.start()
    }

    private fun nameOf(uri: Uri): String? = try {
        if (uri.scheme == "content") {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } else {
            uri.lastPathSegment
        }
    } catch (e: Throwable) {
        null
    }

    override fun onDestroy() {
        if (::web.isInitialized) web.destroy()
        super.onDestroy()
    }
}
