package com.tlrecord.app

import com.tlrecord.app.record.Flv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reads a real H.264/AAC FLV (360x638, B-frames) made with ffmpeg. */
class FlvTest {
    private fun sample() = javaClass.classLoader!!.getResourceAsStream("sample.flv")!!

    private fun tags(): List<Flv.Tag> = mutableListOf<Flv.Tag>().also { list ->
        sample().use { Flv.readTags(it) { tag -> list.add(tag); true } }
    }

    @Test
    fun readsEveryTag() {
        val tags = tags()
        val video = tags.filter { it.type == Flv.VIDEO }
        val audio = tags.filter { it.type == Flv.AUDIO }
        assertEquals(60, video.count { Flv.avcPacketType(it.data) == 1 }) // 2 s at 30 fps
        assertEquals(1, video.count { Flv.avcPacketType(it.data) == 0 }) // one config record
        assertTrue(audio.size > 80)
        assertTrue(tags.first().type == Flv.SCRIPT)
    }

    @Test
    fun parsesConfigurationRecords() {
        val tags = tags()
        val avcHeader = tags.first { it.type == Flv.VIDEO && Flv.avcPacketType(it.data) == 0 }
        assertTrue(Flv.isAvc(avcHeader.data))
        val config = Flv.parseAvcConfig(avcHeader.data, 5)
        assertNotNull(config)
        assertEquals(4, config!!.lengthSize)
        assertEquals(360 to 638, Flv.spsSize(config.sps.first()))

        val aacHeader = tags.first { it.type == Flv.AUDIO && Flv.aacPacketType(it.data) == 0 }
        assertTrue(Flv.isAac(aacHeader.data))
        assertEquals(44100 to 2, Flv.parseAudioSpecificConfig(aacHeader.data.copyOfRange(2, aacHeader.data.size)))
    }

    @Test
    fun convertsFramesToAnnexB() {
        val tags = tags()
        val config = Flv.parseAvcConfig(tags.first { it.type == Flv.VIDEO && Flv.avcPacketType(it.data) == 0 }.data, 5)!!
        val frames = tags.filter { it.type == Flv.VIDEO && Flv.avcPacketType(it.data) == 1 }
        assertTrue(Flv.isKeyFrame(frames.first().data))
        frames.forEach { f ->
            val annexB = Flv.toAnnexB(f.data, 5, config.lengthSize)
            assertNotNull(annexB)
            assertTrue(annexB!!.copyOfRange(0, 4).contentEquals(Flv.START_CODE))
        }
        // B-frames: some frames are shown later than they're decoded.
        assertTrue(frames.any { Flv.compositionTimeMs(it.data) > 0 })
    }

    @Test
    fun toleratesACutOffRecording() {
        val bytes = sample().use { it.readBytes() }
        val cut = bytes.copyOfRange(0, bytes.size - 777)
        var count = 0
        Flv.readTags(cut.inputStream()) { count++; true }
        assertTrue(count > 100)
    }

    @Test
    fun readsSpsWithCroppingAndHighProfile() {
        // 1920x1080 High profile SPS (1088 coded rows, cropped to 1080).
        val sps = byteArrayOf(0x67, 0x64, 0x00, 0x28, 0xAC.toByte(), 0xD9.toByte(), 0x40, 0x78, 0x02, 0x27, 0xE5.toByte(), 0xC0.toByte(), 0x44, 0x00, 0x00, 0x03, 0x00, 0x04, 0x00, 0x00, 0x03, 0x00, 0xF0.toByte(), 0x3C, 0x60, 0xC6.toByte(), 0x58)
        assertEquals(1920 to 1080, Flv.spsSize(sps))
    }
}
