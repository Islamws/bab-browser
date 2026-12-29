package com.islamws.bab

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Saved logins, encrypted with a key that never leaves the phone's keystore.
 * Nothing here is written in the clear and nothing leaves the device: the store
 * is a small encrypted file, one entry per site and user name.
 */
object Passwords {

    private const val FILE = "bab_passwords"
    private const val ALIAS = "bab.passwords"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    data class Entry(val host: String, val user: String, val password: String, val added: Long)

    /** The site as it should be compared: no www, no port, lower case. */
    fun site(host: String?): String = (host ?: "")
        .lowercase()
        .removePrefix("www.")
        .substringBefore(':')
        .trim()

    fun matches(stored: String, host: String?): Boolean = site(stored) == site(host)

    fun list(context: Context): List<Entry> {
        val out = ArrayList<Entry>()
        try {
            prefs(context).all.forEach { (_, value) ->
                val text = decrypt(value as? String ?: return@forEach) ?: return@forEach
                try {
                    val json = JSONObject(text)
                    out.add(
                        Entry(
                            json.optString("host"),
                            json.optString("user"),
                            json.optString("password"),
                            json.optLong("added")
                        )
                    )
                } catch (e: Exception) {
                    // A damaged entry is skipped, not shown as rubbish.
                }
            }
        } catch (e: Throwable) {
            CrashLog.record(context, "reading the saved passwords", e)
        }
        return out.sortedByDescending { it.added }
    }

    fun find(context: Context, host: String?): Entry? = list(context).firstOrNull { matches(it.host, host) }

    fun save(context: Context, host: String, user: String, password: String): Boolean {
        return try {
            val clean = site(host)
            if (clean.isEmpty() || password.isEmpty()) return false
            val json = JSONObject()
                .put("host", clean)
                .put("user", user)
                .put("password", password)
                .put("added", System.currentTimeMillis())
            val sealed = encrypt(json.toString()) ?: return false
            prefs(context).edit().putString(clean + "|" + user, sealed).apply()
            true
        } catch (e: Throwable) {
            CrashLog.record(context, "saving a password", e)
            false
        }
    }

    fun delete(context: Context, entry: Entry): Boolean {
        return try {
            prefs(context).edit().remove(site(entry.host) + "|" + entry.user).apply()
            true
        } catch (e: Throwable) {
            CrashLog.record(context, "deleting a saved password", e)
            false
        }
    }

    fun clear(context: Context) {
        try {
            prefs(context).edit().clear().apply()
        } catch (e: Throwable) {
            CrashLog.record(context, "clearing the saved passwords", e)
        }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** The key lives in the phone's keystore and is created on first use. */
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return generator.generateKey()
    }

    internal fun encrypt(plain: String): String? {
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val sealed = cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            Base64.encodeToString(sealed, Base64.NO_WRAP)
        } catch (e: Throwable) {
            null
        }
    }

    internal fun decrypt(stored: String): String? {
        return try {
            val bytes = Base64.decode(stored, Base64.NO_WRAP)
            if (bytes.size < 13) return null
            val iv = bytes.copyOfRange(0, 12)
            val body = bytes.copyOfRange(12, bytes.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(body), Charsets.UTF_8)
        } catch (e: Throwable) {
            null
        }
    }
}
