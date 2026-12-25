package com.islamws.bab

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.app.backup.FullBackupDataOutput
import android.os.Build
import android.os.ParcelFileDescriptor
import java.io.File

/**
 * Hands Android the backup described in CloudBackup, and puts it back on a
 * new phone. Nothing is handed over unless he turned "Back up to Google" on.
 */
class BabBackupAgent : BackupAgent() {

    // Only the full (Auto Backup) path is used.
    override fun onBackup(oldState: ParcelFileDescriptor?, data: BackupDataOutput?, newState: ParcelFileDescriptor?) = Unit
    override fun onRestore(data: BackupDataInput?, appVersionCode: Int, newState: ParcelFileDescriptor?) = Unit

    override fun onFullBackup(data: FullBackupDataOutput) {
        Prefs.init(this)
        if (!Prefs.cloudBackup) return
        val stage = File(filesDir, CloudBackup.STAGE)
        try {
            stage.deleteRecursively()
            stage.mkdirs()
            val library = File(stage, CloudBackup.LIBRARY_FILE)
            library.writeText(Backup.export(Db.get(this)))
            fullBackupFile(library, data)

            val flags = if (Build.VERSION.SDK_INT >= 28) data.transportFlags else 0
            if (CloudBackup.passwordsAllowed(Prefs.cloudBackupPasswords, Build.VERSION.SDK_INT, flags)) {
                val saved = Passwords.list(this)
                if (saved.isNotEmpty()) {
                    val file = File(stage, CloudBackup.PASSWORDS_FILE)
                    file.writeText(CloudBackup.passwordsToJson(saved))
                    fullBackupFile(file, data)
                }
            }

            val prefsDir = File(dataDir, "shared_prefs")
            CloudBackup.PREF_FILES.forEach { name ->
                val file = File(prefsDir, "$name.xml")
                if (file.isFile) fullBackupFile(file, data)
            }
            CloudBackup.FILES.forEach { name ->
                val file = File(filesDir, name)
                if (file.isFile) fullBackupFile(file, data)
            }
            CloudBackup.FOLDERS.forEach { name ->
                File(filesDir, name).listFiles()?.filter { it.isFile }?.forEach { fullBackupFile(it, data) }
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "building the Google backup", e)
        } finally {
            // The opened passwords are on the disk only while Android reads them.
            stage.deleteRecursively()
        }
    }

    override fun onRestoreFinished() {
        super.onRestoreFinished()
        val stage = File(filesDir, CloudBackup.STAGE)
        try {
            Prefs.init(this)
            File(stage, CloudBackup.LIBRARY_FILE).takeIf { it.isFile }?.let {
                Backup.import(Db.get(this), it.readText())
            }
            File(stage, CloudBackup.PASSWORDS_FILE).takeIf { it.isFile }?.let { file ->
                CloudBackup.passwordsFromJson(file.readText()).forEach { (host, user, password) ->
                    Passwords.save(this, host, user, password)
                }
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "restoring the Google backup", e)
        } finally {
            stage.deleteRecursively()
        }
    }
}
