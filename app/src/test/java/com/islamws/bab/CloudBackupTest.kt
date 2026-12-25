package com.islamws.bab

import android.content.Context
import android.content.ContextWrapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class CloudBackupTest {

    @Test
    fun passwordsGoOnlyIntoAnEncryptedBackupOrAMoveToANewPhone() {
        assertTrue(CloudBackup.passwordsAllowed(true, 33, CloudBackup.ENCRYPTED))
        assertTrue(CloudBackup.passwordsAllowed(true, 33, CloudBackup.DEVICE_TO_DEVICE))
        assertFalse("not encrypted", CloudBackup.passwordsAllowed(true, 33, 0))
        assertFalse("he said no", CloudBackup.passwordsAllowed(false, 33, CloudBackup.ENCRYPTED))
        assertFalse("Android 8 cannot tell", CloudBackup.passwordsAllowed(true, 27, CloudBackup.ENCRYPTED))
        // The constants are Android's own.
        assertEquals(android.app.backup.BackupAgent.FLAG_CLIENT_SIDE_ENCRYPTION_ENABLED, CloudBackup.ENCRYPTED)
        assertEquals(android.app.backup.BackupAgent.FLAG_DEVICE_TO_DEVICE_TRANSFER, CloudBackup.DEVICE_TO_DEVICE)
    }

    @Test
    fun passwordsSurviveTheTrip() {
        val text = CloudBackup.passwordsToJson(
            listOf(
                Passwords.Entry("example.com", "me", "s3cret \"quoted\"", 1L),
                Passwords.Entry("", "nobody", "x", 2L)
            )
        )
        assertEquals(listOf(Triple("example.com", "me", "s3cret \"quoted\"")), CloudBackup.passwordsFromJson(text))
        assertEquals(emptyList<Triple<String, String, String>>(), CloudBackup.passwordsFromJson("not json"))
    }

    @Test
    fun theRulesFilesNameExactlyWhatTheAgentHandsOver() {
        val expected = (listOf("file:${CloudBackup.STAGE}/") +
            CloudBackup.FILES.map { "file:$it" } +
            CloudBackup.FOLDERS.map { "file:$it/" } +
            CloudBackup.PREF_FILES.map { "sharedpref:$it.xml" }).toSet()
        val include = Regex("""<include domain="([a-z]+)" path="([^"]+)" />""")
        listOf("data_extraction_rules.xml", "full_backup_content.xml").forEach { name ->
            val xml = File("src/main/res/xml/$name").readText()
            val found = include.findAll(xml).map { "${it.groupValues[1]}:${it.groupValues[2]}" }
            if (name.startsWith("data")) {
                // Once for Google's backup and once for a move to a new phone.
                assertEquals(expected.size * 2, found.count())
            }
            assertEquals(name, expected, found.toSet())
            assertFalse("$name: passwords are never copied sealed", found.any { it.contains("bab_passwords") })
            assertFalse("$name: no database, it holds the download queue", found.any { it.startsWith("database:") })
        }
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:backupAgent=\".BabBackupAgent\""))
        assertTrue(manifest.contains("android:fullBackupOnly=\"true\""))
    }

    @Test
    fun itIsOffUntilHeTurnsItOn() {
        val app = RuntimeEnvironment.getApplication()
        Prefs.init(app)
        assertFalse(Prefs.cloudBackup)
        assertTrue(Prefs.cloudBackupPasswords)
    }

    @Test
    fun aRestoredLibraryLandsInTheBookmarksAndTheStageIsCleared() {
        val app = RuntimeEnvironment.getApplication()
        val stage = File(app.filesDir, CloudBackup.STAGE).apply { mkdirs() }
        File(stage, CloudBackup.LIBRARY_FILE).writeText(
            """{"app":"bab","version":1,"bookmarks":[{"url":"https://restored.example/","title":"Back"}],"history":[]}"""
        )
        val agent = BabBackupAgent()
        val attach = ContextWrapper::class.java.getDeclaredMethod("attachBaseContext", Context::class.java)
        attach.isAccessible = true
        attach.invoke(agent, app)
        agent.onRestoreFinished()
        assertTrue(Db.get(app).bookmarks().any { it.url == "https://restored.example/" })
        assertFalse("nothing opened is left on the disk", stage.exists())
    }
}
