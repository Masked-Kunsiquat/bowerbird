package com.lattice.core.data.photos

import kotlin.math.abs

/**
 * True when [bytes] are an HDR photo as Android's `Bitmap.compress` writes one (#370, seen on Android 17): a plain
 * picture, then a small second one, the gain map, that says where an HDR screen should be brighter.
 *
 * Both carry a few fixed parts that say so. Each has to be there once, and to be exactly what Android writes: only the
 * numbers that describe the brightness are free, and the sizes and positions have to be the true ones. So no place, time
 * or other text about the photo fits in. What an older or a newer Android writes differently is refused, and encoded again.
 */
internal fun isUltraHdr(bytes: ByteArray): Boolean {
    fun text(at: Int, size: Int) = bytes.decodeToString(at, at + size)
    fun isAt(at: Int, size: Int, expected: ByteArray) = size == expected.size && expected.indices.all { bytes[at + it] == expected[it] }

    var index = -1
    var named = ""
    val photo = Parts(
        { marker, at, size -> marker == APP1 && isAt(at, size, EXIF) },
        { marker, at, size -> (marker == APP1 && size < MAX_XMP && PHOTO_XMP.matches(text(at, size))).also { if (it) named = text(at, size) } },
        { marker, at, size -> marker == APP2 && isAt(at, size, ISO_VERSION) },
        { marker, at, size -> (marker == APP2 && size == PHOTO_INDEX_SIZE && text(at, 4) == "MPF\u0000").also { if (it) index = at } },
    )
    val second = pictureEnd(bytes, 0, extra = photo::knows)
    if (second < 0 || !photo.complete) return false

    var values = ""
    var numbers = ByteArray(0)
    val map = Parts(
        { marker, at, size -> marker == APP1 && isAt(at, size, EXIF) },
        { marker, at, size -> (marker == APP1 && size < MAX_XMP && isMapXmp(text(at, size))).also { if (it) values = text(at, size) } },
        { marker, at, size -> (marker == APP2 && isMapNumbers(bytes, at, size)).also { if (it) numbers = bytes.copyOfRange(at, at + size) } },
        { marker, at, size -> marker == APP2 && isAt(at, size, MAP_INDEX) },
    )
    val end = pictureEnd(bytes, second, gainMap = true, extra = map::knows)
    if (end != bytes.size || !map.complete || !areSameNumbers(numbers, values)) return false

    val length = bytes.size - second
    return PHOTO_XMP.matchEntire(named)?.groupValues?.get(1) == length.toString() &&
        isAt(index, PHOTO_INDEX_SIZE, photoIndex(photo = second, map = length, mapFrom = second - (index + 4)))
}

/** Parts that each have to be there exactly once. */
private class Parts(private vararg val parts: (marker: Int, at: Int, size: Int) -> Boolean) {
    private val seen = mutableSetOf<Int>()
    val complete get() = seen.size == parts.size

    fun knows(marker: Int, at: Int, size: Int): Boolean {
        val part = parts.indices.firstOrNull { it !in seen && parts[it](marker, at, size) } ?: return false
        return seen.add(part)
    }
}

/** The binary numbers of the gain map: a version of 0, a flag, and then one set of numbers, or one for each of 3 colors. */
private fun isMapNumbers(bytes: ByteArray, at: Int, size: Int): Boolean {
    val head = ISO_NAME + ByteArray(4)
    if (size <= head.size || head.indices.any { bytes[at + it] != head[it] }) return false
    return when (bytes[at + head.size].toInt() and 0xFF) {
        ONE_SET -> size == head.size + 1 + 16 + 40
        THREE_SETS -> size == head.size + 1 + 16 + 3 * 40
        else -> false
    }
}

/** The same numbers as text. One that differs by color is written as a list of 3 further down instead. */
private fun isMapXmp(text: String): Boolean =
    MAP_XMP.matches(text) && MAP_VALUES.all { ("        $it=\"" in text) != ("      <$it>" in text) }

/**
 * True when the [binary] numbers say what the [xmp] says, as the fractions Skia writes (`SkGainmapInfo::serialize`): over
 * 2^28, or over 2^12 for what is larger than 1. Without this, they would be room for 136 bytes of anything.
 */
private fun areSameNumbers(binary: ByteArray, xmp: String): Boolean {
    fun values(name: String): List<String> =
        Regex(" $name=\"([^\"]+)\"").find(xmp)?.let { listOf(it.groupValues[1]) }
            ?: Regex("<rdf:li>([^<]+)</rdf:li>").findAll(xmp.substringAfter("<$name>").substringBefore("</$name>")).map { it.groupValues[1] }.toList()

    val perColor = MAP_VALUES.map(::values)
    val colors = perColor.maxOf { it.size }
    val expected = MAP_CAPACITIES.flatMap(::values) + (0 until colors).flatMap { color -> perColor.map { it.getOrElse(color) { _ -> it.first() } } }

    val from = ISO_NAME.size + 4 + 1
    if (binary.size != from + 8 * expected.size) return false
    fun number(at: Int) = (0..3).fold(0) { value, i -> (value shl 8) or (binary[at + i].toInt() and 0xFF) }
    return expected.withIndex().all { (i, text) ->
        val over = number(from + 8 * i + 4)
        (over == FINE || over == COARSE) && abs(number(from + 8 * i) - text.toDouble() * over) <= 1 + over * ROUNDING
    }
}

