package com.islamws.bab

import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/**
 * The SHA-256 fingerprint of a finished file, shown in its details so he can
 * check a download against the fingerprint a site publishes. Read once, in
 * large chunks, after the file is complete - never during the transfer,
 * where pieces arrive out of order.
 */
object Fingerprint {

    /**
     * The algorithm a published fingerprint was made with, read from its
     * length: 32 hex digits are MD5, 40 SHA-1, 64 SHA-256. Null when it is not
     * a fingerprint at all.
     */
    fun algorithmFor(text: String): String? {
        val clean = clean(text)
        if (clean.isEmpty() || !clean.all { it in '0'..'9' || it in 'a'..'f' }) return null
        return when (clean.length) {
            32 -> "MD5"
            40 -> "SHA-1"
            64 -> "SHA-256"
            else -> null
        }
    }

    /** Spaces, colons and capitals are how sites print them; none of it counts. */
    fun clean(text: String): String = text.trim().lowercase().filter { it != ' ' && it != ':' && it != '-' }

    fun matches(published: String, computed: String): Boolean =
        clean(published).isNotEmpty() && clean(published) == clean(computed)

    fun sha256(input: InputStream): String = digest(input, "SHA-256")

    fun digest(input: InputStream, algorithm: String): String {
        val digest = MessageDigest.getInstance(algorithm)
        val buffer = ByteArray(256 * 1024)
        input.use {
            while (true) {
                val read = it.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
    }

    fun digest(file: File, algorithm: String): String? = try {
        if (file.isFile) digest(file.inputStream(), algorithm) else null
    } catch (e: Throwable) {
        null
    }

    fun sha256(file: File): String? = try {
        if (file.isFile) sha256(file.inputStream()) else null
    } catch (e: Throwable) {
        null
    }
}
