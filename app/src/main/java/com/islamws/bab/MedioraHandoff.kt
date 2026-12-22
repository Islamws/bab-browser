package com.islamws.bab

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.Locale

/**
 * Hands a finished download straight to Mediora when it is installed and
 * handles that kind of file.
 *
 * The package list and file types match Mediora's own project configuration
 * and Open-with manifest (`tools/open_with_types.json`), so Bab only offers
 * the shortcut for files Mediora can actually open.
 */
object MedioraHandoff {

    /** What Mediora may be installed as; the first that answers is his app. */
    val PACKAGES = listOf(
        "com.islamws.all_in_one",
        "com.islamws.mediora",
        "com.islamws.mymediaapp",
        "com.islamws.my_media_app",
        "com.example.my_media_app",
        "com.islamws.allinone"
    )

    private val ARCHIVE_MIMES = setOf(
        "application/zip",
        "application/x-zip",
        "application/x-zip-compressed",
        "application/vnd.rar",
        "application/x-rar",
        "application/x-rar-compressed",
        "application/x-7z-compressed",
        "application/x-tar",
        "application/gzip",
        "application/x-gzip",
        "application/x-compressed-tar"
    )

    private val EXTENSIONS = setOf(
        // audio
        "mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "wma", "amr",
        // video
        "mp4", "mkv", "avi", "mov", "webm", "3gp", "flv", "ts", "m4v", "wmv", "mpeg", "mpg",
        // image
        "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif",
        // pdf
        "pdf",
        // archives
        "zip", "rar", "7z", "tar", "gz"
    )

    /** True when Mediora declares support for this file's MIME type or extension. */
    fun canHandle(name: String, mime: String?): Boolean {
        val cleanMime = mime?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (cleanMime.startsWith("audio/") ||
            cleanMime.startsWith("video/") ||
            cleanMime.startsWith("image/") ||
            cleanMime == "application/pdf" ||
            cleanMime in ARCHIVE_MIMES
        ) {
            return true
        }
        val cleanName = name.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
        if (cleanName.endsWith(".tar.gz")) return true
        val dot = cleanName.lastIndexOf('.')
        if (dot <= 0 || dot == cleanName.length - 1) return false
        return cleanName.substring(dot + 1) in EXTENSIONS
    }

    /** First installed Mediora package, or null when none is visible. */
    fun resolvePackage(context: Context): String? {
        val pm = context.packageManager
        for (pkg in PACKAGES) {
            try {
                if (pm.getLaunchIntentForPackage(pkg) != null) return pkg
            } catch (_: Throwable) {
                // Keep checking the remaining candidate names.
            }
        }
        return null
    }

    /** Builds an ACTION_VIEW intent targeting [pkg] for [target], or null if unusable. */
    fun viewIntent(context: Context, pkg: String, target: String, mime: String?): Intent? {
        if (target.isBlank()) return null
        val uri = when {
            target.startsWith("content://") -> Uri.parse(target)
            else -> {
                val file = File(target)
                try {
                    FileProvider.getUriForFile(context, context.packageName + ".files", file)
                } catch (_: Throwable) {
                    Uri.fromFile(file)
                }
            }
        }
        val cleanMime = mime?.substringBefore(';')?.trim()?.ifEmpty { null } ?: "*/*"
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, cleanMime)
            setPackage(pkg)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
