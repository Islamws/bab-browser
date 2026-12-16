package com.islamws.bab

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File

/**
 * Downloads belong in the phone's own Downloads folder, under Bab, where a file
 * manager, the system Downloads app and other apps can all see them. Anything
 * left in the app's private folder is invisible to everything else, which is
 * exactly what happened to his videos: so a finished file is published through
 * MediaStore, the pending flag is cleared only after the copy is complete, and
 * the result is checked before it is reported as saved.
 */
object PublicStorage {

    const val FOLDER = "Bab"

    /** Where a file should end up, in words. */
    fun where(): String = "Downloads/" + FOLDER

    /** Where a file goes now: the folder he picked, or Downloads/Bab. */
    fun whereNow(context: Context): String {
        val chosen = Prefs.saveFolder
        if (chosen.isEmpty()) return where()
        val name = try {
            DocumentsContract.getTreeDocumentId(Uri.parse(chosen))
                .substringAfterLast(':')
                .substringAfterLast('/')
        } catch (e: Throwable) {
            ""
        }
        return if (name.isEmpty()) "the folder you picked" else name
    }

    /** Publishes a finished file into the public Downloads folder, or the folder he picked. */
    fun save(context: Context, source: File, name: String, mime: String?): String? {
        val type = mime ?: guessMime(name)
        val chosen = Prefs.saveFolder
        if (chosen.isNotEmpty()) {
            val saved = saveIntoChosenFolder(context, source, name, type, chosen)
            if (saved != null) return saved
            // Fall through to the default folder rather than lose the file.
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return saveOldWay(source, name, type)
        }
        var uri: android.net.Uri? = null
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, type)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri == null) return null
            context.contentResolver.openOutputStream(uri)?.use { output ->
                source.inputStream().use { input -> input.copyTo(output, 64 * 1024) }
            } ?: return null
            // Only now is the file finished: until this is cleared, Android hides
            // it from every other app.
            val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            val changed = context.contentResolver.update(uri, done, null, null)
            if (changed <= 0) return null
            source.delete()
            uri.toString()
        } catch (e: Throwable) {
            CrashLog.record(context, "saving a download to the Downloads folder", e)
            try {
                uri?.let { context.contentResolver.delete(it, null, null) }
            } catch (ignored: Throwable) {
                // Nothing left to clean.
            }
            null
        }
    }

    /** Writes into the folder he picked with the system picker. */
    private fun saveIntoChosenFolder(
        context: Context,
        source: File,
        name: String,
        type: String,
        tree: String
    ): String? {
        return try {
            val treeUri = android.net.Uri.parse(tree)
            val parent = android.provider.DocumentsContract.buildDocumentUriUsingTree(
                treeUri,
                android.provider.DocumentsContract.getTreeDocumentId(treeUri)
            )
            val document = android.provider.DocumentsContract.createDocument(
                context.contentResolver,
                parent,
                type,
                name
            ) ?: return null
            context.contentResolver.openOutputStream(document)?.use { output ->
                source.inputStream().use { input -> input.copyTo(output, 64 * 1024) }
            } ?: return null
            source.delete()
            document.toString()
        } catch (e: Throwable) {
            CrashLog.record(context, "saving into the chosen folder", e)
            null
        }
    }

    private fun saveOldWay(source: File, name: String, type: String): String? {
        return try {
            val folder = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                FOLDER
            )
            if (!folder.exists()) folder.mkdirs()
            val target = File(folder, name)
            source.copyTo(target, overwrite = true)
            source.delete()
            target.absolutePath
        } catch (e: Throwable) {
            null
        }
    }

    /**
     * Files already downloaded into the app's own folder are moved where they
     * can be seen, and the rows that point at them are updated. A file whose job
     * is still going is left alone.
     */
    fun migrate(context: Context, db: Db): Int {
        var moved = 0
        try {
            val folder = File(context.getExternalFilesDir(null) ?: context.filesDir, "downloads")
            if (!folder.isDirectory) return 0
            val jobs = db.jobs()
            val busy = jobs.filter {
                it.status == Jobs.RUNNING || it.status == Jobs.PAUSED || it.status == Jobs.QUEUED
            }.mapNotNull { it.target }
            folder.listFiles()?.forEach { file ->
                if (!file.isFile) return@forEach
                if (busy.contains(file.absolutePath)) return@forEach
                val job = jobs.firstOrNull { it.target == file.absolutePath }
                val name = job?.name ?: file.name.substringAfter('-', file.name)
                val published = save(context, file, name, job?.mime)
                if (published != null && job != null) {
                    db.setJobTarget(job.id, published)
                    moved++
                }
            }
        } catch (e: Throwable) {
            CrashLog.record(context, "moving old downloads to the Downloads folder", e)
        }
        return moved
    }

    /**
     * Files already on the phone that were written under an encoded name or with
     * no ending at all are renamed to the name they should have had, and the
     * rows follow them, so tapping still opens the same file.
     */
    fun repairNames(context: Context, db: Db): Int {
        var fixed = 0
        try {
            db.jobs().filter { it.status == Jobs.DONE }.forEach { job ->
                val wanted = Urls.diskName(job.name, job.url, job.mime)
                if (wanted == job.name) return@forEach
                val target = job.target
                try {
                    when {
                        target == null -> db.setJobName(job.id, wanted)
                        target.startsWith("content://") -> {
                            val values = ContentValues().apply {
                                put(MediaStore.MediaColumns.DISPLAY_NAME, wanted)
                            }
                            val changed = context.contentResolver.update(
                                android.net.Uri.parse(target),
                                values,
                                null,
                                null
                            )
                            if (changed > 0) {
                                db.setJobName(job.id, wanted)
                                fixed++
                            }
                        }
                        else -> {
                            val file = File(target)
                            if (file.exists()) {
                                val renamed = File(file.parentFile, wanted)
                                if (file.renameTo(renamed)) {
                                    db.setJobTarget(job.id, renamed.absolutePath)
                                    db.setJobName(job.id, wanted)
                                    fixed++
                                }
                            } else {
                                db.setJobName(job.id, wanted)
                            }
                        }
                    }
                } catch (e: Throwable) {
                    CrashLog.record(context, "renaming a saved file", e)
                }
            }
        } catch (e: Throwable) {
            CrashLog.record(context, "repairing saved file names", e)
        }
        return fixed
    }

    /** True for a path inside the app's own folder, which other apps cannot see. */
    fun isPrivatePath(context: Context, path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        if (path.startsWith("content://")) return false
        val folder = (context.getExternalFilesDir(null) ?: context.filesDir).absolutePath
        return path.startsWith(folder)
    }

    fun guessMime(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "ts" -> "video/mp2t"
            "mov" -> "video/quicktime"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "aac" -> "audio/aac"
            "ogg" -> "audio/ogg"
            "wav" -> "audio/wav"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "apk" -> "application/vnd.android.package-archive"
            "m3u8" -> "application/vnd.apple.mpegurl"
            else -> "application/octet-stream"
        }
    }
}
