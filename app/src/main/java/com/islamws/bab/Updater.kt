package com.islamws.bab

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Bab updating itself from its own releases on GitHub.
 *
 * Every build of main is published to the release tagged "apk" with its
 * build number in the name (bab-1.0.138.apk). Bab asks for that release at
 * most twice a day, and when there is a higher number than its own it offers
 * it. The file is only handed to the installer after Bab has checked that it
 * is Bab (the same package name), newer, and signed with the same key as the
 * Bab already installed: a file that fails any of those is thrown away.
 */
object Updater {

    const val RELEASE = "https://api.github.com/repos/Islamws/bab-browser/releases/tags/apk"
    private const val EVERY_MS = 12L * 60 * 60 * 1000

    class Release(val build: Int, val url: String)

    private val NAMED = Regex("^bab-1\\.0\\.(\\d+)\\.(apk|zip)$")

    /**
     * The newest build the release offers: the highest number in a file name,
     * with the address of that build's APK (the numbered one, or bab.apk, which
     * is always the latest).
     */
    fun pick(json: String): Release? {
        return try {
            val assets = JSONObject(json).optJSONArray("assets") ?: return null
            var best = -1
            var bestApk: String? = null
            var plain: String? = null
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                val url = asset.optString("browser_download_url")
                if (url.isEmpty()) continue
                if (name == "bab.apk") plain = url
                val match = NAMED.find(name) ?: continue
                val build = match.groupValues[1].toIntOrNull() ?: continue
                if (build > best) {
                    best = build
                    bestApk = if (match.groupValues[2] == "apk") url else null
                } else if (build == best && match.groupValues[2] == "apk") {
                    bestApk = url
                }
            }
            if (best < 0) return null
            val url = bestApk ?: plain ?: return null
            Release(best, url)
        } catch (e: Throwable) {
            null
        }
    }

    fun isNewer(current: Int, release: Release?): Boolean = release != null && release.build > current

    fun due(lastCheck: Long, now: Long): Boolean = now - lastCheck >= EVERY_MS || now < lastCheck

    /** Asks GitHub, off the main thread; answers on the main thread with a newer release or null. */
    fun check(activity: Activity, quiet: Boolean, then: (Release?) -> Unit) {
        Prefs.updateCheckedAt = System.currentTimeMillis()
        Thread {
            val found = try {
                val connection = URL(RELEASE).openConnection() as HttpURLConnection
                connection.connectTimeout = 15000
                connection.readTimeout = 15000
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                connection.setRequestProperty("User-Agent", "Bab-updater")
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()
                pick(body)
            } catch (e: Throwable) {
                if (!quiet) CrashLog.record(activity, "checking for an update", e)
                null
            }
            val newer = if (isNewer(BuildConfig.VERSION_CODE, found)) found else null
            activity.runOnUiThread { then(newer) }
        }.start()
    }

    /** The offer, as a sheet: what is new and the one button. */
    fun offer(activity: Activity, release: Release) {
        val sheet = Panel.sheet(activity).title("Bab 1.0." + release.build + " is ready")
        sheet.row("Update now", sub = "You have 1.0." + BuildConfig.VERSION_CODE + ". Your tabs and settings stay.") {
            install(activity, release)
        }
        sheet.row("Later") {}
        sheet.show()
    }

    /** Downloads the build, checks it is really Bab, and hands it to Android's installer. */
    fun install(activity: Activity, release: Release) {
        if (Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(activity, Lang.t("Allow Bab to install updates, then tap Update again"), Toast.LENGTH_LONG).show()
            try {
                activity.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + activity.packageName))
                )
            } catch (e: Throwable) {
                CrashLog.record(activity, "opening the install permission", e)
            }
            return
        }
        Toast.makeText(activity, Lang.t("Downloading Bab 1.0." + release.build + "…"), Toast.LENGTH_SHORT).show()
        Thread {
            val file = File(File(activity.cacheDir, "update").apply { mkdirs() }, "bab-" + release.build + ".apk")
            val problem = try {
                download(release.url, file)
                verify(activity, file, release.build)
            } catch (e: Throwable) {
                CrashLog.record(activity, "downloading an update", e)
                "the download did not finish"
            }
            activity.runOnUiThread {
                if (problem != null) {
                    file.delete()
                    Toast.makeText(activity, Lang.t("Update stopped: $problem"), Toast.LENGTH_LONG).show()
                } else {
                    openInstaller(activity, file)
                }
            }
        }.start()
    }

    private fun download(address: String, into: File) {
        var url = URL(address)
        var hops = 0
        while (true) {
            val connection = url.openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 20000
            connection.readTimeout = 30000
            connection.setRequestProperty("User-Agent", "Bab-updater")
            val code = connection.responseCode
            if (code in 300..399 && hops < 5) {
                val next = connection.getHeaderField("Location") ?: throw IllegalStateException("no location")
                connection.disconnect()
                url = URL(url, next)
                if (url.protocol != "https") throw IllegalStateException("not https")
                hops++
                continue
            }
            if (code != 200) throw IllegalStateException("HTTP $code")
            connection.inputStream.use { input -> into.outputStream().use { input.copyTo(it) } }
            connection.disconnect()
            return
        }
    }

    /** Null when the file is a newer Bab signed by the same key; otherwise why not. */
    @Suppress("DEPRECATION")
    private fun verify(activity: Activity, file: File, build: Int): String? {
        val pm = activity.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val theirs = pm.getPackageArchiveInfo(file.path, flags) ?: return "the file is not an app"
        if (theirs.packageName != activity.packageName) return "the file is not Bab"
        val code = if (Build.VERSION.SDK_INT >= 28) theirs.longVersionCode.toInt() else theirs.versionCode
        if (code <= BuildConfig.VERSION_CODE) return "it is not newer than this Bab"
        if (code != build) return "the file is not the build that was offered"
        val mine = pm.getPackageInfo(activity.packageName, flags)
        val a = signers(theirs)
        val b = signers(mine)
        if (a.isEmpty() || a != b) return "it is not signed by Bab's key"
        return null
    }

    @Suppress("DEPRECATION")
    private fun signers(info: android.content.pm.PackageInfo): Set<String> {
        val raw = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.apkContentsSigners?.toList() ?: emptyList()
        } else {
            info.signatures?.toList() ?: emptyList()
        }
        return raw.map { it.toCharsString() }.toSet()
    }

    private fun openInstaller(activity: Activity, file: File) {
        try {
            val uri = FileProvider.getUriForFile(activity, activity.packageName + ".files", file)
            val intent = Intent(Intent.ACTION_VIEW)
            intent.setDataAndType(uri, "application/vnd.android.package-archive")
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            activity.startActivity(intent)
        } catch (e: Throwable) {
            CrashLog.record(activity, "opening the installer", e)
            Toast.makeText(activity, Lang.t("Android's installer would not open"), Toast.LENGTH_LONG).show()
        }
    }
}
