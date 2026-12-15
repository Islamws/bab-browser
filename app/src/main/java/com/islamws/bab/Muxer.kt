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

    fun mux(video: File, audio: File, out: File): Boolean {
        var videoTrack: MediaExtractor? = null
        var audioTrack: MediaExtractor? = null
        var muxer: MediaMuxer? = null
        return try {
            videoTrack = MediaExtractor().apply { setDataSource(video.absolutePath) }
            audioTrack = MediaExtractor().apply { setDataSource(audio.absolutePath) }
            val picture = trackOf(videoTrack, "video/")
            val sound = trackOf(audioTrack, "audio/")
            if (picture < 0 || sound < 0) return false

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
            wrote > 0 && out.length() > 0
        } catch (e: Throwable) {
            false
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

    private fun trackOf(extractor: MediaExtractor, prefix: String): Int {
        for (index in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith(prefix)) return index
        }
        return -1
    }
}
