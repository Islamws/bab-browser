package com.islamws.bab

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

/**
 * The list of extensions: each with its switch, and the ways to add one —
 * from a link, from a file, pasted in, or one of the ready-made ones.
 */
class ExtensionsActivity : AppCompatActivity() {

    private lateinit var container: LinearLayout

    private val pickFile =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) installFromFile(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        setContentView(R.layout.activity_settings)
        findViewById<TextView>(R.id.screenTitle)?.text = "Extensions"
        container = findViewById(R.id.settingsList)
        findViewById<ImageView>(R.id.back)?.setOnClickListener { finish() }
        findViewById<BackdropView>(R.id.backdrop)?.refresh()
        Night.applyBars(this)
        build()
    }

    override fun onResume() {
        super.onResume()
        build()
    }

    private fun build() {
        container.removeAllViews()
        val all = Extensions.list(this)

        section("Installed")
        if (all.isEmpty()) {
            row("None yet", "Extensions are small scripts that change the sites you open")
        }
        all.forEach { ext ->
            val meta = ext.meta
            val sub = listOf(Extensions.sitesLabel(meta), meta.version.let { if (it.isEmpty()) "" else "v$it" })
                .filter { it.isNotEmpty() }
                .joinToString(" · ")
            val line = row(meta.name, sub) { details(ext.id) }
            val toggle = Switch(this)
            toggle.isChecked = ext.enabled
            toggle.contentDescription = meta.name
            toggle.setOnCheckedChangeListener { _, on ->
                Extensions.setEnabled(this, ext.id, on)
                toast(meta.name + if (on) " on" else " off")
            }
            line.addView(toggle)
        }

        section("Add an extension")
        row("From a link", "The address of a .user.js file") { addFromLink() }
        row("From a file", "A .user.js or .js file on this phone") {
            pickFile.launch(arrayOf("application/javascript", "text/javascript", "text/plain", "*/*"))
        }
        row("Write or paste one", "A script with a // ==UserScript== header") {
            ExtensionPrompt.editor(this, "New extension", "") { code ->
                ExtensionPrompt.confirm(this, code, "", null) { build() }
            }
        }
        row("Find more", "Opens a user script site; tap Install on any script") {
            val open = Intent(this, MainActivity::class.java)
            open.action = Intent.ACTION_VIEW
            open.data = Uri.parse("https://greasyfork.org/")
            open.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            startActivity(open)
        }

        section("Ready-made")
        Extensions.STARTERS.forEach { (title, code) ->
            val meta = Extensions.parse(code)
            val have = all.any { it.meta.name == meta.name && it.meta.namespace == meta.namespace }
            row(title, meta.description) {
                if (have) {
                    toast("Already added")
                } else {
                    ExtensionPrompt.confirm(this, code, "", null) { build() }
                }
            }.also { line -> if (have) line.addView(trailing("Added")) }
        }

        note(
            "Extensions run only in normal tabs, never in Incognito, and only in the top page, " +
                "not inside frames. Values a script keeps are stored with the site it runs on."
        )
    }

    /** One extension: what it does, where, and what can be done with it. */
    private fun details(id: String) {
        val ext = Extensions.find(this, id) ?: return
        val meta = ext.meta
        val sheet = Panel.sheet(this).title(meta.name)
        if (meta.description.isNotEmpty()) sheet.row("About", sub = meta.description)
        sheet.row(
            if (ext.enabled) "Turn off" else "Turn on",
            trailing = if (ext.enabled) "On" else "Off"
        ) {
            Extensions.setEnabled(this, id, !ext.enabled)
            build()
        }
        val rules = (meta.matches + meta.includes)
        sheet.row(
            "Runs on",
            sub = if (meta.everySite) "Every site" else rules.joinToString("  ")
        ) {}
        if (meta.excludes.isNotEmpty()) sheet.row("Never on", sub = meta.excludes.joinToString("  ")) {}
        sheet.row(
            "When",
            sub = when (meta.runAt) {
                Extensions.RUN_START -> "Before the page's own scripts"
                Extensions.RUN_IDLE -> "After the page has loaded"
                else -> "When the page has loaded"
            }
        ) {}
        sheet.row("View the code") { ExtensionPrompt.showCode(this, meta.name, ext.code) }
        sheet.row("Edit the code") {
            ExtensionPrompt.editor(this, meta.name, ext.code) { code ->
                if (code.isBlank()) {
                    toast("An empty script was not saved")
                } else if (Extensions.update(this, id, code)) {
                    toast("Saved")
                    build()
                } else {
                    toast("Bab could not save it")
                }
            }
        }
        if (ext.source.startsWith("http")) {
            sheet.row("Check for an update", sub = ext.source) { checkUpdate(ext) }
            sheet.row("Copy the link") { copy(ext.source) }
        }
        sheet.row("Remove") {
            val ask = Panel.sheet(this).title("Remove " + meta.name + "?")
            ask.row("Remove") {
                Extensions.delete(this, id)
                build()
                toast("Removed")
            }
            ask.row("Keep it") {}
            ask.show()
        }
        sheet.show()
    }

    private fun checkUpdate(ext: Extensions.Extension) {
        toast("Checking…")
        Thread {
            val result = try {
                Extensions.fetch(ext.source, null)
            } catch (e: Throwable) {
                null
            }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                when {
                    result == null -> toast("Bab could not reach " + Urls.host(ext.source))
                    result.trim() == ext.code.trim() -> toast("It is up to date")
                    else -> ExtensionPrompt.confirm(this, result, ext.source, null) { build() }
                }
            }
        }.start()
    }

    private fun addFromLink() {
        val sheet = Panel.sheet(this).title("Extension link")
        sheet.input("https://…/script.user.js", "") { text ->
            val url = text.trim()
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                toast("That is not a web address")
            } else {
                ExtensionPrompt.offerFromUrl(this, url, null) { build() }
            }
        }
        sheet.show()
    }

    private fun installFromFile(uri: Uri) {
        try {
            val bytes = contentResolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > Extensions.MAX_BYTES) throw IllegalStateException("too large")
                }
                out.toByteArray()
            }
            val code = bytes?.toString(Charsets.UTF_8)
            if (code.isNullOrBlank()) {
                toast("That file is empty")
                return
            }
            ExtensionPrompt.confirm(this, code, "", null) { build() }
        } catch (e: Throwable) {
            CrashLog.record(this, "reading an extension file", e)
            toast("Bab could not read that file")
        }
    }

    // ---- Rows, the same look as Settings -------------------------------------

    private fun section(title: String) {
        val heading = TextView(this)
        heading.text = title
        heading.setTextColor(getColor(R.color.text_secondary))
        heading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        heading.letterSpacing = 0.06f
        heading.setPadding(dp(20), dp(18), dp(20), dp(6))
        container.addView(heading)
    }

    private fun row(title: String, sub: String?, onClick: (() -> Unit)? = null): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(20), dp(14), dp(20), dp(14))
        val tv = TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
        row.setBackgroundResource(tv.resourceId)
        val texts = LinearLayout(this)
        texts.orientation = LinearLayout.VERTICAL
        val main = TextView(this)
        main.text = title
        main.setTextColor(getColor(R.color.text_primary))
        main.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        texts.addView(main)
        if (!sub.isNullOrEmpty()) {
            val second = TextView(this)
            second.text = sub
            second.setTextColor(getColor(R.color.text_secondary))
            second.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            second.maxLines = 1
            second.ellipsize = android.text.TextUtils.TruncateAt.END
            texts.addView(second)
        }
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (onClick != null) row.setOnClickListener { onClick() }
        container.addView(row)
        return row
    }

    private fun trailing(text: String): TextView {
        val tail = TextView(this)
        tail.text = text
        tail.setTextColor(getColor(R.color.accent))
        tail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        tail.setPadding(dp(10), 0, 0, 0)
        return tail
    }

    private fun note(text: String) {
        val view = TextView(this)
        view.text = text
        view.setTextColor(getColor(R.color.text_secondary))
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        view.setPadding(dp(20), dp(18), dp(20), dp(6))
        container.addView(view)
    }

    private fun copy(text: String) {
        try {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Bab", text))
            toast("Copied")
        } catch (e: Throwable) {
            toast("Could not copy")
        }
    }

    private fun toast(text: String) {
        Toast.makeText(this, Lang.t(text), Toast.LENGTH_SHORT).show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
