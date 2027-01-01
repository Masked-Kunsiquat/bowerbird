package com.closet.features.chat

import androidx.lifecycle.ViewModel
import com.closet.core.data.repository.ClothingRepository
import com.closet.core.data.repository.ImagePathResolver
import com.closet.features.chat.model.ChatItemSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class ChatPiecesViewModel(private val clothingRepository: ClothingRepository, private val images: ImagePathResolver) : ViewModel() {
    private val _pieces = MutableStateFlow<List<ChatItemSummary>?>(null)

    /** Null until they are read. */
    val pieces: StateFlow<List<ChatItemSummary>?> = _pieces

    /** When they can't be read, what was there stays, or the page says that there is nothing to show. */
    suspend fun load(ids: List<Long>) {
        _pieces.value = clothingRepository.chatItems(ids, images) ?: _pieces.value.orEmpty()
    }
}
