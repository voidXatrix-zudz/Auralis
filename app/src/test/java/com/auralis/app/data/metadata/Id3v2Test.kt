package com.auralis.app.data.metadata

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class Id3v2Test {
    private val picture = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 4)
    private val audio = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 9, 8, 7)

    private fun int(value: Int, shift: Int) = ByteArray(4) {
        ((value shr ((3 - it) * shift)) and (if (shift == 7) 0x7F else 0xFF)).toByte()
    }

    private fun frame(major: Int, id: String, payload: ByteArray) =
        id.toByteArray() + int(payload.size, if (major == 4) 7 else 8) + byteArrayOf(0, 0) + payload

    private fun text(value: String) = byteArrayOf(0) + value.toByteArray()

    private fun mp3(major: Int, extended: Boolean): ByteArray {
        val body = ByteArrayOutputStream()
        if (extended) {
            if (major == 3) body.write(int(6, 8) + ByteArray(6))
            else body.write(int(6, 7) + byteArrayOf(1, 0))
        }
        body.write(frame(major, "TIT2", text("Song")))
        body.write(frame(major, "TPE1", text("Singer")))
        body.write(frame(major, "APIC", byteArrayOf(0) + "image/jpeg".toByteArray() + byteArrayOf(0, 3, 0) + picture))
        body.write(frame(major, "PRIV", byteArrayOf(5, 6, 7)))
        val flags = if (extended) 0x40 else 0
        val header = "ID3".toByteArray() + byteArrayOf(major.toByte(), 0, flags.toByte()) + int(body.size(), 7)
        return header + body.toByteArray() + audio
    }

    private fun check(major: Int, extended: Boolean) {
        val original = mp3(major, extended)
        val read = Id3v2.read(original)!!
        assertEquals("Song", read.title)
        assertEquals("Singer", read.artist)
        assertArrayEquals(picture, read.artwork)

        val written = Id3v2.write(original, TagData(title = "New"))
        assertEquals("New", Id3v2.read(written)!!.title)
        assertArrayEquals(picture, Id3v2.read(written)!!.artwork)
        assertEquals(true, String(written, Charsets.ISO_8859_1).contains("PRIV"))
        assertArrayEquals(audio, written.copyOfRange(written.size - audio.size, written.size))
    }

    @Test fun `v23 tag without extended header`() = check(3, false)

    @Test fun `v24 tag without extended header`() = check(4, false)

    @Test fun `v23 tag with extended header`() = check(3, true)

    @Test fun `v24 tag with extended header`() = check(4, true)
}
