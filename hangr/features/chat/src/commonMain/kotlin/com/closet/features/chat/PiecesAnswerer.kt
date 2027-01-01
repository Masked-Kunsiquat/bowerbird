package com.closet.features.chat

import com.closet.core.data.ai.ChatResponse
import com.closet.core.data.ai.tools.PieceFinder

/** Answers "Which watches do I own?" from the closet itself. Needs no AI, so it works on every phone and flavor. */
class PiecesAnswerer(private val finder: PieceFinder) {
    /** Null when [message] asks for something else, or names clothes in words the closet doesn't know. */
    suspend fun answer(message: String): ChatResponse? {
        val asked = PiecesQuestion.owned(message) ?: return null
        val pieces = finder.find(asked) ?: return null
        if (pieces.isEmpty()) return ChatResponse.Text("I can't find “$asked” in your closet.")
        val count = if (pieces.size == 1) "1 piece" else "${pieces.size} pieces"
        return ChatResponse.WithStat(
            text = "I found $count for “$asked”.",
            label = "In your closet",
            value = count,
            itemIds = pieces.map { it.item.id },
        )
    }
}
