package com.tlrecord.app.record

import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream

/**
 * Minimal FLV reading for TikTok LIVE recordings: tags, the H.264 and AAC configuration
 * records, and the frame size from the SPS. Pure Kotlin, so it's unit tested on the JVM.
 */
object Flv {
    const val AUDIO = 8
    const val VIDEO = 9
    const val SCRIPT = 18
    const val CODEC_AVC = 7
    const val SOUND_AAC = 10

    class Tag(val type: Int, val timestampMs: Long, val data: ByteArray)

    class AvcConfig(val lengthSize: Int, val sps: List<ByteArray>, val pps: List<ByteArray>)

    /** Calls [onTag] for every complete tag until the stream ends or [onTag] returns false. A cut-off final tag is ignored. */
    fun readTags(input: InputStream, onTag: (Tag) -> Boolean) {
        val data = DataInputStream(input.buffered(256 * 1024))
        val header = ByteArray(9)
        try {
            data.readFully(header)
        } catch (e: EOFException) {
            return
        }
        require(header[0] == 'F'.code.toByte() && header[1] == 'L'.code.toByte() && header[2] == 'V'.code.toByte()) { "Not an FLV file" }
        val headerSize = u32(header, 5).toInt()
        if (headerSize > 9) skipFully(data, headerSize - 9)
        val tagHeader = ByteArray(11)
        try {
            skipFully(data, 4) // PreviousTagSize0
            while (true) {
                data.readFully(tagHeader)
                val type = tagHeader[0].toInt() and 0x1F
                val size = u24(tagHeader, 1)
                val timestamp = u24(tagHeader, 4).toLong() or ((tagHeader[7].toLong() and 0xFF) shl 24)
                if (size > 32 * 1024 * 1024) return // corrupt
                val body = ByteArray(size)
                data.readFully(body)
                skipFully(data, 4) // PreviousTagSize
                if (type == AUDIO || type == VIDEO || type == SCRIPT) {
                    if (!onTag(Tag(type, timestamp, body))) return
                }
            }
        } catch (e: EOFException) {
            // Recording stopped mid-tag: everything before it is still good.
        }
    }

    private fun skipFully(input: DataInputStream, count: Int) {
        var left = count
        while (left > 0) {
            val skipped = input.skipBytes(left)
            if (skipped <= 0) {
                input.readByte() // throws EOFException at the end
                left--
            } else {
                left -= skipped
            }
        }
    }

    // --- video tags ---

    fun isKeyFrame(video: ByteArray) = video.isNotEmpty() && (video[0].toInt() shr 4 and 0x07) == 1

    /** True for classic FLV H.264. Enhanced-FLV (HEVC, AV1) and other codecs return false. */
    fun isAvc(video: ByteArray) = video.size >= 5 && (video[0].toInt() and 0x80) == 0 && (video[0].toInt() and 0x0F) == CODEC_AVC

    fun avcPacketType(video: ByteArray) = video[1].toInt() and 0xFF

    /** Composition time offset (PTS − DTS) in ms, a signed 24-bit value. */
    fun compositionTimeMs(video: ByteArray): Int {
        val v = u24(video, 2)
        return if (v and 0x800000 != 0) v or -0x1000000 else v
    }

    fun parseAvcConfig(record: ByteArray, offset: Int = 0): AvcConfig? = runCatching {
        var p = offset + 4
        val lengthSize = (record[p++].toInt() and 0x03) + 1
        val spsCount = record[p++].toInt() and 0x1F
        val sps = List(spsCount) {
            val len = u16(record, p)
            p += 2
            record.copyOfRange(p, p + len).also { p += len }
        }
        val ppsCount = record[p++].toInt() and 0xFF
        val pps = List(ppsCount) {
            val len = u16(record, p)
            p += 2
            record.copyOfRange(p, p + len).also { p += len }
        }
        if (sps.isEmpty() || pps.isEmpty()) null else AvcConfig(lengthSize, sps, pps)
    }.getOrNull()

    /** Rewrites length-prefixed NAL units as Annex-B (start codes), which MediaMuxer expects. */
    fun toAnnexB(payload: ByteArray, offset: Int, lengthSize: Int): ByteArray? {
        val out = java.io.ByteArrayOutputStream(payload.size + 16)
        var p = offset
        while (p + lengthSize <= payload.size) {
            var len = 0
            repeat(lengthSize) { len = (len shl 8) or (payload[p++].toInt() and 0xFF) }
            if (len <= 0 || p + len > payload.size) return null
            out.write(START_CODE)
            out.write(payload, p, len)
            p += len
        }
        return if (out.size() == 0) null else out.toByteArray()
    }

    val START_CODE = byteArrayOf(0, 0, 0, 1)

    // --- audio tags ---

    fun isAac(audio: ByteArray) = audio.size >= 2 && (audio[0].toInt() shr 4 and 0x0F) == SOUND_AAC

