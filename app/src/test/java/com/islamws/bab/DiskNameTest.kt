package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The name a file is written under has to be readable by other apps: decoded,
 * with a real ending, and nothing a file system refuses.
 */
class DiskNameTest {

    private val arabic = "%D9%85%D8%B4%D8%A7%D9%87%D8%AF%D8%A9-%D9%85%D8%B3%D9%84%D8%B3%D9%84"

    @Test
    fun anEncodedNameIsDecodedAndGivenTheEndingOfItsKind() {
        val name = Urls.diskName(arabic, "https://cdn.example.com/stream/1", "video/mp4")
        assertFalse("the name is still encoded: " + name, name.contains("%"))
        assertTrue(name, name.startsWith("مشاهدة-مسلسل"))
        assertTrue(name, name.endsWith(".mp4"))
    }

    @Test
    fun anEndingFromTheAddressIsUsedWhenTheKindIsUnknown() {
        val name = Urls.diskName("episode-15", "https://cdn.example.com/a/episode-15.MKV?x=1", null)
        assertTrue(name, name.endsWith(".mkv"))
        assertFalse(name, name.contains("?"))
    }

    @Test
    fun aServerNameKeepsItsOwnEndingInLowerCase() {
        assertEquals("Film.mp4", Urls.diskName("Film.MP4", "https://a/b", "video/mp4"))
        assertTrue(Urls.diskName("Film.MP4", "https://a/b", null).endsWith(".mp4"))
    }

    @Test
    fun nothingAFileSystemRefusesSurvives() {
        val name = Urls.diskName("a/b:c*d?e\"f<g>h|i", "https://a/b", "application/pdf")
        listOf('/', ':', '*', '?', '"', '<', '>', '|').forEach { bad ->
            assertFalse("a file name cannot contain " + bad + ": " + name, name.contains(bad))
        }
        assertTrue(name, name.endsWith(".pdf"))
    }

    @Test
    fun aNameThatIsOnlyNumbersBecomesSomethingReadable() {
        val name = Urls.diskName("12345", "https://mycima.fly/12345", "video/mp4")
        assertTrue(name, name.contains("mycima"))
        assertTrue(name, name.endsWith(".mp4"))
    }

    @Test
    fun anEmptyNameStillGetsAnEnding() {
        val name = Urls.diskName(null, "https://example.com/", null)
        assertTrue(name, name.endsWith(".bin"))
        assertTrue(name, name.isNotBlank())
    }
}
