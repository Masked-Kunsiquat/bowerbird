package com.closet.features.chat

import com.closet.core.data.ai.ChatAiProvider
import com.closet.core.data.ai.ChatResponse
import com.closet.core.data.ai.ConversationTurn
import com.closet.core.data.ai.tools.ToolCallingChatProvider
import com.closet.core.data.ai.tools.ToolChatRunner
import com.closet.core.data.ai.tools.ToolSpec
import com.closet.core.data.ai.tools.ToolStep
import com.closet.core.data.ai.tools.ToolTurn
import com.closet.core.data.ai.tools.ToolsUnsupportedException
import com.closet.core.data.dao.ClothingDao
import com.closet.core.data.util.EmbeddingEncoder
import com.closet.core.data.util.EmbeddingIndex
import com.closet.features.chat.ai.ChatAiProviderSelector
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class ChatRepositoryToolPathTest {

    private val router = mockk<ChatRouter>()
    private val encoder = mockk<EmbeddingEncoder>()
    private val index = mockk<EmbeddingIndex>()
    private val dao = mockk<ClothingDao>()
    private val selector = mockk<ChatAiProviderSelector>()
    private val runner = mockk<ToolChatRunner>()

    private val outfits = mockk<OutfitAnswerer> { coEvery { answer(any()) } returns null }

    private val pieces = mockk<PiecesAnswerer> { coEvery { answer(any()) } returns null }

    private val repo = ChatRepository(outfits, pieces, router, encoder, index, dao, selector, runner)

    private val toolReply = ChatResponse.Text("from tools")
    private val ragReply = ChatResponse.Text("from rag")

    private class ToolProvider(
        private val supports: () -> Boolean,
        private val ragReply: ChatResponse,
    ) : ChatAiProvider, ToolCallingChatProvider {
        override suspend fun supportsTools() = supports()
        override suspend fun step(
            system: String,
            turns: List<ToolTurn>,
            tools: List<ToolSpec>,
            allowTools: Boolean,
        ): Result<ToolStep> = error("not called: runner is mocked")
        override suspend fun chat(
            userMessage: String,
            context: String,
            history: List<ConversationTurn>,
        ) = Result.success(ragReply)
    }

    private fun plainProvider() = object : ChatAiProvider {
        override suspend fun chat(
            userMessage: String,
            context: String,
            history: List<ConversationTurn>,
        ) = Result.success<ChatResponse>(ragReply)
    }

    private fun stubRagPath() {
        coEvery { router.route(any()) } returns ChatRouter.RouterResult.Unrouted
        coEvery { encoder.encode(any()) } returns Result.success(FloatArray(4))
        coEvery { index.search(any(), any()) } returns emptyList()
    }

    @Test
    fun `a question the router leaves goes through the runner and skips the encoder`() = runTest {
        val provider = ToolProvider({ true }, ragReply)
        coEvery { selector.current() } returns Result.success(provider)
        coEvery { runner.run(provider, "hi", emptyList()) } returns Result.success(toolReply)
        stubRagPath()

        val result = repo.query("hi")

        assertEquals(toolReply, result.getOrNull())
        coVerify(exactly = 0) { encoder.encode(any()) }
    }

    @Test
    fun `an outfit question is answered before anything else and a failing one goes on to the assistant`() = runTest {
        val outfit = ChatResponse.WithOutfit("Here", listOf(1L, 2L), "")
        coEvery { outfits.answer("hi") } returns outfit
        assertEquals(outfit, repo.query("hi").getOrNull())

        val provider = ToolProvider({ true }, ragReply)
        coEvery { outfits.answer("hi") } throws IllegalStateException("no wardrobe")
        coEvery { selector.current() } returns Result.success(provider)
        coEvery { runner.run(provider, "hi", emptyList()) } returns Result.success(toolReply)
        stubRagPath()
        assertEquals(toolReply, repo.query("hi").getOrNull())
    }

    @Test
    fun `an instant answer comes before a tool capable provider`() = runTest {
        val routed = ChatResponse.Text("routed")
        coEvery { selector.current() } returns Result.success(ToolProvider({ true }, ragReply))
        coEvery { router.route(any()) } returns ChatRouter.RouterResult.Routed(routed)

        assertEquals(routed, repo.query("hi").getOrNull())
        coVerify(exactly = 0) { runner.run(any(), any(), any()) }
        coVerify(exactly = 0) { selector.current() }
    }

    @Test
    fun `provider reporting no tool support uses the router and RAG path`() = runTest {
        val provider = ToolProvider({ false }, ragReply)
        coEvery { selector.current() } returns Result.success(provider)
        stubRagPath()

        val result = repo.query("hi")

        assertEquals(ragReply, result.getOrNull())
        coVerify(exactly = 1) { router.route("hi") }
        coVerify(exactly = 0) { runner.run(any(), any(), any()) }
    }

    @Test
    fun `plain provider uses the router and RAG path`() = runTest {
        coEvery { selector.current() } returns Result.success(plainProvider())
        stubRagPath()

        val result = repo.query("hi")

        assertEquals(ragReply, result.getOrNull())
        coVerify(exactly = 1) { router.route("hi") }
        coVerify(exactly = 0) { runner.run(any(), any(), any()) }
    }

    @Test
    fun `supportsTools throwing falls back to the RAG path`() = runTest {
        val provider = ToolProvider({ throw IllegalStateException("boom") }, ragReply)
        coEvery { selector.current() } returns Result.success(provider)
        stubRagPath()

        val result = repo.query("hi")

        assertEquals(ragReply, result.getOrNull())
        coVerify(exactly = 0) { runner.run(any(), any(), any()) }
    }

    @Test
    fun `selector failure still lets routed queries answer offline`() = runTest {
        val routed = ChatResponse.Text("routed")
        coEvery { selector.current() } returns Result.failure(IllegalStateException("no key"))
        coEvery { router.route(any()) } returns ChatRouter.RouterResult.Routed(routed)

        assertEquals(routed, repo.query("hi").getOrNull())
    }

    @Test
    fun `selector failure on an unrouted query is returned`() = runTest {
        coEvery { selector.current() } returns Result.failure(IllegalStateException("no key"))
        stubRagPath()

        assertTrue(repo.query("hi").isFailure)
    }

    @Test
    fun `tools unsupported failure retries the message on the RAG path`() = runTest {
        val provider = ToolProvider({ true }, ragReply)
        coEvery { selector.current() } returns Result.success(provider)
        coEvery { runner.run(provider, "hi", emptyList()) } returns
            Result.failure(ToolsUnsupportedException("rejected"))
        stubRagPath()

        val result = repo.query("hi")

        assertEquals(ragReply, result.getOrNull())
        coVerify(exactly = 1) { runner.run(any(), any(), any()) }
        coVerify(exactly = 1) { router.route("hi") }
    }

    @Test
    fun `other tool failures are returned without a RAG retry`() = runTest {
        val provider = ToolProvider({ true }, ragReply)
        coEvery { selector.current() } returns Result.success(provider)
        coEvery { runner.run(provider, "hi", emptyList()) } returns Result.failure(IllegalStateException("x"))
        stubRagPath()

        assertTrue(repo.query("hi").isFailure)
        coVerify(exactly = 0) { encoder.encode(any()) }
    }

    @Test
    fun `tools unsupported message is never surfaced to the user`() {
        assertEquals(
            "Something went wrong. Please try again.",
            chatErrorMessage(ToolsUnsupportedException("HTTP 400 rejected tools")),
        )
    }
}
