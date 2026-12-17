package com.islamws.bab

import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The one encryption an HLS stream can carry that Bab opens: a plain 16-byte
 * key, AES-128 in CBC mode, one whole part at a time, with the padding the
 * specification asks for.
 *
 * Whether a stream may be opened at all is StreamPlaylist's question. This only
 * turns the bytes the server sent back into the bytes of the film.
 */
object HlsAes {

    const val KEY_BYTES = 16
    const val BLOCK = 16

    /**
     * The IV a part with none of its own gets: its media sequence number, written
     * big-endian into sixteen bytes, as the specification says.
     */
    fun ivFor(sequence: Long): ByteArray {
        val out = ByteArray(BLOCK)
        var value = sequence
        for (index in BLOCK - 1 downTo BLOCK - 8) {
            out[index] = (value and 0xFF).toByte()
            value = value ushr 8
        }
        return out
    }

    /** A 128-bit IV written as hex, the way a playlist gives one. Null when it is not hex. */
    fun ivFrom(hex: String): ByteArray? {
        val digits = hex.trim().removePrefix("0x").removePrefix("0X")
        if (digits.isEmpty() || digits.length > BLOCK * 2) return null
        if (!digits.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
        val padded = digits.padStart(BLOCK * 2, '0')
        return ByteArray(BLOCK) { index ->
            padded.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }

    /**
     * The bytes of an initialisation section, which packagers disagree about:
     * some encrypt it under the key in force and some leave it exactly as it is.
     * The key is tried first, and what came off the wire is kept when the key
     * does not turn it into something that starts like an MP4 box, so a clear
     * init is never mangled and an encrypted one is never left sealed.
     */
    fun initBytes(data: ByteArray, key: ByteArray, iv: ByteArray): ByteArray {
        val opened = decrypt(data, key, iv) ?: return data
        return if (looksLikeInit(opened)) opened else data
    }

    /** An init section starts with a box: its size, then its name. */
    fun looksLikeInit(bytes: ByteArray): Boolean {
        if (bytes.size < 8) return false
        val name = String(bytes, 4, 4, Charsets.US_ASCII)
        return name == "ftyp" || name == "styp" || name == "moov"
    }

    /**
     * One whole encrypted part opened with its key. Null when the key or the IV
     * does not fit, which means the part cannot be trusted: AES-CBC checks its
     * own padding at the end, so a wrong key almost never passes for a right one.
     */
    fun decrypt(data: ByteArray, key: ByteArray, iv: ByteArray): ByteArray? {
        if (key.size != KEY_BYTES || iv.size != BLOCK) return null
        if (data.isEmpty() || data.size % BLOCK != 0) return null
        return try {
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
            cipher.doFinal(data)
        } catch (e: Exception) {
            null
        }
    }
}