/** Where the two pictures are: the index of a file with 2, as big-endian numbers. */
private fun photoIndex(photo: Int, map: Int, mapFrom: Int): ByteArray {
    fun number(value: Int) = ByteArray(4) { (value ushr (24 - 8 * it)).toByte() }
    return hex("4d504600 4d4d002a00000008 0003 b000000700000004 30313030 b001000400000001 00000002 b002000700000020 00000032 00000000 00030000") +
        number(photo) + ByteArray(12) + number(map) + number(mapFrom) + ByteArray(4)
}

private fun hex(text: String): ByteArray = text.replace(" ", "").hexToByteArray()

private const val APP1 = 0xE1
private const val APP2 = 0xE2
private const val PHOTO_INDEX_SIZE = 86
private const val MAX_XMP = 4096
private const val ONE_SET = 0x40
private const val THREE_SETS = 0xC0
private const val FINE = 1 shl 28
private const val COARSE = 1 shl 12

/** The text and the fraction are rounded from two calculations of the same number. */
private const val ROUNDING = 1.0 / (1 shl 21)

/** Nothing but the version of EXIF. */
private val EXIF = "Exif\u0000\u0000".encodeToByteArray() +
    hex("4d4d002a00000008 0001 8769 0004 00000001 0000001a 00000000 0001 9000 0007 00000004 30323332 00000000")
private val ISO_NAME = "urn:iso:std:iso:ts:21496:-1\u0000".encodeToByteArray()
private val ISO_VERSION = ISO_NAME + ByteArray(4)
private val MAP_INDEX = hex("4d504600 4d4d002a00000008 0001 b000000700000004 30313030 00000000")

private const val XMP_NAME = "http://ns.adobe.com/xap/1.0/\u0000"

/** As C's `%.8g` writes one: 0.0001 to 0.01 take up to 11 digits after the point. */
private const val NUMBER = """-?[0-9]{1,5}(?:\.[0-9]{1,11})?(?:e[-+]?[0-9]{1,2})?"""
private val MAP_VALUES = listOf("hdrgm:GainMapMin", "hdrgm:GainMapMax", "hdrgm:Gamma", "hdrgm:OffsetSDR", "hdrgm:OffsetHDR")
private val MAP_CAPACITIES = listOf("hdrgm:HDRCapacityMin", "hdrgm:HDRCapacityMax")

private val PHOTO_XMP = Regex(
    Regex.escape(
        XMP_NAME + """
<x:xmpmeta xmlns:x="adobe:ns:meta/" x:xmptk="Adobe XMP Core 5.1.2">
  <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
    <rdf:Description
        xmlns:Container="http://ns.google.com/photos/1.0/container/"
        xmlns:Item="http://ns.google.com/photos/1.0/container/item/"
        xmlns:hdrgm="http://ns.adobe.com/hdr-gain-map/1.0/"
        hdrgm:Version="1.0">
      <Container:Directory>
        <rdf:Seq>
          <rdf:li rdf:parseType="Resource">
            <Container:Item
             Item:Semantic="Primary"
             Item:Mime="image/jpeg"/>
          </rdf:li>
          <rdf:li rdf:parseType="Resource">
            <Container:Item
             Item:Semantic="GainMap"
             Item:Mime="image/jpeg"
             Item:Length="
""".trim('\n'),
    ) + "([0-9]{1,9})" + Regex.escape(
        """
"/>
          </rdf:li>
        </rdf:Seq>
      </Container:Directory>
    </rdf:Description>
  </rdf:RDF>
</x:xmpmeta>

""".removePrefix("\n").removeSuffix("\n"),
    ),
)

private val MAP_XMP = Regex(
    Regex.escape(
        XMP_NAME + """
<x:xmpmeta xmlns:x="adobe:ns:meta/" x:xmptk="XMP Core 5.5.0">
  <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
    <rdf:Description rdf:about=""
        xmlns:hdrgm="http://ns.adobe.com/hdr-gain-map/1.0/"
        hdrgm:Version="1.0"

""".removePrefix("\n").removeSuffix("\n"),
    ) +
        MAP_VALUES.joinToString("") { "(?:        $it=\"$NUMBER\"\n)?" } +
        MAP_CAPACITIES.joinToString("") { "        $it=\"$NUMBER\"\n" } +
        "        hdrgm:BaseRenditionIsHDR=\"False\">\n" +
        MAP_VALUES.joinToString("") { "(?:      <$it>\n        <rdf:Seq>\n(?:          <rdf:li>$NUMBER</rdf:li>\n){3}        </rdf:Seq>\n      </$it>\n)?" } +
        "    </rdf:Description>\n  </rdf:RDF>\n</x:xmpmeta>",
)
