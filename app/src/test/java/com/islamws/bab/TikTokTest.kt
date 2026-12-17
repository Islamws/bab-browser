package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What Bab reads off a TikTok page, from pages shaped the way TikTok writes
 * them. The point of these is that the day the shape changes, the reading fails
 * here rather than in his hands.
 */
class TikTokTest {

    private fun page(data: String): String = """
        <!DOCTYPE html><html><head><title>t</title></head><body>
        <script id="__UNIVERSAL_DATA_FOR_REHYDRATION__" type="application/json">$data</script>
        </body></html>
    """.trimIndent()

    private val videoPost = """
        {"__DEFAULT_SCOPE__":{"webapp.video-detail":{"statusCode":0,"itemInfo":{"itemStruct":{
        "id":"7301234567890123456",
        "desc":"clip",
        "video":{"width":1080,"height":1920,
          "playAddr":"https://cdn.example/play.mp4",
          "downloadAddr":"https://cdn.example/watermarked.mp4",
          "bitrateInfo":[
            {"Bitrate":900000,"GearName":"normal_720","PlayAddr":{"UrlKey":"bytevc1_720p_900000","Height":1280,"UrlList":["https://cdn.example/720.mp4"]}},
            {"Bitrate":2500000,"GearName":"normal_1080","PlayAddr":{"UrlKey":"bytevc1_1080p_2500000","UrlList":["https://cdn.example/1080.mp4"]}},
            {"Bitrate":400000,"GearName":"normal_540","PlayAddr":{"UrlKey":"bytevc1_540p_400000","UrlList":["https://cdn.example/540.mp4"]}}
          ]},
        "music":{"playUrl":"https://cdn.example/sound.mp3"}
        }}}}}
    """.trimIndent()

    @Test
    fun aVideoPostOffersItsQualitiesBestFirstWithTheWatermarkedCopyLast() {
        val read = TikTok.read(page(videoPost))
        assertTrue(read is TikTok.Read.Found)
        val post = (read as TikTok.Read.Found).post
        assertEquals(listOf("1080p", "720p", "540p", TikTok.WATERMARK), post.copies.map { it.label })
        assertEquals("https://cdn.example/1080.mp4", post.copies.first().url)
        assertTrue("the best copy has to lead", post.copies.first().height >= post.copies[1].height)
        assertEquals("https://cdn.example/watermarked.mp4", post.copies.last().url)
        assertTrue(post.copies.last().watermark)
        assertFalse(post.onlyWatermarked)
        assertEquals("https://cdn.example/sound.mp3", post.audio)
        assertTrue(post.photos.isEmpty())
    }

    @Test
    fun aPostWithOnlyAWatermarkedCopySaysSo() {
        val only = """
            {"__DEFAULT_SCOPE__":{"webapp.video-detail":{"statusCode":0,"itemInfo":{"itemStruct":{
            "id":"1","video":{"width":720,"height":1280,
              "downloadAddr":"https://cdn.example/watermarked.mp4"}
            }}}}}
        """.trimIndent()
        val post = (TikTok.read(page(only)) as TikTok.Read.Found).post
        assertTrue(post.onlyWatermarked)
        assertEquals(TikTok.WATERMARK, post.copies.single().label)
        assertTrue(post.copies.single().watermark)
    }

    @Test
    fun aPostWithNoLadderIsItsOwnPlayCopy() {
        val plain = """
            {"__DEFAULT_SCOPE__":{"webapp.video-detail":{"statusCode":0,"itemInfo":{"itemStruct":{
            "id":"2","video":{"width":720,"height":1280,"playAddr":"https://cdn.example/play.mp4"}
            }}}}}
        """.trimIndent()
        val post = (TikTok.read(page(plain)) as TikTok.Read.Found).post
        assertEquals(1, post.copies.size)
        assertEquals("720p", post.copies.single().label)
        assertFalse(post.copies.single().watermark)
        assertFalse(post.onlyWatermarked)
    }

