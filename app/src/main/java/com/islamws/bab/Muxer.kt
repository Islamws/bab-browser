package com.islamws.bab

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaMuxer
import android.media.MediaFormat
import java.io.File
import java.nio.ByteBuffer

/**
 * Joins a picture file and a sound file into one mp4.
 *
 * Streams that keep the two apart are common, and without this the saved file
 * plays silently. The samples are written in timestamp order so the sound stays
 * with the picture.
 */
object Muxer {

    /** What a join ended up being, so the row can say the truth about it. */
    class Result(val joined: Boolean, val reason: String?)

    /**
     * The audio kinds an mp4 can carry and Android can decode. Anything else is
     * not joined: a track the player cannot read is worse than a plain picture,
     * because it looks like a broken file instead of a missing sound.
     */
    private val SOUND_IN_MP4 = setOf(
        "audio/mp4a-latm", "audio/aac", "audio/mpeg", "audio/opus", "audio/flac", "audio/amr-wb"
    )

    /** Whether this sound kind can go into an mp4 Bab hands to a player. */
    fun canCarrySound(mime: String?): Boolean = mime != null && mime in SOUND_IN_MP4

    fun mux(video: File, audio: File, out: File): Boolean = tryJoin(video, audio, out).joined

    /** Joins the two, and says what happened and why. */
    fun tryJoin(video: File, audio: File, out: File): Result {
        var videoTrack: MediaExtractor? = null
        var audioTrack: MediaExtractor? = null
        var muxer: MediaMuxer? = null
        return try {
            videoTrack = MediaExtractor().apply { setDataSource(video.absolutePath) }
            audioTrack = MediaExtractor().apply { setDataSource(audio.absolutePath) }
            val picture = trackOf(videoTrack, "video/")
            val sound = trackOf(audioTrack, "audio/")
            if (picture < 0 || sound < 0) return Result(false, "the parts had no sound track")
            val soundMime = audioTrack.getTrackFormat(sound).getString(MediaFormat.KEY_MIME) ?: ""
            if (!canCarrySound(soundMime)) {
                return Result(false, "this source's sound is " + soundMime + ", which Bab cannot put in an mp4")
            }

            muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val pictureOut = muxer.addTrack(videoTrack.getTrackFormat(picture))
            val soundOut = muxer.addTrack(audioTrack.getTrackFormat(sound))
            muxer.start()
            videoTrack.selectTrack(picture)
            audioTrack.selectTrack(sound)

            val buffer = ByteBuffer.allocateDirect(1024 * 1024)
            val info = MediaCodec.BufferInfo()
            var pictureTime = videoTrack.sampleTime
            var soundTime = audioTrack.sampleTime
            var wrote = 0L

            while (pictureTime >= 0 || soundTime >= 0) {
                val takePicture = when {
                    pictureTime < 0 -> false
                    soundTime < 0 -> true
                    else -> pictureTime <= soundTime
                }
                val source = if (takePicture) videoTrack else audioTrack
                val destination = if (takePicture) pictureOut else soundOut
                buffer.clear()
                val size = source.readSampleData(buffer, 0)
                if (size < 0) break
                info.set(0, size, source.sampleTime, source.sampleFlags)
                muxer.writeSampleData(destination, buffer, info)
                wrote += size
                source.advance()
                if (takePicture) {
                    pictureTime = videoTrack.sampleTime
                } else {
                    soundTime = audioTrack.sampleTime
                }
            }
            muxer.stop()
            if (wrote <= 0L || out.length() <= 0L) return Result(false, "the join wrote nothing")
            // Prove it before anyone is told it worked: the file has to come
            // back with a picture track and a sound track.
            val check = readBack(out)
            if (!check.first) return Result(false, "the joined file has no picture track")
            if (!check.second) return Result(false, "the joined file has no sound track")
            Result(true, null)
        } catch (e: Throwable) {
            Result(false, e.message ?: "the join failed")
        } finally {
            try {
                muxer?.release()
            } catch (ignored: Throwable) {
                // already released
            }
            try {
                videoTrack?.release()
            } catch (ignored: Throwable) {
                // already released
            }
            try {
                audioTrack?.release()
            } catch (ignored: Throwable) {
                // already released
            }
        }
    }

    /** Reads the finished file back with a real demuxer: picture and sound. */
    private fun readBack(file: File): Pair<Boolean, Boolean> {
        var extractor: MediaExtractor? = null
        return try {
            extractor = MediaExtractor().apply { setDataSource(file.absolutePath) }
            var picture = false
            var sound = false
            for (index in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/")) picture = true
                if (mime.startsWith("audio/")) sound = true
            }
            Pair(picture, sound)
        } catch (e: Throwable) {
            Pair(false, false)
        } finally {
            try {
                extractor?.release()
            } catch (ignored: Throwable) {
                // already released
            }
        }
    }

    private fun trackOf(extractor: MediaExtractor, prefix: String): Int {
        for (index in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith(prefix)) return index
        }
        return -1
    }
}
