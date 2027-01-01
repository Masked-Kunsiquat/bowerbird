package com.closet.features.chat.model

import com.closet.core.data.ai.ChatAction
import com.closet.core.data.ai.OutfitReason
import kotlinx.datetime.LocalDate

sealed interface ChatMessage {
    data class User(val text: String) : ChatMessage
    sealed interface Assistant : ChatMessage {
        data class Text(val text: String) : Assistant
        data class WithItems(
            val text: String,
            val items: List<ChatItemSummary>,
            val action: ChatAction? = null,
            /** What the pieces have in common, for the page that lists them all; null when nobody said. */
            val title: String? = null,
        ) : Assistant
        data class WithOutfit(
            val text: String,
            val items: List<ChatItemSummary>,
            val reason: String,
            /** The day it is for; null when nobody said. */
            val date: LocalDate? = null,
            val reasons: List<OutfitReason> = emptyList(),
        ) : Assistant
        data object Thinking : Assistant
        data class Error(val text: String) : Assistant
    }
}

/**
 * Lightweight item representation for display inside a chat message.
 * [imagePath] is the resolved absolute path of the item's image, or null if the item has no image.
 * Existence is not checked; the image loader's error slot handles a missing file.
 * [lastWorn] is null for a piece that was never worn.
 */
data class ChatItemSummary(
    val id: Long,
    val name: String,
    val imagePath: String?,
    val lastWorn: LocalDate? = null,
)
