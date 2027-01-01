package com.lattice.core.data.photos

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** `ultra-hdr.jpg` is an invented picture with a gain map, written by `Bitmap.compress` on Android 17. */
class UltraHdrJpegTest {
    private val hdr = javaClass.getResourceAsStream("/ultra-hdr.jpg")!!.use { it.readBytes() }
    private val second = (2 until hdr.size - 3).first { hdr[it] == 0xFF.toByte() && hdr[it + 1] == 0xD8.toByte() && hdr[it + 2] == 0xFF.toByte() }

    private fun find(text: String, from: Int = 0): Int {
        val wanted = text.encodeToByteArray()
        return (from..hdr.size - wanted.size).first { at -> wanted.indices.all { hdr[at + it] == wanted[it] } }
    }

    /** The same length, so that every size in the file stays right. */
    private fun replaced(old: String, new: String, from: Int = 0): ByteArray {
        assertEquals(old.length, new.length)
        return hdr.copyOf().also { new.encodeToByteArray().copyInto(it, find(old, from)) }
    }

    /** [marker] with [content], right after the JFIF mark of the picture at [start]. */
    private fun with(marker: Int, content: ByteArray, start: Int = 0): ByteArray {
        val length = content.size + 2
        val at = start + 20
        return hdr.copyOfRange(0, at) + byteArrayOf(0xFF.toByte(), marker.toByte(), (length shr 8).toByte(), length.toByte()) + content +
            hdr.copyOfRange(at, hdr.size)
    }

    @Test fun anHdrPhotoAsAndroidWritesItIsPlain() {
        assertTrue(isPlainJpeg(hdr))
        assertTrue(isPlainJpeg(replaced("GainMapMax=\"2\"", "GainMapMax=\"3\"")), "another brightness")
    }

    @Test fun nothingElseFitsIn() {
        for (start in listOf(0, second)) {
            assertFalse(isPlainJpeg(with(0xE1, "Exif\u0000\u0000secret".encodeToByteArray(), start)), "more EXIF at $start")
            assertFalse(isPlainJpeg(with(0xE1, "http://ns.adobe.com/xap/1.0/\u0000<x/>".encodeToByteArray(), start)), "more XMP at $start")
            assertFalse(isPlainJpeg(with(0xFE, "a comment".encodeToByteArray(), start)), "comment at $start")
            assertFalse(isPlainJpeg(with(0xE2, "MPF\u0000more".encodeToByteArray(), start)), "another index at $start")
            val exif = find("Exif\u0000\u0000", start)
            assertFalse(isPlainJpeg(with(0xE1, hdr.copyOfRange(exif, exif + 50), start)), "the same part twice at $start")
            assertFalse(isPlainJpeg(hdr.copyOf().also { it[exif + 41]++ }), "another EXIF value at $start")
        }
        assertFalse(isPlainJpeg(replaced("XMP Core 5.1.2", "52.5N 013.4E  ")), "text in the photo's XMP")
        assertFalse(isPlainJpeg(replaced("XMP Core 5.5.0", "52.5N 013.4E  ")), "text in the gain map's XMP")
        assertFalse(isPlainJpeg(replaced("GainMapMax=\"2\"", "GainMapMax=\"x\"")), "no number")
        assertFalse(isPlainJpeg(hdr + 0), "a byte after the end")
        assertFalse(isPlainJpeg(hdr + hdr.copyOfRange(second, hdr.size)), "a third picture")
    }

    @Test fun theSizesHaveToBeTrue() {
        val length = (hdr.size - second).toString()
        assertFalse(isPlainJpeg(replaced("Length=\"$length\"", "Length=\"${length.reversed()}\"")))
        val index = find("MPF\u0000")
        for (at in index + 4 until index + 86) assertFalse(isPlainJpeg(hdr.copyOf().also { it[at]++ }), "byte ${at - index} of the index")
    }

    @Test fun halfOfItIsNot() {
        assertFalse(isPlainJpeg(hdr.copyOf(second)), "the photo with its marks, without the gain map")
        assertFalse(isPlainJpeg(hdr.copyOfRange(second, hdr.size)), "the gain map alone")
        for (end in hdr.indices) assertFalse(isPlainJpeg(hdr.copyOf(end)), "cut at $end")
    }

    /** Whatever one byte is changed to, the check answers. */
    @Test fun aChangedByteNeverCrashesIt() {
        for (at in (0 until 2400) + (second until hdr.size)) {
            for (value in listOf(0x00, 0xD9, 0xFF)) {
                assertTrue(runCatching { isPlainJpeg(hdr.copyOf().also { it[at] = value.toByte() }) }.isSuccess, "byte $at as $value")
            }
        }
    }
}
