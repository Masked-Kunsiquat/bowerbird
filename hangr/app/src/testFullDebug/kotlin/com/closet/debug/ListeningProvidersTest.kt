package com.closet.debug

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

    @Test fun `a busy Nano the app hides is thrown for the round to ask again`() = runBlocking {
        val busy = OnDeviceAiException(OnDeviceAiException.Reason.BUSY)
        val real = mockk<OnDeviceRecommendationProvider> { coEvery { selectOutfits(any(), any()) } returns Result.failure(busy) }
        ListeningOutfitProvider(real, heard).selectOutfits(emptyList(), "Casual")
        assertSame(busy, runCatching { heard.takeUnlessBusy() }.exceptionOrNull())
        assertTrue("the next try starts clean", heard.takeUnlessBusy().isEmpty())
    }
}
