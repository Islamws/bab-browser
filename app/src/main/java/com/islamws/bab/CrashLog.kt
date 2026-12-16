package com.islamws.bab

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A crash should leave something behind. The page callbacks are wrapped so a
 * mistake in them cannot take the app down; this catches what is left, writes
 * it to a file, and Settings can show it, so the next report is a real stack
 * trace instead of a guess.
 *
 * Every entry says which build wrote it and when, in words. An entry left over
 * from an older build is marked as such, because a crash he cannot date is a
 * crash he will send again.
 */
object CrashLog {

    private const val FILE = "last-crash.txt"

    /** One stored crash, read back into the parts worth showing. */
    class Report(
        val text: String,
        val versionCode: Int,
        val versionName: String,
        val millis: Long
    ) {
        /** True when this entry was written by the build running now. */
        fun fromThisBuild(): Boolean = versionCode == BuildConfig.VERSION_CODE

        /** The build in words: what wrote it, or that the file does not say. */
        fun buildLabel(): String =
            if (versionName.isBlank()) "an older build" else versionName

        /** The moment in words, never the raw number on its own. */
        fun readable(): String = readableTime(millis)

        /** The same moment without the year, for a line with no room. */
        fun shortReadable(): String = shortTime(millis)
    }

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val buffer = StringWriter()
                PrintWriter(buffer).use { writer ->
                    writer.print(header())
                    writer.println("Thread: " + thread.name)
                    error.printStackTrace(writer)
                }
                File(app.filesDir, FILE).writeText(buffer.toString())
                // The next start must not walk back into the same page: it opens
                // one blank tab and says why, so a bad tab cannot lock him out.
                Prefs.crashedLastRun = true
            } catch (ignored: Throwable) {
                // Nothing useful left to do.
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** For an error the app caught: it is written where Settings can show it. */
    fun record(context: Context, label: String, error: Throwable) {
        try {
            val buffer = StringWriter()
            PrintWriter(buffer).use { writer ->
                writer.print(header())
                writer.println("Caught: " + label)
                error.printStackTrace(writer)
            }
            File(context.applicationContext.filesDir, FILE).writeText(buffer.toString())
        } catch (ignored: Throwable) {
            // Nothing useful left to do.
        }
    }

    /** Which build wrote it and when, in both forms: a number and words. */
    private fun header(): String {
        val now = System.currentTimeMillis()
        return "Bab " + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")\n" +
            "When: " + now + "\n" +
            "At: " + readableTime(now) + "\n"
    }

    fun readableTime(millis: Long): String {
        if (millis <= 0) return "an unknown time"
        return try {
            SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(millis))
        } catch (e: Throwable) {
            "an unknown time"
        }
    }

    fun shortTime(millis: Long): String {
        if (millis <= 0) return "an unknown time"
        return try {
            SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(millis))
        } catch (e: Throwable) {
            "an unknown time"
        }
    }

    fun last(context: Context): String? {
        return try {
            val file = File(context.filesDir, FILE)
            if (!file.exists()) return null
            val text = file.readText()
            if (text.isBlank()) null else text
        } catch (e: Exception) {
            null
        }
    }

    /** The stored crash taken apart, or null when nothing is stored. */
    fun report(context: Context): Report? {
        val text = last(context) ?: return null
        var code = 0
        var name = ""
        var millis = 0L
        text.lineSequence().take(6).forEach { line ->
            val trimmed = line.trim()
            when {
                trimmed.startsWith("Bab ") -> {
                    // "Bab 1.0.37 (37)"
                    val rest = trimmed.removePrefix("Bab ").trim()
                    name = rest.substringBefore("(").trim()
                    val inBrackets = rest.substringAfter("(", "").substringBefore(")").trim()
                    code = inBrackets.toIntOrNull() ?: 0
                }
                trimmed.startsWith("When:") -> millis = trimmed.removePrefix("When:").trim().toLongOrNull() ?: 0L
                trimmed.startsWith("At:") && millis <= 0 -> {
                    // An entry that only carries words still has a time worth showing.
                    millis = 0L
                }
            }
        }
        return Report(text, code, name, millis)
    }

    /** The first line that says what actually went wrong. */
    fun firstLine(report: Report): String {
        val lines = report.text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }
        for (line in lines) {
            if (line.startsWith("Bab ") || line.startsWith("When:") || line.startsWith("At:") ||
                line.startsWith("Thread:") || line.startsWith("Caught:")
            ) {
                continue
            }
            return line.take(90)
        }
        return "No details in the file"
    }

    /**
     * Clears the record for good. The file is deleted and then checked, and if
     * it will not go it is emptied, so the card cannot show a crash that has
     * been cleared.
     */
    fun clear(context: Context): Boolean {
        return try {
            val file = File(context.filesDir, FILE)
            file.delete()
            if (file.exists()) file.writeText("")
            !file.exists() || file.length() == 0L
        } catch (e: Exception) {
            false
        }
    }
}
