package com.closet.features.chat

import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import com.closet.core.data.util.DataResult
import com.closet.core.data.repository.SuggestionWearer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.closet.core.data.ai.ChatResponse
import com.closet.core.data.ai.ConversationTurn
import com.closet.core.data.dao.ClothingDao
import com.closet.core.data.repository.ImagePathResolver
import com.closet.core.data.util.EmbeddingIndex
import com.closet.features.chat.ai.ChatAiProviderSelector
import com.closet.features.chat.model.ChatItemSummary
import com.closet.features.chat.model.ChatMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val logger = Logger.withTag("ChatViewModel")

class ChatViewModel(
    private val chatRepository: ChatRepository,
    private val clothingDao: ClothingDao,
    private val imagePathResolver: ImagePathResolver,
    private val providerSelector: ChatAiProviderSelector,
    private val embeddingIndex: EmbeddingIndex,
    private val suggestionWearer: SuggestionWearer,
) : ViewModel() {

    // Rolling conversation history — max 6 turns (3 exchanges). Never persisted.
    // Only appended on successful responses; cleared by clearChat().
    private val history = mutableListOf<ConversationTurn>()

    private val _uiState = MutableStateFlow(ChatUiState(isIndexReady = embeddingIndex.size > 0))
    val uiState: StateFlow<ChatUiState> = combine(
        _uiState,
        providerSelector.providerLabel(),
    ) { state, label -> state.copy(providerLabel = label) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            ChatUiState(isIndexReady = embeddingIndex.size > 0),
        )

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

        viewModelScope.launch {
            chatRepository.query(text, historySnapshot).fold(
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

    private val _wearResult = MutableSharedFlow<WearResult>()
    val wearResult: SharedFlow<WearResult> = _wearResult.asSharedFlow()

    /** Puts the outfit in today's journal, and only there; a second tap does nothing. */
    fun wearToday(itemIds: Set<Long>) {
        if (itemIds.isEmpty() || itemIds in _uiState.value.worn) return
        _uiState.update { it.copy(worn = it.worn + setOf(itemIds)) }
        viewModelScope.launch {
            when (val result = suggestionWearer.wear(itemIds.toList())) {
                is DataResult.Success -> _wearResult.emit(WearResult.Worn(itemIds, result.data.id.takeIf { result.data.isNew }))
                else -> {
                    _uiState.update { it.copy(worn = it.worn - setOf(itemIds)) }
                    _wearResult.emit(WearResult.Failed)
                }
            }
        }
    }

    fun undoWear(worn: WearResult.Worn) {
        val logId = worn.logId ?: return
        viewModelScope.launch {
            try {
                suggestionWearer.undo(logId)
                _uiState.update { it.copy(worn = it.worn - setOf(worn.itemIds)) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                logger.w("ChatViewModel: undoing a wear failed", e)
                _wearResult.emit(WearResult.Failed)
            }
        }
    }

    fun clearChat() {
        history.clear()
        _uiState.update { it.copy(messages = emptyList(), inputText = "") }
    }

    private suspend fun ChatResponse.toAssistantMessage(): ChatMessage.Assistant = when (this) {
        is ChatResponse.Text -> ChatMessage.Assistant.Text(text)
        is ChatResponse.WithItems -> ChatMessage.Assistant.WithItems(text, lookupItems(itemIds), action)
        is ChatResponse.WithOutfit -> ChatMessage.Assistant.WithOutfit(text, lookupItems(itemIds), reason, action, forToday, reasons)
        is ChatResponse.WithStat -> ChatMessage.Assistant.WithStat(text, label, value, lookupItems(itemIds))
    }

    /** The conversational text of any [ChatResponse], stored as the assistant's history turn. */
    private val ChatResponse.conversationText: String
        get() = when (this) {
            is ChatResponse.Text -> text
            is ChatResponse.WithItems -> text
            is ChatResponse.WithOutfit -> text
            is ChatResponse.WithStat -> text
        }

    private suspend fun lookupItems(ids: List<Long>): List<ChatItemSummary> = try {
        val detailMap = clothingDao.getItemDetailsByIds(ids).associateBy { it.item.id }
        ids.mapNotNull { id ->
            detailMap[id]?.let { detail ->
                val name = detail.brand?.let { "${it.name} ${detail.item.name}" }
                    ?: detail.item.name
                ChatItemSummary(
                    id = id,
                    name = name,
                    imagePath = detail.item.imagePath?.let(imagePathResolver::absolutePath),
                )
            }
        }
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        logger.w("ChatViewModel: item lookup failed", e)
        emptyList()
    }
}

/** What "Wear today" did. */
sealed interface WearResult {
    /** In today's journal; [logId] is null when it already was, so there is nothing to undo. */
    data class Worn(val itemIds: Set<Long>, val logId: Long?) : WearResult

    data object Failed : WearResult
}
