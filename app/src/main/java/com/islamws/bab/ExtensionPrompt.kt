package com.islamws.bab

import android.app.Activity
import android.graphics.Typeface
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast

/**
 * Installing an extension always goes through one card that says what it is,
 * which sites it runs on and what that lets it do. Nothing is installed
 * without him pressing Install on it.
 */
object ExtensionPrompt {

    /** Fetches a script from its address, then asks. */
    fun offerFromUrl(activity: Activity, url: String, userAgent: String?, onInstalled: () -> Unit) {
        toast(activity, "Reading the extension…")
        Thread {
            try {
                val code = Extensions.fetch(url, userAgent)
                activity.runOnUiThread {
                    if (!activity.isFinishing) confirm(activity, code, url, userAgent, onInstalled)
                }
            } catch (e: Throwable) {
                activity.runOnUiThread {
                    toast(activity, "Bab could not fetch it: " + (e.message ?: e.javaClass.simpleName))
                }
            }
        }.start()
    }

    /** The card itself, for a script whose code is already here. */
    fun confirm(activity: Activity, code: String, source: String, userAgent: String?, onInstalled: () -> Unit) {
        if (code.isBlank()) {
            toast(activity, "That is empty")
            return
        }
        if (code.length > Extensions.MAX_BYTES) {
            toast(activity, "That script is too large")
            return
        }
        val meta = Extensions.parse(code)
        val existing = Extensions.existing(activity, code)
        val sheet = Panel.sheet(activity).solid()
        sheet.title(if (existing != null) "Update this extension?" else "Install this extension?")
        sheet.row(
            meta.name,
            sub = listOf(
                if (meta.version.isNotEmpty()) "Version " + meta.version else "",
                if (existing != null && existing.meta.version.isNotEmpty() && existing.meta.version != meta.version) {
                    "installed " + existing.meta.version
                } else {
                    ""
                }
            ).filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { null }
        )
        if (meta.description.isNotEmpty()) sheet.view(note(activity, meta.description, false))
        sheet.row("Runs on", sub = Extensions.sitesLabel(meta))
        sheet.view(
            note(
                activity,
                "It can read and change everything on " +
                    (if (meta.everySite || Extensions.sitesLabel(meta) == "Every site") "every site you open" else "those sites") +
                    ", including what you type there. Install only what you trust.",
                true
            )
        )
        if (meta.missingGrants.isNotEmpty()) {
            sheet.view(
                note(
                    activity,
                    "It asks for things Bab does not offer (" + meta.missingGrants.joinToString(", ") +
                        "), so parts of it may not work.",
                    true
                )
            )
        }
        if (meta.requires.isNotEmpty()) {
            sheet.row(
                "Also fetches " + meta.requires.size + (if (meta.requires.size == 1) " file" else " files"),
                sub = meta.requires.first()
            )
        }
        sheet.row(if (existing != null) "Update" else "Install", trailing = "✓") {
            install(activity, code, source, userAgent, onInstalled)
        }
        sheet.row("View the code") { showCode(activity, meta.name, code) }
        sheet.row("Cancel") {}
        sheet.show()
    }

    private fun install(activity: Activity, code: String, source: String, userAgent: String?, onInstalled: () -> Unit) {
        val meta = Extensions.parse(code)
        if (meta.requires.isNotEmpty()) toast(activity, "Fetching what it needs…")
        Thread {
            val result = try {
                val required = Extensions.fetchRequires(meta, source.ifEmpty { null }, userAgent)
                val ext = Extensions.install(activity, code, source, required)
                if (ext == null) "Bab could not save it" else null
            } catch (e: Throwable) {
                "Bab could not fetch what it needs: " + (e.message ?: e.javaClass.simpleName)
            }
            activity.runOnUiThread {
                if (result == null) {
                    toast(activity, meta.name + " is on")
                    onInstalled()
                } else {
                    toast(activity, result)
                }
            }
        }.start()
    }

    /** The code, read-only and selectable, so he can see what he is installing. */
    fun showCode(activity: Activity, title: String, code: String) {
        val sheet = Panel.sheet(activity).solid()
        sheet.title(title)
        val text = TextView(activity)
        val shown = if (code.length > 60000) code.take(60000) + "\n\n…" else code
        text.text = shown
        text.typeface = Typeface.MONOSPACE
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        text.setTextColor(activity.getColor(R.color.text_primary))
        text.setTextIsSelectable(true)
        text.setPadding(sheet.dp(16), sheet.dp(4), sheet.dp(16), sheet.dp(12))
        sheet.view(text)
        sheet.show()
    }

    /**
     * A box to write or paste a script into. [initial] is what it starts with;
     * [onSave] gets the text when he presses Save.
     */
    fun editor(activity: Activity, title: String, initial: String, onSave: (String) -> Unit) {
        val sheet = Panel.sheet(activity).solid()
        sheet.title(title)
        val edit = EditText(activity)
        edit.setText(initial)
        edit.hint = "// ==UserScript==\n// @name  My extension\n// @match *://example.com/*\n// ==/UserScript==\n"
        edit.typeface = Typeface.MONOSPACE
        edit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        edit.setTextColor(activity.getColor(R.color.text_primary))
        edit.setHintTextColor(activity.getColor(R.color.text_secondary))
        edit.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        edit.isSingleLine = false
        edit.gravity = Gravity.TOP or Gravity.START
        edit.minLines = 8
        edit.maxLines = 16
        edit.isVerticalScrollBarEnabled = true
        edit.textDirection = View.TEXT_DIRECTION_LTR
        edit.setPadding(sheet.dp(16), sheet.dp(8), sheet.dp(16), sheet.dp(8))
        sheet.view(edit)
        sheet.row("Save", trailing = "✓") { onSave(edit.text.toString()) }
        sheet.row("Cancel") {}
        sheet.show()
    }

    private fun note(activity: Activity, text: String, warning: Boolean): TextView {
        val view = TextView(activity)
        view.text = text
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        view.setTextColor(activity.getColor(if (warning) R.color.accent else R.color.text_secondary))
        val d = activity.resources.displayMetrics.density
        view.setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (8 * d).toInt())
        return view
    }

    private fun toast(activity: Activity, text: String) {
        Toast.makeText(activity, Lang.t(text), Toast.LENGTH_SHORT).show()
    }
}
