package com.closet.core.data.ai

import kotlinx.datetime.LocalDate

/**
 * Contract for AI providers that answer free-form wardrobe questions.
 *
 * The caller
 * passes a user message and a pre-built wardrobe context block, and the provider
 * returns a structured [ChatResponse] describing what the UI should render.
 *
 * Implementations live in `features/chat/`:
 * - `NanoChatProvider`     — on-device Gemini Nano (full flavor only)
 * - `AnthropicChatProvider`— Claude via Anthropic Messages API
 * - `OpenAiChatProvider`   — any OpenAI Chat Completions-compatible endpoint
 * - `GeminiChatProvider`   — Google Gemini via native generateContent API
 *
 * All providers instruct the model to return a structured JSON object matching
 * one of the [ChatResponse] subtypes. [ChatResponseParser] handles parsing.
 */
interface ChatAiProvider {
    /**
     * Sends [userMessage] to the model with [context] as the wardrobe context block.
     *
     * [context] is a formatted prose block built by `ChatRepository.buildContextBlock`
     * listing the top-K retrieved items with their IDs, names, wear counts, and metadata.
     * The system prompt instructs the model to reference only IDs present in this block.
     *
     * [history] is an optional rolling list of prior turns (capped to the last 3 exchanges
     * by the caller). Providers map this to their native message-array format; Nano
     * flattens the last 1 exchange into the single-string prompt.
     *
     * @return [Result.success] with a parsed [ChatResponse], or [Result.failure] on any
     *         error (key missing, HTTP error, JSON parse failure). Never throws.
     */
    suspend fun chat(
        userMessage: String,
        context: String,
        history: List<ConversationTurn> = emptyList(),
    ): Result<ChatResponse>
}

/**
 * Optional next action embedded in a [ChatResponse].
 *
 * Surfaced as a button below the message, except on an outfit, whose card has its own — one tap triggers the action without leaving chat.
 * The model only suggests an action when the intent is unambiguous; the parser rejects
 * malformed or type-mismatched actions silently (falls back to no action).
 */
sealed interface ChatAction {
    /**
     * Log [itemIds] as a wear — routes through the existing log confirmation flow.
     *
     * [itemIds] must contain between 2 and 4 entries (inclusive); the parser enforces
     * this constraint and returns null for any action block that violates it. Callers
     * constructing [LogOutfit] directly should ensure the same invariant.
     */
    data class LogOutfit(val itemIds: List<Long>) : ChatAction

    /** Navigate to the detail screen for [itemId]. */
    data class OpenItem(val itemId: Long) : ChatAction

    /** Navigate to the recommendations screen. */
    data object OpenRecommendations : ChatAction
}

/** Structured response returned by every [ChatAiProvider] implementation. */
sealed interface ChatResponse {
    companion object {
        /** How many pieces an outfit may have: hangr's own suggestions go up to seven. */
        val OUTFIT_SIZES = 2..7
    }

    /** Plain conversational answer — no specific items to surface in the UI. */
    data class Text(val text: String) : ChatResponse

    /**
     * Answer references a set of specific wardrobe items (e.g. "haven't worn lately").
     * [itemIds] are resolved DB item IDs from the context block — always from the wardrobe.
     * [action] is an optional next action the model suggests (e.g. [ChatAction.OpenItem]).
     */
    data class WithItems(
        val text: String,
        val itemIds: List<Long>,
        val action: ChatAction? = null,
    ) : ChatResponse

    /**
     * Answer is an outfit suggestion.
     * [itemIds] are the items forming the outfit ([OUTFIT_SIZES] of them).
     * [reason] is the AI's one-sentence rationale.
     * [action] is an optional next action (e.g. [ChatAction.LogOutfit] — only accepted when
     * [itemIds] has [OUTFIT_SIZES] entries, matching the outfit).
     */
    data class WithOutfit(
        val text: String,
        val itemIds: List<Long>,
        val reason: String,
        val action: ChatAction? = null,
        /** The day the outfit is for: on that day it can be worn. Null from an AI, which doesn't say which day it meant. */
        val date: LocalDate? = null,
        /** Why hangr chose it; an AI writes its own [reason]. */
        val reasons: List<OutfitReason> = emptyList(),
    ) : ChatResponse

    /**
     * Answer is a direct data stat returned by [com.closet.features.chat.ChatRouter]
     * without going through the RAG + provider pipeline.
     *
     * [label] is the stat name (e.g. "Wear count").
     * [value] is the formatted result (e.g. "14 times").
     * [itemIds] are the relevant item IDs (empty for aggregate stats).
     */
    data class WithStat(
        val text: String,
        val label: String,
        val value: String,
        val itemIds: List<Long> = emptyList(),
    ) : ChatResponse
}
