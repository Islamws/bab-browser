package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What the sheet offers him, and what the files are called once he picks.
 * The order matters: the first row is the best copy TikTok serves without a
 * watermark, and nothing that carries one is ever put in front of him.
 */
class TikTokAskTest {

    private fun copy(label: String, height: Int, watermark: Boolean = false) =
        TikTok.Copy(label, "https://cdn.example/" + label + ".mp4", height, watermark)

    private fun post(
        copies: List<TikTok.Copy>,
        photos: List<String> = emptyList(),
        audio: String? = null
    ): TikTok.Post = TikTok.Post(
        copies = copies,
        audio = audio,
        photos = photos,
        onlyWatermarked = copies.isNotEmpty() && copies.all { it.watermark }
    )

    @Test
    fun theBestCopyComesFirstAndTheSoundAfterIt() {
        val video = post(
            listOf(copy("1080p", 1080), copy("720p", 720), copy(TikTok.WATERMARK, 1080, true)),
            audio = "https://cdn.example/sound.mp3"
        )
        val options = TikTokAsk.options(video)
        assertEquals(listOf("1080p", "720p", TikTok.WATERMARK, "Audio only"), options.map { it.label })
        assertEquals(TikTokAsk.Kind.VIDEO, options.first().kind)
        assertFalse(options.first().watermark)
        assertEquals(TikTokAsk.Kind.AUDIO, options.last().kind)
        assertNull("two things to choose between means a sheet", TikTokAsk.only(video))
    }

    @Test
    fun aWatermarkedCopyIsNamedAsOneAndNeverLeads() {
        val onlyMarked = post(listOf(copy(TikTok.WATERMARK, 1080, true)))
        val options = TikTokAsk.options(onlyMarked)
        assertEquals(TikTok.WATERMARK, options.first().label)
        assertTrue(options.first().watermark)
        assertTrue(options.first().detail, options.first().detail.contains("watermark"))
        assertTrue(TikTokAsk.said(options.first()).contains("watermark"))
    }

    @Test
    fun oneThingOnOfferMeansNoChoiceAtAll() {
        val photoPost = post(emptyList(), photos = listOf("https://cdn.example/a.jpg", "https://cdn.example/b.jpg"))
        val single = TikTokAsk.only(photoPost)
        assertEquals(TikTokAsk.Kind.PHOTOS, single?.kind)
        assertEquals("Photos (2)", single?.label)

        val oneCopy = post(listOf(copy("1080p", 1080)))
        // A film and its sound are two choices, so this one is still a sheet.
        assertNull(TikTokAsk.only(oneCopy))
        assertEquals(2, TikTokAsk.options(oneCopy).size)
    }

    @Test
    fun theFilesAreNamedSoTheirOrderIsOnThem() {
        val video = TikTokAsk.Option(TikTokAsk.Kind.VIDEO, "1080p", "", "https://cdn.example/v.mp4")
        assertEquals("tiktok-7301234567890.mp4", TikTokAsk.fileName("7301234567890", video))
        assertEquals("video/mp4", TikTokAsk.mime(video))

        val marked = TikTokAsk.Option(TikTokAsk.Kind.VIDEO, TikTok.WATERMARK, "", "https://cdn.example/v.mp4", true)
        assertEquals("tiktok-7301234567890-watermarked.mp4", TikTokAsk.fileName("7301234567890", marked))

        val sound = TikTokAsk.Option(TikTokAsk.Kind.AUDIO, "Audio only", "", "https://cdn.example/v.mp4")
        assertEquals("tiktok-7301234567890.m4a", TikTokAsk.fileName("7301234567890", sound))
        assertEquals("audio/mp4", TikTokAsk.mime(sound))

        val photos = TikTokAsk.Option(TikTokAsk.Kind.PHOTOS, "Photos (2)", "", null)
        assertEquals("tiktok-7301234567890-1.jpg", TikTokAsk.fileName("7301234567890", photos, 0))
        assertEquals("tiktok-7301234567890-2.jpg", TikTokAsk.fileName("7301234567890", photos, 1))
        assertEquals("image/jpeg", TikTokAsk.mime(photos))
    }

    @Test
    fun whatHeIsToldSaysWatermarkOnlyWhenThereIsOne() {
        val clean = TikTokAsk.Option(TikTokAsk.Kind.VIDEO, "1080p", "", "https://cdn.example/v.mp4")
        assertTrue(TikTokAsk.said(clean).contains("without a watermark"))
        assertFalse(TikTokAsk.said(clean).contains("only served"))
        assertTrue(TikTokAsk.said(clean).contains("1080p"))
        val marked = TikTokAsk.Option(TikTokAsk.Kind.VIDEO, TikTok.WATERMARK, "", "https://cdn.example/v.mp4", true)
        assertFalse("a watermarked copy is never called clean", TikTokAsk.said(marked).contains("without a watermark"))
        val sound = TikTokAsk.Option(TikTokAsk.Kind.AUDIO, "Audio only", "", "https://cdn.example/v.mp4")
        assertTrue(TikTokAsk.said(sound).contains("m4a"))
        val photos = TikTokAsk.Option(TikTokAsk.Kind.PHOTOS, "Photos (1)", "", null)
        assertEquals("Saving 1 picture", TikTokAsk.said(photos, 1))
        assertEquals("Saving 3 pictures", TikTokAsk.said(photos, 3))
    }

    @Test
    fun aPhotoPostOffersNoSoundOfItsOwnFilm() {
        // A photo set has no film to take a track out of, so no audio row.
        val photos = post(emptyList(), photos = listOf("https://cdn.example/a.jpg"))
        assertEquals(listOf(TikTokAsk.Kind.PHOTOS), TikTokAsk.options(photos).map { it.kind })
    }
}
