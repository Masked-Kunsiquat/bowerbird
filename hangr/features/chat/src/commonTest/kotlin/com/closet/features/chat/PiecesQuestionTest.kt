package com.closet.features.chat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PiecesQuestionTest {
    @Test
    fun `the clothes a question is about`() {
        val expected = mapOf(
            "Which watches do I own?" to "watches",
            "How many handbags do I have?" to "handbags",
            "Do I have any yellow shoes?" to "yellow shoes",
            "do i own a leather jacket" to "leather jacket",
            "Hey, which black jeans do I have in my closet?" to "black jeans",
            "Show me all of my scarves, please" to "scarves",
        )
        for ((text, pieces) in expected) assertEquals(pieces, PiecesQuestion.owned(text), text)
        for (text in listOf("What did I wear last?", "How many times have I worn my jeans?", "Which jacket is the warmest?")) {
            assertNull(PiecesQuestion.owned(text), text)
        }
    }

    @Test
    fun `the clothes an outfit goes around`() {
        fun around(pieces: String, rest: String = "") = PiecesQuestion.Around(pieces, "what should i wear$rest")
        assertEquals(listOf(around("black trousers")), PiecesQuestion.around("What goes with my black trousers?"))
        assertEquals(
            listOf(around("grey cardigan to work tomorrow"), around("grey cardigan to work", " tomorrow"), around("grey cardigan", " to work tomorrow")),
            PiecesQuestion.around("what can I wear with my grey cardigan to work tomorrow"),
        )
        for (text in listOf("What should I wear?", "Which shoes go with my black trousers?")) assertEquals(emptyList(), PiecesQuestion.around(text), text)
    }
}
