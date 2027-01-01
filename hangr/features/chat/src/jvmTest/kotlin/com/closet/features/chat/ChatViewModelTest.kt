package com.closet.features.chat

import app.cash.turbine.test
import com.closet.core.data.ai.ChatAction
import com.closet.core.data.ai.ChatResponse
import com.closet.core.data.ai.ConversationTurn
import com.closet.core.data.ai.OutfitReason
import com.closet.core.data.dao.PieceSummary
import com.closet.core.data.repository.ClothingRepository
import com.closet.core.data.repository.ImagePathResolver
import com.closet.core.data.repository.SuggestionWearer
import com.closet.core.data.time.FixedAppClock
import com.closet.core.data.util.AppError
import com.closet.core.data.util.EmbeddingIndex
import com.closet.features.chat.ai.ChatAiProviderSelector
import com.closet.features.chat.model.ChatMessage
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import shared.base.result.DataResult

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private val chatRepository = mockk<ChatRepository>()
    private val clothingRepository = mockk<ClothingRepository>()
    private val imagePathResolver = ImagePathResolver { "/root/$it" }
    private val providerSelector = mockk<ChatAiProviderSelector>()
    private val embeddingIndex = mockk<EmbeddingIndex>()
    private val wearer = mockk<SuggestionWearer>(relaxed = true)

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        // MutableStateFlow never completes, so combine() stays alive for the full
        // test. "AI" matches the default providerLabel in ChatUiState so the first
        // combine emission equals the stateIn initial — StateFlow deduplication
        // means Turbine sees exactly one item on subscribe.
        every { providerSelector.providerLabel() } returns MutableStateFlow("AI")
        every { embeddingIndex.size } returns 10
        coEvery { clothingRepository.getPieces(any()) } returns DataResult.Success(emptyList())
        every { clothingRepository.mostWornName() } returns flowOf(null)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /**
     * Builds the ViewModel and immediately starts a background collector so that
     * [SharingStarted.WhileSubscribed] activates the upstream `combine` before the
     * test's `test {}` block subscribes. Without this, the sharing coroutine is still
     * queued in the scheduler when `sendMessage()` emits its first state update, causing
     * Turbine's `awaitItem()` to receive the stale initial state instead of the live one.
     */
    private fun TestScope.buildViewModel(): ChatViewModel {
        val vm = ChatViewModel(
            chatRepository,
            clothingRepository,
            imagePathResolver,
            providerSelector,
            embeddingIndex,
            UnroutedChatRouter(),
            wearer,
            FixedAppClock(Instant.parse("2031-06-15T12:00:00Z")),
        )
        backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }
        return vm
    }

    /** Sets input text and sends — mirrors the UI user flow. */
    private fun ChatViewModel.send(text: String = "what should I wear?") {
        onInputChanged(text)
        sendMessage()
    }

    private fun givenSuccess(response: ChatResponse = ChatResponse.Text("ok")) {
        coEvery { chatRepository.query(any(), any()) } returns Result.success(response)
    }

    private fun givenFailure() {
        coEvery { chatRepository.query(any(), any()) } returns Result.failure(RuntimeException("fail"))
    }

    // ─── Message flow ─────────────────────────────────────────────────────────

    @Test
    fun `sendMessage with blank input does not call repository`() = runTest(testDispatcher) {
        givenSuccess()
        val vm = buildViewModel()

        vm.uiState.test {
            awaitItem() // initial state — inputText is ""

            vm.sendMessage() // text.trim() == "" → blank → early return

            expectNoEvents()
            coVerify(exactly = 0) { chatRepository.query(any(), any()) }

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `sendMessage while loading is ignored`() = runTest(testDispatcher) {
        // StandardTestDispatcher queues launched coroutines without running them eagerly.
        // This lets us check the isLoading guard before the query coroutine fires.
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))

        givenSuccess()
        val vm = buildViewModel()

        vm.send("first message") // isLoading → true; query coroutine queued, not yet run

        vm.onInputChanged("second message")
        vm.sendMessage() // isLoading=true → early return; repository must not be called again

        advanceUntilIdle() // run the queued coroutine

        coVerify(exactly = 1) { chatRepository.query(any(), any()) }
    }

    @Test
    fun `successful response replaces Thinking with assistant message and clears loading`() = runTest(testDispatcher) {
        givenSuccess(ChatResponse.Text("great choice"))
        val vm = buildViewModel()
        advanceUntilIdle()

        vm.send()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals(2, state.messages.size)
        assertTrue(state.messages[0] is ChatMessage.User)
        assertTrue(state.messages[1] is ChatMessage.Assistant.Text)
    }

    @Test
    fun `failed response replaces Thinking with Error message and clears loading`() = runTest(testDispatcher) {
        givenFailure()
        val vm = buildViewModel()
        advanceUntilIdle()

        vm.send()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.messages.last() is ChatMessage.Assistant.Error)
    }

    // ─── History — Phase 1 ────────────────────────────────────────────────────

    @Test
    fun `successful response adds 2 turns to history`() = runTest(testDispatcher) {
        val historySlot = slot<List<ConversationTurn>>()
        coEvery { chatRepository.query(any(), capture(historySlot)) } returns
            Result.success(ChatResponse.Text("ok"))
        val vm = buildViewModel()

        vm.uiState.test {
            awaitItem()

            vm.send("first question")
            awaitItem()

            vm.send("follow-up")
            awaitItem()

            // Slot now holds the history snapshot passed on the second send:
            // [User("first question"), Assistant("ok")]
            assertEquals(2, historySlot.captured.size)
            assertEquals(ConversationTurn.Role.User, historySlot.captured[0].role)
            assertEquals("first question", historySlot.captured[0].text)
            assertEquals(ConversationTurn.Role.Assistant, historySlot.captured[1].role)
            assertEquals("ok", historySlot.captured[1].text)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `failed response does not add to history`() = runTest(testDispatcher) {
        val historySlot = slot<List<ConversationTurn>>()
        coEvery { chatRepository.query(any(), capture(historySlot)) } returns
            Result.failure(RuntimeException("fail"))
        val vm = buildViewModel()

        vm.uiState.test {
            awaitItem()

            vm.send("first")
            awaitItem()

            vm.send("second")
            awaitItem()

            // Both sends failed — history was never updated, second send passes empty list
            assertTrue(historySlot.captured.isEmpty())

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `history is capped at 6 turns after 3 exchanges`() = runTest(testDispatcher) {
        val historySlot = slot<List<ConversationTurn>>()
        coEvery { chatRepository.query(any(), capture(historySlot)) } returns
            Result.success(ChatResponse.Text("ok"))
        val vm = buildViewModel()

        vm.uiState.test {
            awaitItem()

            // 3 exchanges fills history to the 6-turn cap
            repeat(3) { i ->
                vm.send("q${i + 1}")
                awaitItem()
            }

            // 4th exchange: slot captures the 6 turns from 3 prior exchanges
            vm.send("q4")
            awaitItem()
            assertEquals(6, historySlot.captured.size)

            // 5th exchange: oldest pair was dropped after exchange 4 — still 6
            vm.send("q5")
            awaitItem()
            assertEquals(6, historySlot.captured.size)

            cancelAndIgnoreRemainingEvents()
        }
    }

    // ─── History — Phase 2 stat responses ────────────────────────────────────

    @Test
    fun `an instant answer is part of the history`() = runTest(testDispatcher) {
        val historySlot = slot<List<ConversationTurn>>()
        coEvery { chatRepository.query(any(), capture(historySlot)) } returns Result.success(
            ChatResponse.WithStat("You have 12 items", "Wardrobe size", "12 items"),
        )
        val vm = buildViewModel()

        vm.uiState.test {
            awaitItem()

            vm.send("how many items do I own?")
            awaitItem()

            vm.send("follow-up question")
            awaitItem()

            assertEquals(listOf("how many items do I own?", "You have 12 items"), historySlot.captured.map { it.text })

            cancelAndIgnoreRemainingEvents()
        }
    }

    // ─── clearChat ────────────────────────────────────────────────────────────

    @Test
    fun `clearChat resets messages and inputText`() = runTest(testDispatcher) {
        givenSuccess()
        val vm = buildViewModel()
        advanceUntilIdle()

        vm.send()
        advanceUntilIdle()

        vm.clearChat()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state.messages.isEmpty())
        assertEquals("", state.inputText)
    }

    @Test
    fun `clearChat resets history`() = runTest(testDispatcher) {
        val historySlot = slot<List<ConversationTurn>>()
        coEvery { chatRepository.query(any(), capture(historySlot)) } returns
            Result.success(ChatResponse.Text("ok"))
        val vm = buildViewModel()

        vm.uiState.test {
            awaitItem()

            vm.send("before clear")
            awaitItem()

            vm.clearChat()
            awaitItem()

            vm.send("after clear")
            awaitItem()

            // After clearChat(), history was reset — query receives empty list
            assertTrue(historySlot.captured.isEmpty())

            cancelAndIgnoreRemainingEvents()
        }
    }

    // ─── toAssistantMessage mapping ───────────────────────────────────────────

    @Test
    fun `Text response maps to ChatMessage Assistant Text`() = runTest(testDispatcher) {
        givenSuccess(ChatResponse.Text("great choice"))
        val vm = buildViewModel()
        advanceUntilIdle()

        vm.send()
        advanceUntilIdle()

        val msg = vm.uiState.value.messages.last()
        assertTrue(msg is ChatMessage.Assistant.Text)
        assertEquals("great choice", (msg as ChatMessage.Assistant.Text).text)
    }

    @Test
    fun `WithItems response action is preserved in ChatMessage`() = runTest(testDispatcher) {
        val action = ChatAction.OpenRecommendations
        givenSuccess(ChatResponse.WithItems("check these out", listOf(1L), action))
        val vm = buildViewModel()
        advanceUntilIdle()

        vm.send()
        advanceUntilIdle()

        val msg = vm.uiState.value.messages.last() as ChatMessage.Assistant.WithItems
        assertEquals(action, msg.action)
    }

    @Test
    fun `pieces carry the resolved image path and the day they were last worn`() = runTest(testDispatcher) {
        coEvery { clothingRepository.getPieces(listOf(1L, 2L)) } returns DataResult.Success(
            listOf(PieceSummary(1L, "Tee", "images/tee.jpg", "2031-06-01"), PieceSummary(2L, "Scarf", null, null)),
        )
        givenSuccess(ChatResponse.WithItems("here", listOf(1L, 2L)))
        val vm = buildViewModel()

        vm.send()
        advanceUntilIdle()

        val msg = vm.uiState.value.messages.last() as ChatMessage.Assistant.WithItems
        assertEquals(listOf("/root/images/tee.jpg", null), msg.items.map { it.imagePath })
        assertEquals(listOf(LocalDate(2031, 6, 1), null), msg.items.map { it.lastWorn })
    }

    @Test
    fun `an answer stands without its pieces when they can't be read`() = runTest(testDispatcher) {
        coEvery { clothingRepository.getPieces(any()) } returns DataResult.Error(AppError.Unexpected(RuntimeException("no")))
        givenSuccess(ChatResponse.WithItems("here", listOf(1L)))
        val vm = buildViewModel()

        vm.send()
        advanceUntilIdle()

        assertEquals(ChatMessage.Assistant.WithItems("here", emptyList()), vm.uiState.value.messages.last())
    }

    @Test
    fun `an outfit that can't be shown in full gives no reasons`() = runTest(testDispatcher) {
        givenSuccess(ChatResponse.WithOutfit("nice look", listOf(1L, 2L), "", reasons = listOf(OutfitReason.OftenWornTogether)))
        val vm = buildViewModel()
        advanceUntilIdle()

        vm.send()
        advanceUntilIdle()

        assertTrue((vm.uiState.value.messages.last() as ChatMessage.Assistant.WithOutfit).reasons.isEmpty())
    }

    @Test
    fun `a stat keeps its sentence and names the page of its pieces`() = runTest(testDispatcher) {
        givenSuccess(ChatResponse.WithStat("You have 4 items you've never worn.", "Never worn", "4 items"))
        val vm = buildViewModel()

        vm.send()
        advanceUntilIdle()

        assertEquals(
            ChatMessage.Assistant.WithItems("You have 4 items you've never worn.", emptyList(), title = "Never worn"),
            vm.uiState.value.messages.last(),
        )
    }

    @Test
    fun `an answer that arrives after clearing doesn't land in the new chat`() = runTest(testDispatcher) {
        val answer = CompletableDeferred<Result<ChatResponse>>()
        coEvery { chatRepository.query(any(), any()) } coAnswers { answer.await() }
        val vm = buildViewModel()

        vm.send()
        vm.clearChat()
        answer.complete(Result.success(ChatResponse.Text("late")))
        advanceUntilIdle()

        assertEquals(emptyList(), vm.uiState.value.messages)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun `a call that fails because the chat was cleared says nothing`() = runTest(testDispatcher) {
        coEvery { chatRepository.query(any(), any()) } coAnswers {
            // As a provider does that wraps the closed connection in an error of its own.
            runCatching<ChatResponse> { awaitCancellation() }.recoverCatching { error("closed") }
        }
        val vm = buildViewModel()

        vm.send()
        vm.clearChat()
        advanceUntilIdle()

        assertEquals(emptyList(), vm.uiState.value.messages)
    }

    @Test
    fun `the first questions name the piece worn most`() = runTest(testDispatcher) {
        every { clothingRepository.mostWornName() } returns flowOf("Brown boots")
        val vm = buildViewModel()
        advanceUntilIdle()

        assertEquals("Brown boots", vm.uiState.value.examplePiece)
    }
}
