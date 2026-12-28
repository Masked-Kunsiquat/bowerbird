package com.closet.core.data.util

import kotlin.test.Test
import kotlin.test.assertEquals

class PhotoScalingTest {
    @Test
    fun aPhotoIsNeverReadSmallerThanTheLimit() {
        val expected = mapOf(0 to 1, 800 to 1, 1600 to 1, 3199 to 1, 3200 to 2, 4000 to 2, 6399 to 2, 6400 to 4, 12000 to 4)
        for ((longest, sampleSize) in expected) assertEquals(sampleSize, sampleSizeAtLeast(longest, 1600), "$longest")
    }
}
