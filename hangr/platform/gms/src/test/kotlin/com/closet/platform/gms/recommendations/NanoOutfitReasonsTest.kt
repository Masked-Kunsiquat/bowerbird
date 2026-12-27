package com.closet.platform.gms.recommendations

import org.junit.Assert.assertEquals
import org.junit.Test

class NanoOutfitReasonsTest {

    @Test
    fun `reasons serialize to the array the caller parses`() {
        val reasons = NanoOutfitReasons(
            reasons = listOf(
                NanoOutfitReason(comboId = 0, reason = "Neutral base"),
                NanoOutfitReason(comboId = 3, reason = "Bold \"pop\""),
                NanoOutfitReason(comboId = 7, reason = "Layered"),
            ),
        )
        assertEquals(
            """[{"combo_id":0,"reason":"Neutral base"},{"combo_id":3,"reason":"Bold \"pop\""},""" +
                """{"combo_id":7,"reason":"Layered"}]""",
            reasons.toResponseJson(),
        )
    }

    @Test
    fun `no reasons serialize to an empty array`() {
        assertEquals("[]", NanoOutfitReasons(reasons = emptyList()).toResponseJson())
    }
}
