package com.closet.features.wardrobe

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PriceInputTest {
    @Test
    fun aCommaAndADotAreBothTheDecimalSign() {
        for (text in listOf("12,50", "12.50", " 12.5 ", "12,5")) assertEquals(12.5, parsePrice(text), text)
        assertEquals(12.0, parsePrice("12"))
        assertEquals(12.0, parsePrice("12,"))
        assertEquals(0.99, parsePrice(",99"))
    }

    @Test
    fun threeDigitsAfterASignAreThousands() {
        for (text in listOf("1,250", "1.250", "1 250", "1'250", "1,250.00", "1.250,00")) assertEquals(1250.0, parsePrice(text), text)
        assertEquals(1234567.89, parsePrice("1,234,567.89"))
    }

    @Test
    fun anythingElseIsNoPrice() {
        val texts = listOf("", "abc", "12 dollars", "-5", "1,2,3", "12.345,6.7", "1,250,00", "1,250.000", "0.125", "NaN", "1e5", ".", ",")
        for (text in texts) assertNull(parsePrice(text), text)
    }
}
