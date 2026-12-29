package com.lattice.core.data.photos

/**
 * True when [bytes] are a JPEG as Lattice writes one (#247): one baseline color picture and nothing else. Its parts are
 * the JFIF mark, at most one small color profile and the picture itself; no EXIF, XMP, comment, second picture or
 * trailing bytes, so there is no metadata to strip.
 *
 * It reads only the file's structure, and refuses whatever it doesn't know: the file may have been edited by anyone.
 * Bytes hidden inside the picture's own data can't be told from the picture; the caller checks that it decodes and
 * that it isn't far larger than a picture of its size can be.
 */
internal fun isPlainJpeg(bytes: ByteArray): Boolean {
    fun byte(at: Int): Int = if (at in bytes.indices) bytes[at].toInt() and 0xFF else -1
    fun startsWith(at: Int, text: String) = text.indices.all { byte(at + it) == text[it].code }

    /** A color profile starts with its own length and is signed "acsp". Its texts are not looked at: that is what the small limit is for. */
    fun isProfile(at: Int, size: Int) = size >= PROFILE_HEADER && startsWith(at + 36, "acsp") &&
        (0..3).fold(0L) { length, i -> (length shl 8) or byte(at + i).toLong() } == size.toLong()

    if (byte(0) != 0xFF || byte(1) != START_OF_IMAGE) return false
    var at = 2
    var frames = 0
    var profiles = 0
    var quantization = 0
    var huffman = 0
    while (true) {
        if (at > MAX_HEADER || byte(at) != 0xFF) return false
        val marker = byte(at + 1)
        val content = at + 4
        if (byte(content - 1) < 0) return false
        val length = (byte(at + 2) shl 8) or byte(at + 3)
        val size = length - 2
        if (size < 0 || content + size > bytes.size) return false
        val known = when (marker) {
            // First, without a small picture of its own.
            JFIF -> at == 2 && size == JFIF_SIZE && startsWith(content, "JFIF\u0000") && byte(content + 12) == 0 && byte(content + 13) == 0

            COLOR_PROFILE -> ++profiles == 1 && size <= MAX_PROFILE && startsWith(content, "ICC_PROFILE\u0000\u0001\u0001") &&
                isProfile(content + 14, size - 14)

            BASELINE_FRAME -> ++frames == 1 && size == FRAME_SIZE && byte(content) == 8 && byte(content + 5) == 3

            // As much as the tables of one color picture take, so none are there only to carry something.
            QUANTIZATION -> {
                quantization += size
                quantization <= QUANTIZATION_TABLES
            }

            HUFFMAN -> {
                huffman += size
                huffman <= HUFFMAN_TABLES
            }

            RESTART_INTERVAL -> size == 2

            START_OF_SCAN -> frames == 1 && size == SCAN_SIZE && byte(content) == 3

            else -> false
        }
        if (!known) return false
        at = content + size
        if (marker == START_OF_SCAN) break
    }
    // The picture's data: an FF in it is followed by 00 or is a restart mark, until the end of the image, which ends the file.
    while (at < bytes.size) {
        if (byte(at) != 0xFF) {
            at++
            continue
        }
        when (byte(at + 1)) {
            0x00, in 0xD0..0xD7 -> at += 2
            END_OF_IMAGE -> return at + 2 == bytes.size
            else -> return false
        }
    }
    return false
}

private const val START_OF_IMAGE = 0xD8
private const val END_OF_IMAGE = 0xD9
private const val JFIF = 0xE0
private const val COLOR_PROFILE = 0xE2
private const val BASELINE_FRAME = 0xC0
private const val HUFFMAN = 0xC4
private const val QUANTIZATION = 0xDB
private const val RESTART_INTERVAL = 0xDD
private const val START_OF_SCAN = 0xDA

private const val JFIF_SIZE = 14

/** Precision, height, width, the number of components, and 3 bytes for each of 3. */
private const val FRAME_SIZE = 15

/** The number of components, 2 bytes for each of 3, and 3 more. */
private const val SCAN_SIZE = 10

/** Two tables of 65 bytes. */
private const val QUANTIZATION_TABLES = 130

/** Two tables of 29 bytes and two of 179. */
private const val HUFFMAN_TABLES = 416

/** Android writes a profile of about 600 bytes. */
private const val MAX_PROFILE = 1024
private const val PROFILE_HEADER = 128

/** Everything before the picture's data: the tables take about 600 bytes. */
private const val MAX_HEADER = 4096
