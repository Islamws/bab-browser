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

    fun sha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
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

    fun sha256(file: File): String? = try {
        if (file.isFile) sha256(file.inputStream()) else null
    } catch (e: Throwable) {
        null
    }
}
