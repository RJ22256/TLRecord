package com.tlrecord.app.record

import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import java.io.File
import java.nio.ByteBuffer

/**
 * Copies the H.264 and AAC streams of a TikTok LIVE FLV into an MP4 with Android's MediaMuxer.
 * No re-encoding: it rewrites containers only, so it's fast and lossless.
 */
object FlvToMp4 {
    private const val TAG = "TLRecord"

    /** Returns the duration in ms, or null if the file isn't H.264 or couldn't be converted. */
    fun convert(input: File, output: File): Long? {
        output.delete()
        // Pass 1: find the codec setup, which TikTok sends at the start of the stream.
        var avc: Flv.AvcConfig? = null
        var asc: ByteArray? = null
        var otherVideo = false
        var seen = 0
        input.inputStream().use { stream ->
            Flv.readTags(stream) { tag ->
                when (tag.type) {
                    Flv.VIDEO -> when {
                        !Flv.isAvc(tag.data) -> otherVideo = true
                        Flv.avcPacketType(tag.data) == 0 && avc == null -> avc = Flv.parseAvcConfig(tag.data, 5)
                    }
                    Flv.AUDIO -> if (Flv.isAac(tag.data) && Flv.aacPacketType(tag.data) == 0 && asc == null) {
                        asc = tag.data.copyOfRange(2, tag.data.size)
                    }
                }
                seen++
                !(avc != null && asc != null) && seen < 3_000
            }
        }
        val config = avc
        if (config == null) {
            Log.i(TAG, "${input.name}: no H.264 setup found${if (otherVideo) " (stream uses another codec)" else ""}")
            return null
        }
        val (width, height) = Flv.spsSize(config.sps.first()) ?: run {
            Log.w(TAG, "${input.name}: couldn't read the frame size")
            return null
        }

        val muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setByteBuffer("csd-0", ByteBuffer.wrap(Flv.START_CODE + config.sps.first()))
                setByteBuffer("csd-1", ByteBuffer.wrap(Flv.START_CODE + config.pps.first()))
            }
            val videoTrack = muxer.addTrack(videoFormat)
            val audioTrack = asc?.let { a ->
                val (rate, channels) = Flv.parseAudioSpecificConfig(a) ?: return@let -1
                muxer.addTrack(
                    MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, channels).apply {
                        setByteBuffer("csd-0", ByteBuffer.wrap(a))
                    },
                )
            } ?: -1
            muxer.start()

            // Pass 2: copy samples, starting at the first keyframe so the file opens cleanly.
            val info = MediaCodec.BufferInfo()
            var base = -1L
            var lastAudioUs = -1L
            var lastVideoDts = -1L
            var endUs = 0L
            var frames = 0
            input.inputStream().use { stream ->
                Flv.readTags(stream) { tag ->
                    val d = tag.data
                    when {
                        tag.type == Flv.VIDEO && Flv.isAvc(d) && Flv.avcPacketType(d) == 1 -> {
                            val key = Flv.isKeyFrame(d)
                            if (base < 0 && !key) return@readTags true
                            if (base < 0) base = tag.timestampMs
                            val dts = tag.timestampMs - base
                            if (dts < lastVideoDts) return@readTags true
                            lastVideoDts = dts
                            val sample = Flv.toAnnexB(d, 5, config.lengthSize) ?: return@readTags true
                            val ptsUs = (dts + Flv.compositionTimeMs(d)).coerceAtLeast(0) * 1000
                            info.set(0, sample.size, ptsUs, if (key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                            muxer.writeSampleData(videoTrack, ByteBuffer.wrap(sample), info)
                            endUs = maxOf(endUs, ptsUs)
                            frames++
                        }
                        tag.type == Flv.AUDIO && audioTrack >= 0 && base >= 0 && Flv.isAac(d) && Flv.aacPacketType(d) == 1 -> {
                            val us = (tag.timestampMs - base) * 1000
                            if (us < 0 || us < lastAudioUs || d.size <= 2) return@readTags true
                            lastAudioUs = us
                            // MediaMuxer reads heap buffers from the start of their backing array and ignores
                            // slices, so hand it a fresh array holding just the AAC frame.
                            val frame = d.copyOfRange(2, d.size)
                            info.set(0, frame.size, us, MediaCodec.BUFFER_FLAG_KEY_FRAME)
                            muxer.writeSampleData(audioTrack, ByteBuffer.wrap(frame), info)
                            endUs = maxOf(endUs, us)
                        }
                    }
                    true
                }
            }
            if (frames == 0) error("no video frames")
            muxer.stop()
            Log.i(TAG, "${input.name}: wrote $frames frames (${width}x$height) to ${output.name}")
            return endUs / 1000
        } catch (e: Exception) {
            Log.w(TAG, "${input.name}: MP4 conversion failed", e)
            output.delete()
            return null
        } finally {
            runCatching { muxer.release() }
        }
    }
}