    fun aacPacketType(audio: ByteArray) = audio[1].toInt() and 0xFF

    private val sampleRates = intArrayOf(96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000, 7350)

    /** Sample rate and channel count from an AAC AudioSpecificConfig. */
    fun parseAudioSpecificConfig(asc: ByteArray): Pair<Int, Int>? = runCatching {
        val bits = BitReader(asc)
        var objectType = bits.read(5)
        if (objectType == 31) objectType = 32 + bits.read(6)
        val index = bits.read(4)
        val rate = if (index == 15) bits.read(24) else sampleRates[index]
        val channels = bits.read(4)
        rate to channels.coerceAtLeast(1)
    }.getOrNull()

    // --- SPS ---

    /** Width and height in pixels from an H.264 SPS NAL unit (including its header byte). */
    fun spsSize(sps: ByteArray): Pair<Int, Int>? = runCatching {
        val bits = BitReader(unescape(sps), startByte = 1)
        val profile = bits.read(8)
        bits.skip(16) // constraint flags, level
        bits.ue() // seq_parameter_set_id
        var chroma = 1
        if (profile in setOf(100, 110, 122, 244, 44, 83, 86, 118, 128, 138, 139, 134, 135)) {
            chroma = bits.ue()
            if (chroma == 3) bits.skip(1)
            bits.ue() // bit depth luma
            bits.ue() // bit depth chroma
            bits.skip(1)
            if (bits.read(1) == 1) {
                repeat(if (chroma == 3) 12 else 8) { i ->
                    if (bits.read(1) == 1) {
                        var last = 8
                        var next = 8
                        repeat(if (i < 6) 16 else 64) {
                            if (next != 0) next = (last + bits.se() + 256) % 256
                            if (next != 0) last = next
                        }
                    }
                }
            }
        }
        bits.ue() // log2_max_frame_num
        when (bits.ue()) {
            0 -> bits.ue()
            1 -> {
                bits.skip(1)
                bits.se()
                bits.se()
                repeat(bits.ue()) { bits.se() }
            }
        }
        bits.ue() // max_num_ref_frames
        bits.skip(1)
        val widthMbs = bits.ue() + 1
        val heightUnits = bits.ue() + 1
        val frameMbsOnly = bits.read(1)
        if (frameMbsOnly == 0) bits.skip(1)
        bits.skip(1)
        var left = 0
        var right = 0
        var top = 0
        var bottom = 0
        if (bits.read(1) == 1) {
            left = bits.ue()
            right = bits.ue()
            top = bits.ue()
            bottom = bits.ue()
        }
        val cropX = if (chroma == 1 || chroma == 2) 2 else 1
        val cropY = (if (chroma == 1) 2 else 1) * (2 - frameMbsOnly)
        val width = widthMbs * 16 - (left + right) * cropX
        val height = (2 - frameMbsOnly) * heightUnits * 16 - (top + bottom) * cropY
        if (width > 0 && height > 0) width to height else null
    }.getOrNull()

    /** Drops emulation-prevention bytes (00 00 03 → 00 00). */
    private fun unescape(nal: ByteArray): ByteArray {
        val out = java.io.ByteArrayOutputStream(nal.size)
        var zeros = 0
        for (b in nal) {
            val v = b.toInt() and 0xFF
            if (zeros >= 2 && v == 3) {
                zeros = 0
                continue
            }
            out.write(v)
            zeros = if (v == 0) zeros + 1 else 0
        }
        return out.toByteArray()
    }

    private class BitReader(private val data: ByteArray, startByte: Int = 0) {
        private var pos = startByte * 8

        fun read(n: Int): Int {
            var v = 0
            repeat(n) {
                val byte = data[pos shr 3].toInt() and 0xFF
                v = (v shl 1) or (byte shr (7 - (pos and 7)) and 1)
                pos++
            }
            return v
        }

        fun skip(n: Int) {
            pos += n
        }

        fun ue(): Int {
            var zeros = 0
            while (read(1) == 0) {
                zeros++
                if (zeros > 31) error("Bad Exp-Golomb code")
            }
            return (1 shl zeros) - 1 + if (zeros > 0) read(zeros) else 0
        }

        fun se(): Int {
            val k = ue()
            return if (k and 1 == 1) (k + 1) / 2 else -(k / 2)
        }
    }

    private fun u16(b: ByteArray, o: Int) = ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)

    private fun u24(b: ByteArray, o: Int) =
        ((b[o].toInt() and 0xFF) shl 16) or ((b[o + 1].toInt() and 0xFF) shl 8) or (b[o + 2].toInt() and 0xFF)

    private fun u32(b: ByteArray, o: Int) = (u24(b, o).toLong() shl 8) or (b[o + 3].toLong() and 0xFF)
}