    @Test
    fun aPhotoPostOffersItsPicturesInThePostsOwnOrder() {
        val photos = """
            {"__DEFAULT_SCOPE__":{"webapp.video-detail":{"statusCode":0,"itemInfo":{"itemStruct":{
            "id":"3","video":{"width":1080,"height":1440},
            "imagePost":{"images":[
              {"displayImage":{"urlList":["https://cdn.example/one.jpg"]}},
              {"displayImage":{"urlList":["https://cdn.example/two.jpg"]}}
            ]},
            "music":{"playUrl":"https://cdn.example/sound.mp3"}
            }}}}}
        """.trimIndent()
        val post = (TikTok.read(page(photos)) as TikTok.Read.Found).post
        assertEquals(listOf("https://cdn.example/one.jpg", "https://cdn.example/two.jpg"), post.photos)
        assertTrue(post.copies.isEmpty())
        assertFalse("a photo set is not a watermarked film", post.onlyWatermarked)
    }

    @Test
    fun aRefusedPostSaysWhyInPlainWords() {
        val denied = """
            {"__DEFAULT_SCOPE__":{"webapp.video-detail":{"statusCode":10204,"itemInfo":{}}}}
        """.trimIndent()
        val read = TikTok.read(page(denied))
        assertTrue(read is TikTok.Read.Refused)
        val reason = (read as TikTok.Read.Refused).reason
        assertEquals(TikTok.NOT_AVAILABLE, reason)
        assertTrue(reason, reason.contains("private"))
        assertFalse(reason, reason.contains("code"))
    }

    @Test
    fun aPageWithNoPostDataIsRefusedRatherThanReadAsEmpty() {
        val read = TikTok.read("<html><body><h1>Something else</h1></body></html>")
        assertTrue(read is TikTok.Read.Refused)
        assertEquals(TikTok.NOT_A_POST, (read as TikTok.Read.Refused).reason)
    }

    @Test
    fun theRecordSaysWhatThePageWasAndWhatItCarried() {
        val record = """
            page: loaded in 1830 ms
            post: the page carried it
            cookies: ttwid, tt_csrf_token, tt_chain_token
            title: TikTok - Make Your Day
            answer: {__DEFAULT_SCOPE__={webapp.video-detail={...}}}
        """.trimIndent()
        assertEquals(
            "Last TikTok post read: the page carried it, cookies ttwid, tt_csrf_token, tt_chain_token",
            TikTok.summary(record)
        )
        val empty = """
            page: loaded in 900 ms, no post data
            post: none
            cookies: none
            title: Just a moment...
            answer: Verifying you are human
        """.trimIndent()
        assertEquals("Last TikTok post read: none, cookies none", TikTok.summary(empty))
        assertNull(TikTok.summary(null))
        assertNull(TikTok.summary("   "))
    }

