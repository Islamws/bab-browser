package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IdmSixTest {

    // 1. Numbered links

    @Test
    fun aNumberedPatternBecomesEveryAddressKeepingTheZeros() {
        val links = PasteLinks.expand("https://x.org/pic[01-12].jpg")
        assertEquals(12, links.size)
        assertEquals("https://x.org/pic01.jpg", links.first())
        assertEquals("https://x.org/pic12.jpg", links.last())
    }

    @Test
    fun noZerosMeansPlainNumbersAndBracketsMultiply() {
        assertEquals(
            listOf("https://x.org/8.mp3", "https://x.org/9.mp3", "https://x.org/10.mp3"),
            PasteLinks.expand("https://x.org/[8-10].mp3")
        )
        assertEquals(6, PasteLinks.expand("https://x.org/s[1-2]/e[1-3].mp4").size)
    }

    @Test
    fun theAddBoxCountsAPatternAsItsLinks() {
        val read = PasteLinks.read("https://x.org/a[1-5].zip\nhttps://x.org/a3.zip")
        assertEquals(5, read.links.size)
        assertEquals(1, read.duplicates)
    }

    @Test
    fun aHugeRangeIsLeftAloneAndPlainLinksAreUntouched() {
        assertEquals(listOf("https://x.org/[1-999999]"), PasteLinks.expand("https://x.org/[1-999999]"))
        assertEquals(listOf("https://x.org/a.zip"), PasteLinks.expand("https://x.org/a.zip"))
    }

    // 2. Queue stop time

    @Test
    fun aStopTimeIsKeptLikeAStartTime() {
        val items = listOf(Schedules.Item(5000L, Schedules.KIND_STOP, 0L, "stop the queue"))
        val back = Schedules.decode(Schedules.encode(items))
        assertEquals(1, back.size)
        assertEquals(Schedules.KIND_STOP, back[0].kind)
        assertEquals(5000L, back[0].at)
    }

    // 3. Comparing fingerprints

    @Test
    fun theAlgorithmIsReadFromTheFingerprintsLength() {
        assertEquals("MD5", Fingerprint.algorithmFor("D41D8CD98F00B204E9800998ECF8427E"))
        assertEquals("SHA-1", Fingerprint.algorithmFor("da39a3ee5e6b4b0d3255bfef95601890afd80709"))
        assertEquals("SHA-256", Fingerprint.algorithmFor("e3b0c442 98fc1c14 9afbf4c8 996fb924 27ae41e4 649b934c a495991b 7852b855"))
        assertNull(Fingerprint.algorithmFor("not a hash"))
        assertNull(Fingerprint.algorithmFor("abc"))
    }

    @Test
    fun md5OfNothingMatchesWhatSitesPrint() {
        val md5 = Fingerprint.digest("".byteInputStream(), "MD5")
        assertTrue(Fingerprint.matches("D4:1D:8C:D9:8F:00:B2:04:E9:80:09:98:EC:F8:42:7E", md5))
        assertFalse(Fingerprint.matches("00000000000000000000000000000000", md5))
        assertFalse(Fingerprint.matches("", md5))
    }

    // 5. Site logins

    @Test
    fun aLoginGoesOnlyToItsSiteAndOnlyOverHttps() {
        val saved = listOf(SiteLogins.Entry("files.example.com", "me", "secret"))
        val header = SiteLogins.headerFor("https://files.example.com/a.zip", saved)
        assertEquals("Basic " + java.util.Base64.getEncoder().encodeToString("me:secret".toByteArray()), header)
        assertEquals(header, SiteLogins.headerFor("https://www.files.example.com:8443/a.zip", saved))
        assertNull(SiteLogins.headerFor("http://files.example.com/a.zip", saved))
        assertNull(SiteLogins.headerFor("https://example.com/a.zip", saved))
        assertNull(SiteLogins.headerFor("https://evilfiles.example.com.attacker.net/a.zip", saved))
    }

    @Test
    fun aSiteIsReadFromWhateverHeTyped() {
        assertEquals("files.example.com", SiteLogins.site("https://WWW.Files.Example.com:443/path?q=1"))
        assertEquals("files.example.com", SiteLogins.site("files.example.com"))
    }

    // 6. Export and import

    private fun job(id: Long, url: String, status: String) =
        Job(id, url, "f$id", null, 0, 0, status, null, null, id)

    @Test
    fun theListExportsOneLinkALineAndComesBack() {
        val jobs = listOf(
            job(1, "https://x.org/done.zip", Jobs.DONE),
            job(2, "https://x.org/wait.zip", Jobs.QUEUED),
            job(3, "https://x.org/wait.zip", Jobs.PAUSED),
            job(4, "blob:nothing", Jobs.FAILED)
        )
        val text = LinkList.export(jobs, "2026-12-30 10:00")
        assertTrue(text.startsWith("# Bab download links"))
        assertEquals(listOf("https://x.org/wait.zip", "https://x.org/done.zip"), LinkList.read(text))
    }
}
