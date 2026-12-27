package com.closet.features.recommendations.ai

import com.closet.core.data.ai.OutfitComboPayload
import com.closet.core.data.ai.OutfitReason
import com.closet.core.data.model.AiProvider
import com.closet.core.data.repository.ItemAiContextHint
import com.closet.core.data.repository.RecommendationRepository
import com.closet.core.data.util.DataResult
import com.closet.features.recommendations.engine.OutfitCombo
import com.closet.features.recommendations.engine.item
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

/** The AI only adds reasons: whatever it answers, the outfits and their order stay hangr's. */
class OutfitExplainerTest {
    private val outfits = (1L..3L).map { OutfitCombo(listOf(item(id = it, role = "Top"), item(id = 10, role = "Bottom")), 1.0) }

    private fun explainer(
        enabled: Boolean = true,
        provider: AiProvider = AiProvider.OpenAi,
        nanoReady: Boolean = false,
        key: String = "test-key",
        hints: DataResult<Map<Long, ItemAiContextHint>> = DataResult.Success(emptyMap()),
        answer: suspend (List<OutfitComboPayload>) -> Result<List<OutfitReason>> = { error("not asked") },
    ) = OutfitExplainer(
        nanoProvider = mockk { coEvery { explainOutfits(any()) } coAnswers { answer(firstArg()) } },
        openAiProvider = mockk { coEvery { explainOutfits(any()) } coAnswers { answer(firstArg()) } },
        anthropicProvider = mockk { coEvery { explainOutfits(any()) } coAnswers { answer(firstArg()) } },
        aiPreferencesRepository = mockk {
            every { getAiEnabled() } returns flowOf(enabled)
            every { getSelectedProvider() } returns flowOf(provider)
            every { getAiReady() } returns flowOf(nanoReady)
            every { getOpenAiApiKey() } returns flowOf(key)
            every { getAnthropicApiKey() } returns flowOf(key)
        },
        recommendationRepository = mockk<RecommendationRepository> { coEvery { getAiContextHints(any()) } returns hints },
    )

    @Test
    fun `reasons go to their outfits, whatever order they come in`() = runTest {
        val explained = explainer { Result.success(listOf(OutfitReason(2, "third"), OutfitReason(0, "first"))) }.explain(outfits)
        assertEquals(listOf("first", null, "third"), explained.map { it.reason })
        assertEquals(outfits, explained.map { it.copy(reason = null) })
    }

    @Test
    fun `a failed or thrown answer leaves the outfits as they are`() = runTest {
        assertEquals(outfits, explainer { Result.failure(IllegalStateException("busy")) }.explain(outfits))
        assertEquals(outfits, explainer { error("no network") }.explain(outfits))
    }

    @Test
    fun `without the pieces' kinds and materials the AI is still asked`() = runTest {
        val explainer = explainer(hints = DataResult.Error(IllegalStateException("database"))) { Result.success(listOf(OutfitReason(0, "first"))) }
        assertEquals("first", explainer.explain(outfits).first().reason)
    }

    @Test
    fun `a cancelled request stays cancelled`() = runTest {
        assertFailsWith<CancellationException> { explainer { throw CancellationException("gone") }.explain(outfits) }
    }

    @Test
    fun `it is ready only when AI is on and the chosen provider is set up`() = runTest {
        assertTrue(explainer().isReady())
        assertFalse(explainer(enabled = false).isReady())
        for (provider in listOf(AiProvider.OpenAi, AiProvider.Anthropic)) assertFalse(explainer(provider = provider, key = "").isReady())
        assertTrue(explainer(provider = AiProvider.Nano, nanoReady = true, key = "").isReady())
        assertFalse(explainer(provider = AiProvider.Nano, nanoReady = false).isReady())
        assertFalse(explainer(provider = AiProvider.Gemini).isReady())
    }
}
