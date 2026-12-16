package com.islamws.bab

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * A crash should leave something behind. The page callbacks are wrapped so a
 * mistake in them cannot take the app down; this catches what is left, writes
 * it to a file, and Settings can show it, so the next report is a real stack
 * trace instead of a guess.
 */
object CrashLog {

    private const val FILE = "last-crash.txt"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val buffer = StringWriter()
                PrintWriter(buffer).use { writer ->
                    writer.println("Thread: " + thread.name)
                    writer.println("When: " + System.currentTimeMillis())
                    error.printStackTrace(writer)
                }
                File(app.filesDir, FILE).writeText(buffer.toString())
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
                writer.println("Caught: " + label)
                writer.println("When: " + System.currentTimeMillis())
                error.printStackTrace(writer)
            }
            File(context.applicationContext.filesDir, FILE).writeText(buffer.toString())
        } catch (ignored: Throwable) {
            // Nothing useful left to do.
        }
    }

    fun last(context: Context): String? {
        return try {
            val file = File(context.filesDir, FILE)
            if (file.exists()) file.readText() else null
        } catch (e: Exception) {
            null
        }
    }

    fun clear(context: Context) {
        try {
            File(context.filesDir, FILE).delete()
        } catch (e: Exception) {
            // ignore
        }
    }
}
