package com.lattice.core.data.photos

import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlainJpegTest {
    private fun jpeg(type: Int = BufferedImage.TYPE_INT_RGB, progressive: Boolean = false): ByteArray {
        val image = BufferedImage(96, 64, type)
        val g = image.createGraphics()
        for (x in 0 until 96) {
            g.color = Color((x * 37) % 256, (x * 91) % 256, (x * 13) % 256)
            g.drawLine(x, 0, 95 - x, 63)
        }
        g.dispose()
        val out = ByteArrayOutputStream()
        val writer = ImageIO.getImageWritersByFormatName("jpeg").next()
        val param = writer.defaultWriteParam
        if (progressive) param.progressiveMode = ImageWriteParam.MODE_DEFAULT
        ImageIO.createImageOutputStream(out).use {
            writer.output = it
            writer.write(null, IIOImage(image, null, null), param)
        }
        writer.dispose()
        return out.toByteArray()
    }

    private val plain = jpeg()

    /** [marker] with [content], right after the JFIF mark. */
    private fun with(marker: Int, content: ByteArray): ByteArray {
        val length = content.size + 2
        val segment = byteArrayOf(0xFF.toByte(), marker.toByte(), (length shr 8).toByte(), length.toByte()) + content
        return plain.copyOfRange(0, 20) + segment + plain.copyOfRange(20, plain.size)
    }

    /** A segment of [size] bytes with a color profile that says it is [length] long. */
    private fun profile(size: Int, length: Int = size - 14): ByteArray {
        val body = ByteArray(size - 14)
        body[2] = (length shr 8).toByte()
        body[3] = length.toByte()
        "acsp".encodeToByteArray().copyInto(body, 36)
        return "ICC_PROFILE\u0000\u0001\u0001".encodeToByteArray() + body
    }

    @Test fun aPlainPictureIsPlainAlsoWithItsColorProfile() {
        assertTrue(isPlainJpeg(plain))
        assertTrue(isPlainJpeg(with(0xE2, profile(600))))
    }

    @Test fun anythingBesideThePictureIsNot() {
        assertFalse(isPlainJpeg(with(0xE1, "Exif\u0000\u0000secret".encodeToByteArray())), "EXIF")
        assertFalse(isPlainJpeg(with(0xE1, "http://ns.adobe.com/xap/1.0/\u0000<x/>".encodeToByteArray())), "XMP")
        assertFalse(isPlainJpeg(with(0xFE, "a comment".encodeToByteArray())), "comment")
        assertFalse(isPlainJpeg(with(0xED, "Photoshop 3.0\u0000".encodeToByteArray())), "IPTC")
        assertFalse(isPlainJpeg(with(0xE2, "MPF\u0000more".encodeToByteArray())), "a second picture's index")
        assertFalse(isPlainJpeg(with(0xE2, profile(1025))), "a large profile")
        assertFalse(isPlainJpeg(with(0xE2, "ICC_PROFILE\u0000\u0001\u0001".encodeToByteArray() + ByteArray(300) { 'x'.code.toByte() })), "text as a profile")
        assertFalse(isPlainJpeg(with(0xE2, profile(600, length = 400))), "more after the profile")
        assertFalse(isPlainJpeg(plain + 0), "a byte after the end")
        assertFalse(isPlainJpeg(plain + plain), "a second picture")
        assertFalse(isPlainJpeg(with(0xDB, byteArrayOf(2) + ByteArray(64) { 1 })), "a table nothing uses")
        assertFalse(isPlainJpeg(with(0xC4, byteArrayOf(2) + ByteArray(16) + ByteArray(0))), "a code table nothing uses")
        assertFalse(isPlainJpeg(with(0xDD, ByteArray(200))), "a restart interval with more in it")
        val scan = plain.indices.first { plain[it] == 0xFF.toByte() && plain[it + 1] == 0xDA.toByte() }
        val longScan = plain.copyOf(scan + 2) + byteArrayOf(0x10, 0x00, 3) + ByteArray(0xFFD) + plain.copyOfRange(scan + 14, plain.size)
        assertFalse(isPlainJpeg(longScan), "a scan header with more in it")
    }

    @Test fun anotherKindOfPictureIsNot() {
        assertFalse(isPlainJpeg(jpeg(progressive = true)))
        assertFalse(isPlainJpeg(jpeg(BufferedImage.TYPE_BYTE_GRAY)))
        assertFalse(isPlainJpeg(byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte())))
        assertFalse(isPlainJpeg(ByteArray(0)))
    }

    /** Never a crash, and never plain, wherever the file breaks off. */
    @Test fun aFileThatBreaksOffIsNot() {
        for (end in plain.indices) assertFalse(isPlainJpeg(plain.copyOf(end)), "cut at $end")
    }

    /** Whatever one byte is changed to, the check answers. */
    @Test fun aChangedByteNeverCrashesIt() {
        for (at in 0 until minOf(plain.size, 700)) {
            for (value in listOf(0x00, 0x01, 0x7F, 0xD9, 0xDA, 0xFF)) {
                val answered = runCatching { isPlainJpeg(plain.copyOf().also { it[at] = value.toByte() }) }
                assertTrue(answered.isSuccess, "byte $at as $value")
            }
        }
    }
}
