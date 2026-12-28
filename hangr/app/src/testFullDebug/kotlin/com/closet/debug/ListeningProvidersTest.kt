package com.closet.debug

import com.closet.core.data.ai.ClothingItemDto
import com.closet.core.data.ai.OutfitComboPayload
import com.closet.core.data.ai.tools.ToolCall
import com.closet.core.data.ai.tools.ToolCallResult
import com.closet.core.data.ai.tools.ToolCallingChatProvider
import com.closet.core.data.ai.tools.ToolStep
import com.closet.core.data.ai.tools.ToolTurn
import com.closet.features.chat.ai.OnDeviceChatProvider
import com.closet.features.recommendations.ai.OnDeviceRecommendationProvider
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import shared.nano.OnDeviceAiException

class ListeningProvidersTest {
    private val heard = Heard()

    private fun Heard.kinds() = take().map { it.jsonObject.getValue("what").jsonPrimitive.content }

    @Test fun `the assistant's tool calls, results and reply are kept in order, and passed on unchanged`() = runBlocking {
        val call = ToolCall("1", "search", buildJsonObject { })
        val answers = listOf(ToolStep.Calls(listOf(call)), ToolStep.Final("{}")).map { Result.success(it) }
        val tools = mockk<ToolCallingChatProvider> { coEvery { step(any(), any(), any(), any()) } returnsMany answers }
        val listening = ListeningChatProvider(mockk<OnDeviceChatProvider>(), tools, heard)

        val asked = listOf(ToolTurn.User("Do I own a scarf?"))
        assertSame(answers[0].getOrNull(), listening.step("", asked, emptyList(), true).getOrNull())
        val told = asked + ToolTurn.Assistant(null, listOf(call)) + ToolTurn.ToolResults(listOf(ToolCallResult("1", "search", JsonPrimitive("none"))))
        assertSame(answers[1].getOrNull(), listening.step("", told, emptyList(), true).getOrNull())

        assertEquals(listOf("tool call", "tool result", "reply"), heard.kinds())
        assertTrue("the next request starts empty", heard.take().isEmpty())
    }

    @Test fun `a failure the app hides is kept`() = runBlocking {
        val real = mockk<OnDeviceRecommendationProvider> {
            coEvery { selectOutfits(any(), any()) } returns Result.failure(IllegalStateException("not JSON"))
        }
        assertTrue(ListeningOutfitProvider(real, heard).selectOutfits(emptyList(), "Casual").isFailure)
        assertEquals(listOf("asked", "failure"), heard.kinds())
    }

    private fun piece(id: Long, role: String, solid: Boolean = true) = ClothingItemDto(
        id = id, name = "Piece $id", clothingType = role, material = null, outfitRole = role, layer = null,
        colorFamilies = setOf("Cool"), isPatternSolid = solid, suitabilityScore = 1.0,
    )

    private fun outfit(id: Int, top: Long, shoes: Long) =
        OutfitComboPayload(id, listOf(piece(top, "Top", solid = false), piece(9, "Bottom"), piece(shoes, "Footwear")))

    @Test fun `the outfits given to Nano are kept for the Decisions API, in words`() = runBlocking {
        val real = mockk<OnDeviceRecommendationProvider> { coEvery { selectOutfits(any(), any()) } returns Result.success(emptyList()) }
        ListeningOutfitProvider(real, heard).selectOutfits(listOf(outfit(0, 1, 20)), "Casual")
        val (outfits, style) = checkNotNull(heard.choice)
        assertEquals("Casual", style)
        assertEquals(
            listOf(listOf("Outfit 1", "Piece 1 (Top, patterned, Cool); Piece 9 (Bottom, Cool); Piece 20 (Footwear, Cool)")),
            options(outfits),
        )
    }

    @Test fun `Nano is asked again with new numbers, so neither they nor the scores give the order away`() {
        val scored = outfit(1, 2, 21).let { it.copy(items = it.items.map { piece -> piece.copy(suitabilityScore = 0.5) }) }
        val asked = asked(listOf(outfit(0, 1, 20), scored), reversed = true, scores = false)
        assertEquals(listOf(1 to 0, 0 to 1), asked.map { (original, sent) -> original.comboId to sent.comboId })
        assertEquals(setOf(1.0), asked.flatMap { it.second.items }.map { it.suitabilityScore }.toSet())
        assertEquals(scored.items, asked(listOf(scored), reversed = true, scores = true).single().second.items)
    }

    @Test fun `favorites are the likeliest outfits, the same clothes twice only when there is nothing else`() {
        val all = listOf(outfit(0, 1, 20), outfit(1, 1, 21), outfit(2, 2, 20), outfit(3, 3, 20))
        val p = mapOf(0 to 0.4, 1 to 0.3, 2 to 0.1, 3 to 0.2)
        assertEquals(listOf(0, 3, 2), favorites(all, p).map { it.comboId })
        assertEquals(listOf(0, 3, 2), favorites(all.reversed(), p).map { it.comboId })
        assertEquals(listOf(0, 2, 1), favorites(all.take(3), p).map { it.comboId })
    }

    @Test fun `a busy Nano the app hides is thrown for the round to ask again`() = runBlocking {
        val busy = OnDeviceAiException(OnDeviceAiException.Reason.BUSY)
        val real = mockk<OnDeviceRecommendationProvider> { coEvery { selectOutfits(any(), any()) } returns Result.failure(busy) }
        ListeningOutfitProvider(real, heard).selectOutfits(emptyList(), "Casual")
        assertSame(busy, runCatching { heard.takeUnlessBusy() }.exceptionOrNull())
        assertTrue("the next try starts clean", heard.takeUnlessBusy().isEmpty())
    }
}
