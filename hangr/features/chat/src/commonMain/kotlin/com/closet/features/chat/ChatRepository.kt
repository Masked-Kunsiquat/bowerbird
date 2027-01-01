package com.closet.features.chat

import co.touchlab.kermit.Logger
import com.closet.core.data.ai.ChatResponse
import com.closet.core.data.ai.ConversationTurn
import com.closet.core.data.ai.tools.ToolCallingChatProvider
import com.closet.core.data.ai.tools.ToolChatRunner
import com.closet.core.data.ai.tools.ToolsUnsupportedException
import com.closet.core.data.dao.ClothingDao
import com.closet.core.data.model.ClothingItemDetail
import com.closet.core.data.util.EmbeddingEncoder
import com.closet.core.data.util.EmbeddingIndex
import com.closet.features.chat.ai.ChatAiProviderSelector
import kotlinx.coroutines.CancellationException

private val logger = Logger.withTag("ChatRepository")

/**
 * Chat entry point. [OutfitAnswerer], [PiecesAnswerer] and [ChatRouter] are always asked first: a suggestion
 * comes from hangr's own engine and the other answers from the database, so no provider is even selected.
 *
 * Everything else goes to the selected provider. One that is a [ToolCallingChatProvider] and reports
 * [ToolCallingChatProvider.supportsTools] is driven by [ToolChatRunner]. For the others, and when the
 * server rejects tools, the RAG pipeline runs:
 * encode query → retrieve top-K items → build context block → call AI provider.
 *
 * In the FOSS flavor [ChatRouter] is a no-op stub, so every other query goes to the provider.
 */
class ChatRepository(
    private val outfits: OutfitAnswerer,
    private val pieces: PiecesAnswerer,
    private val router: ChatRouter,
    private val encoder: EmbeddingEncoder,
    private val index: EmbeddingIndex,
    private val clothingDao: ClothingDao,
    private val providerSelector: ChatAiProviderSelector,
    private val toolRunner: ToolChatRunner,
) {
    suspend fun query(
        userMessage: String,
        history: List<ConversationTurn> = emptyList(),
    ): Result<ChatResponse> {
        return try {
            ownAnswer("outfit suggestion") { outfits.answer(userMessage) }?.let { return Result.success(it) }
            ownAnswer("search") { pieces.answer(userMessage) }?.let { return Result.success(it) }
            when (val routed = router.route(userMessage)) {
                is ChatRouter.RouterResult.Routed -> return Result.success(routed.response)
                is ChatRouter.RouterResult.Unrouted -> Unit
            }

            // Selected per query, because Nano's availability can change.
            val selected = providerSelector.current()
            selected.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            val provider = selected.getOrElse { return Result.failure(it) }
            if (provider is ToolCallingChatProvider && supportsToolsSafely(provider)) {
                val toolResult = toolRunner.run(provider, userMessage, history)
                val toolError = toolResult.exceptionOrNull()
                if (toolError is CancellationException) throw toolError
                // The server rejected tools: retry this message once on the RAG path.
                if (toolError !is ToolsUnsupportedException) return toolResult
            }

            val queryVec = encoder.encode(userMessage).getOrElse {
                if (it is CancellationException) throw it
                return Result.failure(it)
            }
            val itemIds = index.search(queryVec, topK = 5)
            val items = if (itemIds.isEmpty()) {
                emptyList()
            } else {
                val detailMap = clothingDao.getItemDetailsByIds(itemIds).associateBy { it.item.id }
                itemIds.mapNotNull { detailMap[it] } // restore cosine-similarity rank
            }
            // Context is built once and injected into the provider's system message only.
            // History turns are passed separately — providers never re-inject context per turn.
            val context = buildContextBlock(items)
            val chatResult = provider.chat(userMessage, context, history)
            chatResult.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            chatResult
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(e)
        }
    }

    /** Null as well when [ask] fails: the assistant may still have an answer. */
    private suspend fun ownAnswer(what: String, ask: suspend () -> ChatResponse?): ChatResponse? =
        try {
            ask()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logger.w("ChatRepository: the $what failed", e)
            null
        }

    private suspend fun supportsToolsSafely(provider: ToolCallingChatProvider): Boolean =
        try {
            provider.supportsTools()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            false
        }

    internal fun buildContextBlock(items: List<ClothingItemDetail>): String {
        if (items.isEmpty()) return "No wardrobe items available."
        return buildString {
            appendLine("Wardrobe context (${items.size} items):")
            items.forEach { detail ->
                val item = detail.item
                val name = (detail.brand?.let { "${it.name} ${item.name}" } ?: item.name)
                    .replace(Regex("\\s+"), " ").trim()
                // No positional number: small models confuse a list index with the [ID:…].
                append("- [ID:${item.id}] $name")
                val category = buildString {
                    detail.category?.let { cat -> append(cat.name) }
                    detail.subcategory?.let { sub ->
                        if (isNotEmpty()) append(" > ")
                        append(sub.name)
                    }
                }
                if (category.isNotEmpty()) append(" ($category)")
                if (detail.colors.isNotEmpty()) {
                    append(", Colors: ${detail.colors.joinToString { it.name }}")
                }
                if (detail.materials.isNotEmpty()) {
                    append(", Materials: ${detail.materials.joinToString { it.name }}")
                }
                val descText = item.semanticDescription
                    ?.substringBefore("Notes:")
                    ?.replace(Regex("\\s+"), " ")
                    ?.trim()
                    .orEmpty()
                val captionText = item.imageCaption?.trim().orEmpty()
                if (descText.isNotEmpty()) append(". $descText")
                if (captionText.isNotEmpty()) append(". $captionText")
                appendLine()
            }
        }.trim()
    }
}
