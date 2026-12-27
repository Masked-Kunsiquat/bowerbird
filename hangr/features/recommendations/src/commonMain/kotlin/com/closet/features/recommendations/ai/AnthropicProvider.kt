package com.closet.features.recommendations.ai

import com.closet.core.data.ai.OutfitAiProvider
import com.closet.core.data.ai.OutfitComboPayload
import com.closet.core.data.ai.OutfitPrompt
import com.closet.core.data.ai.OutfitReason
import com.closet.core.data.repository.AiPreferencesRepository
import com.closet.core.data.di.AiHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import co.touchlab.kermit.Logger

private val logger = Logger.withTag("AnthropicProvider")

// ---------------------------------------------------------------------------
// AnthropicProvider
// ---------------------------------------------------------------------------

/**
 * [OutfitAiProvider] backed by the Anthropic Messages API (Claude).
 *
 * Calls `POST https://api.anthropic.com/v1/messages` with the `x-api-key` / `anthropic-version`
 * header pair required by the Anthropic API. Unlike the OpenAI Chat Completions shape, the
 * system prompt is a top-level field on the request body (not a `messages` entry with
 * `role: "system"`), and the response text is extracted from `content[0].text` rather than
 * `choices[0].message.content`.
 *
 * Configuration:
 * - **API key** — stored in [AiPreferencesRepository] via `getAnthropicApiKey()`.
 * - **Model** — defaults to `claude-haiku-4-5-20251001`. Haiku is intentionally chosen for
 *   low latency and cost on a mobile-triggered request.
 *
 * Returns [Result.failure] on: missing API key, HTTP error, network error, JSON parse failure.
 * The outfits are then shown without a reason — this class never throws.
 *
 * Not bound to [OutfitAiProvider] in Koin — it is a plain `single` injected
 * directly into [OutfitExplainer] alongside [OnDeviceRecommendationProvider] and [OpenAiProvider], and the
 * explainer's provider-selection switch picks the active implementation at runtime.
 *
 * @param aiHttpClient the AI inference client (120 s timeouts); see [AiHttpClient].
 */
class AnthropicProvider(
    aiHttpClient: AiHttpClient,
    private val aiPreferencesRepository: AiPreferencesRepository,
    private val json: Json,
) : OutfitAiProvider {

    private val client: HttpClient = aiHttpClient.client

    companion object {
        private const val MESSAGES_ENDPOINT = "https://api.anthropic.com/v1/messages"
        private const val ANTHROPIC_VERSION_HEADER = "anthropic-version"
        private const val ANTHROPIC_VERSION = "2023-06-01"
        private const val API_KEY_HEADER = "x-api-key"
        /** Fallback model used when no model is configured in prefs. */
        internal const val DEFAULT_MODEL = "claude-haiku-4-5-20251001"
        private const val MAX_OUTPUT_TOKENS = 512
    }

    override suspend fun explainOutfits(outfits: List<OutfitComboPayload>): Result<List<OutfitReason>> {
        if (outfits.isEmpty()) {
            return Result.failure(IllegalArgumentException("No outfits to explain"))
        }

        val apiKey = aiPreferencesRepository.getAnthropicApiKey().first()
        if (apiKey.isBlank()) {
            return Result.failure(
                IllegalStateException("Anthropic API key is not configured")
            )
        }

        val model = aiPreferencesRepository.getAnthropicModel().first()
            .takeIf { it.isNotBlank() } ?: DEFAULT_MODEL

        return try {
            val requestBody = buildRequestBody(model, OutfitPrompt.message(outfits))

            val responseText: String = client.post(MESSAGES_ENDPOINT) {
                contentType(ContentType.Application.Json)
                header(API_KEY_HEADER, apiKey)
                header(ANTHROPIC_VERSION_HEADER, ANTHROPIC_VERSION)
                setBody(requestBody)
            }.body<String>()

            Result.success(parseResponse(responseText, outfits))
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            logger.w("AnthropicProvider inference failed", e)
            Result.failure(e)
        }
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    /**
     * Builds the Anthropic Messages API request body as a raw JSON string.
     *
     * The Anthropic API takes the system prompt as a top-level `"system"` field rather than
     * as a `messages` entry, and requires a `"max_tokens"` cap. The user message carries the
     * outfits.
     *
     * Shape:
     * ```json
     * {
     *   "model": "claude-haiku-4-5-20251001",
     *   "max_tokens": 512,
     *   "system": "<OutfitPrompt.SYSTEM>",
     *   "messages": [
     *     { "role": "user", "content": "<OutfitPrompt.message>" }
     *   ]
     * }
     * ```
     */
    private fun buildRequestBody(model: String, message: String): String =
        buildString {
            append("{")
            append("\"model\":${model.asJsonString()},")
            append("\"max_tokens\":$MAX_OUTPUT_TOKENS,")
            append("\"system\":${OutfitPrompt.SYSTEM.asJsonString()},")
            append("\"messages\":[")
            append("{\"role\":\"user\",\"content\":${message.asJsonString()}}")
            append("]")
            append("}")
        }

    /** Wraps a string in JSON double-quotes, escaping backslashes, control characters, and quotes. */
    private fun String.asJsonString(): String =
        "\"${replace("\\", "\\\\")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
            .replace("\b", "\\b")
            .replace("\u000C", "\\f")
            .replace("\"", "\\\"")}\""

    /**
     * Parses the Anthropic Messages API response.
     *
     * The model content is a top-level JSON array of objects, each with `combo_id` (Int)
     * and `reason` (String), embedded in `content[0].text`:
     * ```json
     * { "content": [ { "type": "text", "text": "[{\"combo_id\":0,\"reason\":\"...\"}]" } ], ... }
     * ```
     *
     * Throws [IllegalStateException] on any structural mismatch; the caller catches it.
     */
    private fun parseResponse(responseText: String, outfits: List<OutfitComboPayload>): List<OutfitReason> {
        val root = json.parseToJsonElement(responseText.trim()).jsonObject
        val contentArray = root["content"]?.jsonArray
            ?: error("content missing from Anthropic response")
        check(contentArray.isNotEmpty()) { "content array is empty in Anthropic response" }

        val text = contentArray[0].jsonObject["text"]?.jsonPrimitive?.content
            ?: error("content[0].text missing from Anthropic response")

        return OutfitPrompt.reasons(json, text, outfits)
    }
}
