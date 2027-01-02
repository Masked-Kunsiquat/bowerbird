package com.lattice.core.data.photos

/**
 * True when [bytes] are a JPEG as Lattice writes one (#247): one baseline color picture and nothing else. Its parts are
 * the JFIF mark, at most one small color profile and the picture itself; no EXIF, XMP, comment, second picture or
 * trailing bytes, so there is no metadata to strip. The one other kind is an HDR photo, see [isUltraHdr].
 *
 * It reads only the file's structure, and refuses whatever it doesn't know: the file may have been edited by anyone.
 * Bytes hidden inside the picture's own data can't be told from the picture; the caller checks that it decodes and
 * that it isn't far larger than a picture of its size can be.
 */
internal fun isPlainJpeg(bytes: ByteArray): Boolean = pictureEnd(bytes, 0) == bytes.size || isUltraHdr(bytes)

/**
 * Where the one picture that starts at [start] ends, or -1 when anything in it is unknown. A [gainMap] may be gray, with the
 * tables of one color only, and has no color profile. [extra] says whether it knows a part that a plain picture doesn't have.
 */
internal fun pictureEnd(
    bytes: ByteArray,
    start: Int,
    gainMap: Boolean = false,
    extra: (marker: Int, content: Int, size: Int) -> Boolean = { _, _, _ -> false },
): Int {
    fun byte(at: Int): Int = if (at in bytes.indices) bytes[at].toInt() and 0xFF else -1
    fun startsWith(at: Int, text: String) = text.indices.all { byte(at + it) == text[it].code }

    /** A color profile starts with its own length and is signed "acsp". Its texts are not looked at: that is what the small limit is for. */
    fun isProfile(at: Int, size: Int) = size >= PROFILE_HEADER && startsWith(at + 36, "acsp") &&
        (0..3).fold(0L) { length, i -> (length shl 8) or byte(at + i).toLong() } == size.toLong()

    if (byte(start) != 0xFF || byte(start + 1) != START_OF_IMAGE) return -1
    var at = start + 2
    var components = 0
    var frames = 0
    var profiles = 0
    var quantization = 0
    var huffman = 0
    while (true) {
        if (at - start > MAX_HEADER || byte(at) != 0xFF) return -1
        val marker = byte(at + 1)
        val content = at + 4
        if (byte(content - 1) < 0) return -1
        val length = (byte(at + 2) shl 8) or byte(at + 3)
        val size = length - 2
        if (size < 0 || content + size > bytes.size) return -1
        val known = extra(marker, content, size) || when (marker) {
            // First, without a small picture of its own.
            JFIF -> at == start + 2 && size == JFIF_SIZE && startsWith(content, "JFIF\u0000") && byte(content + 12) == 0 && byte(content + 13) == 0

            COLOR_PROFILE -> !gainMap && ++profiles == 1 && size <= MAX_PROFILE && startsWith(content, "ICC_PROFILE\u0000\u0001\u0001") &&
                isProfile(content + 14, size - 14)

            BASELINE_FRAME -> {
                components = byte(content + 5)
                ++frames == 1 && byte(content) == 8 && (components == 3 || (gainMap && components == 1)) && size == 6 + 3 * components
            }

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

            START_OF_SCAN -> frames == 1 && byte(content) == components && size == 4 + 2 * components &&
                (components == 3 || (quantization <= QUANTIZATION_TABLES / 2 && huffman <= HUFFMAN_TABLES / 2))

            else -> false
        }
        if (!known) return -1
        at = content + size
        if (marker == START_OF_SCAN) break
    }
    // The picture's data: an FF in it is followed by 00 or is a restart mark, until the end of the image.
    while (at < bytes.size) {
        if (byte(at) != 0xFF) {
            at++
            continue
        }
        when (byte(at + 1)) {
            0x00, in 0xD0..0xD7 -> at += 2
            END_OF_IMAGE -> return at + 2
            else -> return -1
        }
    }
    return -1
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

/** Two tables of 65 bytes. */
private const val QUANTIZATION_TABLES = 130

/** Two tables of 29 bytes and two of 179. */
private const val HUFFMAN_TABLES = 416

/** Android writes a profile of about 600 bytes. */
private const val MAX_PROFILE = 1024
private const val PROFILE_HEADER = 128

/** Everything before the picture's data: the tables take about 600 bytes. */
private const val MAX_HEADER = 4096
