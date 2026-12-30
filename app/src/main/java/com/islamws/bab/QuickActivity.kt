package com.islamws.bab

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast

/**
 * "Download with Bab" in the share menu, and the ⬇ button in the phone's
 * browser tab: a small sheet over whatever app he is in, with the file's
 * name and size and one tap to download it, without opening Bab. A link to
 * a web page is offered to open in Bab instead.
 */
class QuickActivity : Activity() {

    /** Set while one sheet is swapped for the next, so closing it does not end the window. */
    private var swapping = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        val link = when (intent?.action) {
            Intent.ACTION_SEND -> SharedLink.from(intent.getStringExtra(Intent.EXTRA_TEXT))
            else -> intent?.dataString?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
        }
        if (link == null) {
            Toast.makeText(this, Lang.t("There is no link in what was shared"), Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        check(link)
    }

    private fun check(link: String) {
        val waiting = Panel.sheet(this).title("Download with Bab")
        waiting.row("Checking the link…", sub = Urls.pretty(link))
        waiting.onClosed { if (!swapping) finish() }
        waiting.show()
        val agent = agent()
        val cookie = cookies(link)
        Thread {
            val stream = LinkSniffer.isStream(link)
            val probe = if (stream) null else try {
                LinkSniffer.probe(link, agent, cookie)
            } catch (e: Throwable) {
                null
            }
            val mime = probe?.mime ?: LinkSniffer.mimeFor(link)
            val isFile = stream || (probe != null && LinkSniffer.confirmed(probe, mime))
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                swapping = true
                waiting.dismiss()
                swapping = false
                if (isFile) offerFile(link, if (stream) "video/mp2t" else mime, probe?.size ?: 0L, stream, agent, cookie)
                else offerPage(link)
            }
        }.start()
    }

    private fun offerFile(link: String, mime: String?, size: Long, stream: Boolean, agent: String?, cookie: String?) {
        val name = if (stream) Urls.withEnding(Urls.fileNameFrom(link, null, null), "ts") else Urls.fileNameFrom(link, null, mime)
        val sheet = Panel.sheet(this).title("Download with Bab")
        sheet.row(
            name,
            sub = (if (stream) "Stream" else LinkSniffer.kind(link)) + "  ·  " +
                (if (size > 0) Space.size(size) else Lang.t("Size unknown"))
        )
        sheet.rowIcon("Download", "It goes to Bab's downloads, and you stay where you are", R.drawable.ic_download) {
            val problem = try {
                DownloadService.enqueue(this, link, name, mime, size, agent = agent, cookie = cookie)
            } catch (e: Throwable) {
                CrashLog.record(this, "downloading a shared link", e)
                e.message ?: e.javaClass.simpleName
            }
            Toast.makeText(this, Lang.t(problem ?: "Downloading in Bab"), Toast.LENGTH_SHORT).show()
        }
        sheet.rowIcon("Open in Bab", null, R.drawable.ic_globe) { openInBab(link) }
        sheet.row("Cancel") {}
        sheet.onClosed { finish() }
        sheet.show()
    }

    private fun offerPage(link: String) {
        val sheet = Panel.sheet(this).title("This is a web page, not a file")
        sheet.row(Urls.pretty(link), sub = "Open it in Bab and download what you want from it")
        sheet.rowIcon("Open in Bab", null, R.drawable.ic_globe) { openInBab(link) }
        sheet.row("Cancel") {}
        sheet.onClosed { finish() }
        sheet.show()
    }

    private fun openInBab(link: String) {
        // Google will not sign in inside Bab: the page stays in the browser.
        if (!Prefs.googleInside && GoogleSignIn.isSignIn(link)) {
            Toast.makeText(this, Lang.t("Google sign-in stays in the browser"), Toast.LENGTH_LONG).show()
            return
        }
        try {
            startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(link), this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Throwable) {
            CrashLog.record(this, "opening a shared link in Bab", e)
        }
    }

    private fun agent(): String? = try {
        android.webkit.WebSettings.getDefaultUserAgent(this)
    } catch (e: Throwable) {
        null
    }

    private fun cookies(url: String): String? = try {
        android.webkit.CookieManager.getInstance().getCookie(url)?.takeIf { it.isNotBlank() }
    } catch (e: Throwable) {
        null
    }
}
