package com.closet.core.data.util

/**
 * How much to shrink a photo while reading it (a power of two), given its [longest] side: as far as it goes while
 * staying at or above [max]. A scaling step afterwards has to bring it down to exactly [max].
 */
internal fun sampleSizeAtLeast(longest: Int, max: Int): Int {
    var sampleSize = 1
    while (longest / (sampleSize * 2) >= max) sampleSize *= 2
    return sampleSize
}
