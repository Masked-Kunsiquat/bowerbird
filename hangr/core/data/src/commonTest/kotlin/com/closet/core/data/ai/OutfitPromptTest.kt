package com.closet.core.data.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlinx.serialization.json.Json

class OutfitPromptTest {
    private fun outfit(id: Int, name: String = "Shirt") = OutfitComboPayload(
        id,
        listOf(ClothingItemDto(4711, name, "Tee", null, "Top", "Base", setOf("Cool"), isPatternSolid = true)),
    )

    private fun reasons(answer: String) = OutfitPrompt.reasons(Json, answer, listOf(outfit(0), outfit(1)))

    @Test
    fun `the message holds each outfit's pieces but not their ids`() {
        val message = OutfitPrompt.message(listOf(outfit(0, "\"Best\" tee\n")))
        assertEquals(
            """Outfits:
[{"combo_id":0,"items":[{"name":"\"Best\" tee\n","clothing_type":"Tee","material":null,"outfit_role":"Top",""" +
                """"layer":"Base","color_families":["Cool"],"is_pattern_solid":true}]}]""",
            message.replace("\r\n", "\n"),
        )
        assertFalse("4711" in message)
    }

    @Test
    fun `one usable reason per outfit is kept`() {
        assertEquals(
            listOf(OutfitReason(1, "Blue on blue."), OutfitReason(0, "Plain.")),
            reasons(
                """ [{"combo_id":1,"reason":" Blue on blue. "},{"combo_id":7,"reason":"Unknown outfit"},{"combo_id":0,"reason":" "},
                {"combo_id":0,"reason":"Plain."},{"combo_id":1,"reason":"Again"},{"reason":"No number"},{"combo_id":0}] """,
            ),
        )
    }

    @Test
    fun `an answer that is no list of outfits fails`() {
        assertFails { reasons("Sure! Here are the reasons.") }
        assertFails { reasons("""{"combo_id":0,"reason":"Not a list"}""") }
    }
}