    @Test
    fun aCheckIsToldApartFromAPostThatIsNotThere() {
        val post = TikTok.Seen(
            "https://www.tiktok.com/@a/video/7301234567890123456",
            "TikTok - Make Your Day",
            true,
            308324,
            "",
            "page: loaded"
        )
        assertFalse(TikTok.askedForACheck(post))
        val saidPost = TikTok.why(post, TikTok.read(page(videoPost))) { false }
        assertTrue(saidPost is TikTok.Read.Found)

        val nothing = page("""{"__DEFAULT_SCOPE__":{}}""")

        // A page that came back as a challenge, not a post.
        val challenge = TikTok.Seen("https://www.tiktok.com/@a/video/1", "Just a moment...", false, 0, "Please verify you are a person")
        assertTrue(TikTok.askedForACheck(challenge))
        val saidChallenge = TikTok.why(challenge, TikTok.readJson(nothing)) { false } as TikTok.Read.Refused
        assertEquals(TikTok.CHECK, saidChallenge.reason)

        // A page with nothing on it, where the post itself is gone.
        val empty = TikTok.Seen("https://www.tiktok.com/@a/video/1", "TikTok", false, 0, "hello")
        assertFalse(TikTok.askedForACheck(empty))
        val saidEmpty = TikTok.why(empty, TikTok.readJson(nothing)) { false } as TikTok.Read.Refused
        assertEquals(TikTok.NOT_AVAILABLE, saidEmpty.reason)

        // ... but if TikTok's own embed answer says the post is there, it was a check.
        val saidThere = TikTok.why(empty, TikTok.readJson(nothing)) { true } as TikTok.Read.Refused
        assertEquals(TikTok.CHECK, saidThere.reason)

        // A refusal with a reason of its own keeps it.
        val denied = page("""{"__DEFAULT_SCOPE__":{"webapp.video-detail":{"statusCode":10204}}}""")
        val saidDenied = TikTok.why(empty, TikTok.read(denied)) { true } as TikTok.Read.Refused
        assertEquals(TikTok.NOT_AVAILABLE, saidDenied.reason)

        // Nothing came back at all.
        val saidNothing = TikTok.why(null, null) { true } as TikTok.Read.Refused
        assertEquals(TikTok.NO_ANSWER, saidNothing.reason)
    }

    @Test
    fun aQualityKeyIsReadWhereverItsNumberSits() {
        // TikTok writes long keys, not only the short "bytevc1_1080p_123" shape.
        val long = """
            {"__DEFAULT_SCOPE__":{"webapp.video-detail":{"statusCode":0,"itemInfo":{"itemStruct":{
            "id":"4","video":{"width":1080,"height":1920,"bitrateInfo":[
              {"PlayAddr":{"UrlKey":"v26044gc0000dcc3kunog65upn6ga810_h264_540p_1462049","UrlList":["https://cdn.example/540.mp4"]}},
              {"PlayAddr":{"UrlKey":"v26044gc0000dcc3kunog65upn6ga810_bytevc1_720p_792397","UrlList":["https://cdn.example/720.mp4"]}}
            ]}}}}}
        """.trimIndent()
        val post = (TikTok.read(page(long)) as TikTok.Read.Found).post
        assertEquals(listOf("720p", "540p"), post.copies.map { it.label })
        assertEquals(720, post.copies.first().height)
    }

    @Test
    fun onlyTikTokAddressesAreTreatedAsPosts() {
        assertTrue(TikTok.isPost("https://www.tiktok.com/@someone/video/7301234567890123456"))
        assertTrue(TikTok.isPost("https://vm.tiktok.com/ZMabc123/"))
        assertTrue(TikTok.isShortLink("https://vm.tiktok.com/ZMabc123/"))
        assertFalse(TikTok.isShortLink("https://www.tiktok.com/@a/video/7301234567890123456"))
        assertFalse(TikTok.isPost("https://nottiktok.com/@a/video/1"))
        assertFalse(TikTok.isPost("https://tiktok.com.evil.example/@a/video/1"))
        assertEquals("7301234567890123456", TikTok.postId("https://www.tiktok.com/@a/video/7301234567890123456?is_from_webapp=1"))
        assertNull(TikTok.postId("https://www.tiktok.com/@a"))
    }

    @Test
    fun thePageJsonIsReadWithItsEscapesAndNumbers() {
        val parsed = MiniJson.parse("""{"a":"line\nbreak \u00e9","b":[1,2.5,true,false,null],"c":{"d":"e"}}""") as Map<*, *>
        assertEquals("line\nbreak é", MiniJson.text(parsed["a"]))
        assertEquals(5, MiniJson.list(parsed["b"]).size)
        assertEquals(2.5, MiniJson.number(MiniJson.list(parsed["b"])[1]))
        assertEquals("e", MiniJson.text(MiniJson.at(parsed, "c")?.get("d")))
        assertNull(MiniJson.at(parsed, "c", "missing"))
        assertNull(MiniJson.at(parsed, "a"))
    }
}
