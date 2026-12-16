package com.islamws.bab

import com.github.junrar.Archive
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile

/**
 * What is inside an archive. Bab reads it itself instead of handing it to
 * another app: a zip with the phone's own reader, a rar with a small public
 * domain one. Listing is cheap; extracting writes one entry at a time and says
 * how far it has got.
 */
object Archives {

    class Entry(val name: String, val size: Long, val isDirectory: Boolean)

    /** The endings Bab opens itself. */
    private val ENDINGS = setOf("zip", "rar")

    fun isArchive(name: String?, mime: String?): Boolean = ending(name, mime) != null

    fun ending(name: String?, mime: String?): String? {
        val clean = (name ?: "").lowercase().trim()
        val dot = clean.lastIndexOf('.')
        if (dot > 0) {
            val tail = clean.substring(dot + 1)
            if (tail in ENDINGS) return tail
        }
        val type = (mime ?: "").lowercase()
        return when {
            type.contains("zip") -> "zip"
            type.contains("rar") -> "rar"
            else -> null
        }
    }

    /** The entries in an archive, in the order the archive lists them. */
    fun list(file: File): List<Entry> {
        val ending = ending(file.name, null) ?: throw IllegalArgumentException("Not an archive")
        return when (ending) {
            "rar" -> listRar(file)
            else -> listZip(file)
        }
    }

    private fun listZip(file: File): List<Entry> {
        val entries = ArrayList<Entry>()
        ZipFile(file).use { zip ->
            zip.entries().asSequence().forEach { entry ->
                entries.add(Entry(entry.name, entry.size, entry.isDirectory))
            }
        }
        return entries
    }

    private fun listRar(file: File): List<Entry> {
        val entries = ArrayList<Entry>()
        Archive(file).use { archive ->
            archive.fileHeaders.forEach { header ->
                val name = header.fileName ?: return@forEach
                val size = try {
                    header.fullUnpackSize
                } catch (e: Throwable) {
                    -1L
                }
                entries.add(Entry(name, size, header.isDirectory))
            }
        }
        return entries
    }

    /** The first APK in the archive, if it holds one. */
    fun apkEntry(entries: List<Entry>): Entry? = entries.firstOrNull {
        !it.isDirectory && it.name.lowercase().endsWith(".apk")
    }

    /**
     * Writes every file in the archive into a plain folder, keeping the paths
     * the archive gives, and never letting an entry climb out of it.
     */
    fun extractTo(file: File, into: File, onProgress: (Int, Int) -> Unit = { _, _ -> }): Int {
        val ending = ending(file.name, null) ?: throw IllegalArgumentException("Not an archive")
        var written = 0
        if (!into.exists()) into.mkdirs()
        if (ending == "rar") {
            Archive(file).use { archive ->
                val headers = archive.fileHeaders
                headers.forEachIndexed { index, header ->
                    val name = header.fileName ?: return@forEachIndexed
                    val target = safeTarget(into, name) ?: return@forEachIndexed
                    if (header.isDirectory) {
                        target.mkdirs()
                        return@forEachIndexed
                    }
                    target.parentFile?.mkdirs()
                    FileOutputStream(target).use { out -> archive.extractFile(header, out) }
                    written++
                    onProgress(index + 1, headers.size)
                }
            }
            return written
        }
        ZipFile(file).use { zip ->
            val all = zip.entries().toList()
            all.forEachIndexed { index, entry ->
                val target = safeTarget(into, entry.name)
                if (target != null) {
                    if (entry.isDirectory) {
                        target.mkdirs()
                    } else {
                        target.parentFile?.mkdirs()
                        zip.getInputStream(entry).use { input ->
                            FileOutputStream(target).use { out -> input.copyTo(out, 64 * 1024) }
                        }
                        written++
                    }
                }
                onProgress(index + 1, all.size)
            }
        }
        return written
    }

    /** One entry out of the archive, written to one file. */
    fun extractOne(file: File, entry: Entry, target: File): Boolean {
        val ending = ending(file.name, null) ?: return false
        target.parentFile?.mkdirs()
        if (ending == "rar") {
            Archive(file).use { archive ->
                val header = archive.fileHeaders.firstOrNull { it.fileName == entry.name } ?: return false
                FileOutputStream(target).use { out -> archive.extractFile(header, out) }
            }
            return true
        }
        ZipFile(file).use { zip ->
            val inside = zip.getEntry(entry.name) ?: return false
            zip.getInputStream(inside).use { input ->
                FileOutputStream(target).use { out -> input.copyTo(out, 64 * 1024) }
            }
        }
        return true
    }

    /** A path inside the destination, or null when the entry tries to leave it. */
    private fun safeTarget(into: File, name: String): File? {
        val clean = name.replace('\\', '/').trimStart('/')
        if (clean.isEmpty()) return null
        val target = File(into, clean)
        return try {
            val root = into.canonicalPath + File.separator
            if (target.canonicalPath.startsWith(root)) target else null
        } catch (e: Throwable) {
            null
        }
    }

    /** A size in words, the way the rest of the app says it. */
    fun sizeText(bytes: Long): String = when {
        bytes < 0 -> ""
        bytes < 1024 -> bytes.toString() + " B"
        bytes < 1024 * 1024 -> (bytes / 1024).toString() + " KB"
        bytes < 1024L * 1024 * 1024 -> (bytes / (1024 * 1024)).toString() + " MB"
        else -> String.format(java.util.Locale.US, "%.1f GB", bytes / (1024.0 * 1024 * 1024))
    }
}
