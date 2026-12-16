package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * An archive is read by Bab itself: what is inside, what the app inside is, and
 * extraction that writes real files without ever leaving the folder it was told
 * to write into.
 */
class ArchivesTest {

    private fun zipOf(vararg entries: Pair<String, String>): File {
        val file = File.createTempFile("bab-archive", ".zip")
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
        return file
    }

    @Test
    fun anArchiveIsRecognisedByNameAndKind() {
        assertTrue(Archives.isArchive("bab apk.zip", null))
        assertTrue(Archives.isArchive("film.RAR", null))
        assertTrue(Archives.isArchive("something", "application/zip"))
        assertFalse(Archives.isArchive("film.mp4", "video/mp4"))
        assertFalse(Archives.isArchive(null, null))
        assertEquals("zip", Archives.ending("a.zip", null))
        assertEquals("rar", Archives.ending("a.rar", null))
    }

    @Test
    fun theListSaysWhatIsInside() {
        val file = zipOf("readme.txt" to "hello", "app.apk" to "not really an apk")
        val entries = Archives.list(file)
        assertEquals(2, entries.size)
        assertEquals(listOf("readme.txt", "app.apk"), entries.map { it.name })
        assertEquals(5L, entries.first().size)
        assertEquals("app.apk", Archives.apkEntry(entries)?.name)
        file.delete()
    }

    @Test
    fun extractionWritesTheFilesItHolds() {
        val file = zipOf("one.txt" to "1", "folder/two.txt" to "22")
        val into = File.createTempFile("bab-out", "")
        into.delete()
        val written = Archives.extractTo(file, into)
        assertEquals(2, written)
        assertEquals("1", File(into, "one.txt").readText())
        assertEquals("22", File(into, "folder/two.txt").readText())
        into.deleteRecursively()
        file.delete()
    }

    @Test
    fun anEntryCannotClimbOutOfTheFolder() {
        val file = zipOf("../escaped.txt" to "no", "safe.txt" to "yes")
        val into = File.createTempFile("bab-out", "")
        into.delete()
        Archives.extractTo(file, into)
        assertFalse("an archive must not write outside its folder", File(into.parentFile, "escaped.txt").exists())
        assertTrue(File(into, "safe.txt").exists())
        into.deleteRecursively()
        file.delete()
    }

    @Test
    fun oneEntryCanBeTakenOutOnItsOwn() {
        val file = zipOf("app.apk" to "payload", "other.txt" to "x")
        val entry = Archives.apkEntry(Archives.list(file))!!
        val target = File.createTempFile("bab-one", ".apk")
        assertTrue(Archives.extractOne(file, entry, target))
        assertEquals("payload", target.readText())
        target.delete()
        file.delete()
    }

    @Test
    fun aZipWithNoApkHasNothingToInstall() {
        val file = zipOf("a.txt" to "a")
        assertNull(Archives.apkEntry(Archives.list(file)))
        file.delete()
    }
}
