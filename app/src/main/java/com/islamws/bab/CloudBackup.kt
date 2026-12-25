package com.islamws.bab

import org.json.JSONArray
import org.json.JSONObject

/**
 * What goes into the phone's own Google backup when he turns it on, and what
 * comes back on a new phone signed in to the same Google account.
 *
 * Kept: bookmarks and history (as Bab's backup file), the open tabs and every
 * setting, spaces, home-screen web apps, per-site choices, read later and the
 * extensions. Never kept: cookies and site logins, the download queue, caches
 * and crash notes, which belong to this phone.
 *
 * Saved passwords are sealed with a key that cannot leave this phone's
 * keystore, so the sealed file would be useless on another one. They go in
 * opened, but only when Android says the backup itself is end-to-end
 * encrypted with his screen lock (or is a cable/Wi-Fi move to his new phone);
 * on the new phone they are sealed again with that phone's own key.
 */
object CloudBackup {

    /** The folder, inside Bab's files, that holds what is built for one backup. */
    const val STAGE = "cloud_backup"
    const val LIBRARY_FILE = "library.json"
    const val PASSWORDS_FILE = "passwords.json"

    /** Settings files copied as they are. Never bab_passwords: see above. */
    val PREF_FILES = listOf("bab", "bab_spaces", "bab_site_perms", "bab_site_text", "bab_webapps")

    /** Files under Bab's files folder copied as they are. */
    val FILES = listOf("read_later.json", "extensions.json")

    /** Folders under Bab's files folder copied as they are. */
    val FOLDERS = listOf("webapps")

    // The values of BackupAgent.FLAG_CLIENT_SIDE_ENCRYPTION_ENABLED and
    // FLAG_DEVICE_TO_DEVICE_TRANSFER, kept here so the rule can be tested.
    const val ENCRYPTED = 1
    const val DEVICE_TO_DEVICE = 2

    /**
     * Whether passwords may go into this backup: he allowed it, and the
     * backup is either encrypted with his screen lock or goes straight to his
     * new phone. Android before 9 cannot say, so they stay out there.
     */
    fun passwordsAllowed(withPasswords: Boolean, sdk: Int, transportFlags: Int): Boolean {
        if (!withPasswords || sdk < 28) return false
        return transportFlags and (ENCRYPTED or DEVICE_TO_DEVICE) != 0
    }

    fun passwordsToJson(list: List<Passwords.Entry>): String {
        val array = JSONArray()
        list.forEach {
            array.put(JSONObject().put("host", it.host).put("user", it.user).put("password", it.password))
        }
        return JSONObject().put("app", "bab").put("passwords", array).toString()
    }

    /** Site, user name and password of each saved login in [text]. */
    fun passwordsFromJson(text: String): List<Triple<String, String, String>> {
        val array = try {
            JSONObject(text).optJSONArray("passwords") ?: return emptyList()
        } catch (e: Exception) {
            return emptyList()
        }
        val out = ArrayList<Triple<String, String, String>>()
        for (i in 0 until array.length()) {
            val entry = array.optJSONObject(i) ?: continue
            val host = entry.optString("host")
            val password = entry.optString("password")
            if (host.isBlank() || password.isEmpty()) continue
            out.add(Triple(host, entry.optString("user"), password))
        }
        return out
    }
}
