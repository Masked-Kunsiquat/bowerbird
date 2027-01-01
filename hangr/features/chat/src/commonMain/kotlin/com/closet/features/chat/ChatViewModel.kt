package com.closet.features.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.closet.core.data.ai.ChatResponse
import com.closet.core.data.ai.ConversationTurn
import com.closet.core.data.repository.ClothingRepository
import com.closet.core.data.repository.ImagePathResolver
import com.closet.core.data.repository.SuggestionWearer
import com.closet.core.data.repository.SuggestionWears
import com.closet.core.data.time.AppClock
import com.closet.core.data.util.EmbeddingIndex
import com.closet.features.chat.ai.ChatAiProviderSelector
import com.closet.features.chat.model.ChatItemSummary
import com.closet.features.chat.model.ChatMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import shared.base.result.DataResult

private val logger = Logger.withTag("ChatViewModel")

class ChatViewModel(
    private val chatRepository: ChatRepository,
    private val clothingRepository: ClothingRepository,
    private val imagePathResolver: ImagePathResolver,
    private val providerSelector: ChatAiProviderSelector,
    private val embeddingIndex: EmbeddingIndex,
    router: ChatRouter,
    suggestionWearer: SuggestionWearer,
    clock: AppClock,
) : ViewModel() {

    // Rolling conversation history — max 6 turns (3 exchanges). Never persisted.
    // Only appended on successful responses; cleared by clearChat().
    private val history = mutableListOf<ConversationTurn>()

    private val initialState = ChatUiState(isIndexReady = embeddingIndex.size > 0, answersFromRecords = router.answersFromRecords)
    private val _uiState = MutableStateFlow(initialState)
    val uiState: StateFlow<ChatUiState> = combine(
        _uiState,
        providerSelector.providerLabel(),
        clothingRepository.mostWornName(),
    ) { state, label, mostWorn -> state.copy(providerLabel = label, examplePiece = mostWorn) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            initialState,
        )

    /** The question being answered. */
    private var asking: Job? = null

    fun onInputChanged(text: String) {
        _uiState.update { it.copy(inputText = text) }
    }

    fun sendMessage() {
        val text = _uiState.value.inputText.trim()
        if (text.isBlank() || _uiState.value.isLoading) return

        // Snapshot history before launching — immutable view passed to the coroutine.
        val historySnapshot = history.toList()

        _uiState.update { it.copy(isIndexReady = embeddingIndex.size > 0) }
        _uiState.update { state ->
            state.copy(
                messages = state.messages + ChatMessage.User(text) + ChatMessage.Assistant.Thinking,
                inputText = "",
                isLoading = true,
            )
        }

        asking = viewModelScope.launch {
            val answer = chatRepository.query(text, historySnapshot)
            // A call cut off by clearing the chat may come back as a failure.
            ensureActive()
            answer.fold(
                onSuccess = { response ->
                    val message = response.toAssistantMessage()

                    // Instant answers count too: "what colors were those?" may follow one.
                    history.add(ConversationTurn(ConversationTurn.Role.User, text))
                    history.add(ConversationTurn(ConversationTurn.Role.Assistant, response.conversationText))
                    // Cap at 6 turns (3 exchanges) — drop oldest first.
                    while (history.size > 6) history.removeAt(0)

                    _uiState.update { state ->
                        state.copy(
                            messages = state.messages.dropLast(1) + message,
                            isLoading = false,
                        )
                    }
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    logger.w("ChatViewModel: query failed", error)
                    val errorText = chatErrorMessage(error)
                    _uiState.update { state ->
                        state.copy(
                            messages = state.messages.dropLast(1) +
                                ChatMessage.Assistant.Error(errorText),
                            isLoading = false,
                        )
                    }
                },
            )
        }
    }

    /** "Wear today" on the outfits in this chat. */
    val wears = SuggestionWears(suggestionWearer, clock, viewModelScope)

    fun clearChat() {
        // An answer still on its way belongs to the chat that is gone.
        asking?.cancel()
        history.clear()
        _uiState.update { it.copy(messages = emptyList(), inputText = "", isLoading = false, isIndexReady = embeddingIndex.size > 0) }
    }

    private suspend fun ChatResponse.toAssistantMessage(): ChatMessage.Assistant = when (this) {
        is ChatResponse.Text -> ChatMessage.Assistant.Text(text)

        is ChatResponse.WithItems -> ChatMessage.Assistant.WithItems(text, lookupItems(itemIds), action)

        is ChatResponse.WithOutfit -> {
            val items = lookupItems(itemIds)
            // The reasons are about the whole outfit: none when a piece of it can't be shown.
            ChatMessage.Assistant.WithOutfit(text, items, reason, date, reasons.takeIf { items.size == itemIds.size }.orEmpty())
        }

        is ChatResponse.WithStat -> ChatMessage.Assistant.WithItems(text, lookupItems(itemIds), title = label)
    }

    /** The conversational text of any [ChatResponse], stored as the assistant's history turn. */
    private val ChatResponse.conversationText: String
        get() = when (this) {
            is ChatResponse.Text -> text
            is ChatResponse.WithItems -> text
            is ChatResponse.WithOutfit -> text
            is ChatResponse.WithStat -> text
        }

    /** The pieces an answer names; none when they can't be read, and then the sentence stands alone. */
    private suspend fun lookupItems(ids: List<Long>): List<ChatItemSummary> = clothingRepository.chatItems(ids, imagePathResolver).orEmpty()
}

/** The pieces with these [ids] as the chat shows them, or null when they can't be read. */
internal suspend fun ClothingRepository.chatItems(ids: List<Long>, images: ImagePathResolver): List<ChatItemSummary>? =
    (getPieces(ids) as? DataResult.Success)?.data?.map { piece ->
        ChatItemSummary(
            id = piece.id,
            name = piece.name,
            imagePath = piece.imagePath?.let(images::absolutePath),
            lastWorn = piece.lastWorn?.let { LocalDate.Formats.ISO.parseOrNull(it) },
        )
    }
