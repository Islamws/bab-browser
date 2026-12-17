package com.islamws.bab

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/**
 * The sound out of a film, saved as it is.
 *
 * The track is copied sample for sample into a new container: nothing is
 * decoded, nothing is re-encoded, so what he gets is exactly the audio the post
 * carried. Used when he asks for the sound of a post rather than its picture.
 */
object Remux {

    /** The mark a job carries when it wants the sound rather than the film. */
    const val SOUND = "sound"

    const val FAILED_NOTE = "The sound could not be taken out of the film"

    fun sound(film: File, out: File): Boolean {
        var extractor: MediaExtractor? = null
        var muxer: MediaMuxer? = null
        var started = false
        try {
            extractor = MediaExtractor()
            extractor.setDataSource(film.absolutePath)
            var track = -1
            var format: MediaFormat? = null
            for (index in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(index)
                val mime = candidate.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    track = index
                    format = candidate
                    break
                }
            }
            if (track < 0 || format == null) return false
            extractor.selectTrack(track)
            muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val into = muxer.addTrack(format)
            muxer.start()
            started = true
            val buffer = ByteBuffer.allocate(1 shl 20)
            val info = MediaCodec.BufferInfo()
            while (true) {
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = extractor.sampleTime
                info.flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else {
                    0
                }
                muxer.writeSampleData(into, buffer, info)
                extractor.advance()
            }
            return out.length() > 0
        } catch (e: Throwable) {
            return false
        } finally {
            try {
                if (started) muxer?.stop()
            } catch (ignored: Throwable) {
                // Nothing was written, or it was already closed.
            }
            try {
                muxer?.release()
            } catch (ignored: Throwable) {
                // already gone
            }
            try {
                extractor?.release()
            } catch (ignored: Throwable) {
                // already gone
            }
            if (out.length() <= 0) out.delete()
        }
    }
}
