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
import io.ktor.http.Url
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import co.touchlab.kermit.Logger

private val logger = Logger.withTag("OpenAiProvider")

// ---------------------------------------------------------------------------
// OpenAiProvider
// ---------------------------------------------------------------------------

/**
 * [OutfitAiProvider] backed by any OpenAI Chat Completions-compatible HTTP endpoint.
 *
 * Compatible with: OpenAI, Google Gemini cloud (v1beta), Ollama, Groq, Mistral, and any
 * other service that exposes `POST /v1/chat/completions` with OpenAI request/response shapes.
 *
 * Configuration (all stored in [AiPreferencesRepository]):
 * - **API key** — `Authorization: Bearer <key>`. Required for cloud providers; Ollama accepts
 *   any non-empty string.
 * - **Base URL** — defaults to `https://api.openai.com`. Override for Ollama / Groq / etc.
 *   Trailing slashes are normalized before use.
 * - **Model** — defaults to `gpt-4o-mini`. Override per provider (e.g. `gemini-2.0-flash`,
 *   `llama3`, `mixtral-8x7b-32768`).
 *
 * Returns [Result.failure] on any of: missing API key, HTTP error, network error, JSON parse
 * failure. The outfits are then shown without a reason — this class never throws.
 *
 * Not bound to [OutfitAiProvider] in Koin — the Settings
 * UI provider selector switches between [OnDeviceRecommendationProvider], [OpenAiProvider], and future providers
 * at runtime.
 *
 * @param aiHttpClient the AI inference client (120 s timeouts); see [AiHttpClient].
 */
class OpenAiProvider(
    aiHttpClient: AiHttpClient,
    private val aiPreferencesRepository: AiPreferencesRepository,
    private val json: Json,
) : OutfitAiProvider {

    private val client: HttpClient = aiHttpClient.client

    companion object {
        private const val DEFAULT_BASE_URL = "https://api.openai.com"
        private const val DEFAULT_MODEL = "gpt-4o-mini"
    }

    override suspend fun explainOutfits(outfits: List<OutfitComboPayload>): Result<List<OutfitReason>> {
        if (outfits.isEmpty()) {
            return Result.failure(IllegalArgumentException("No outfits to explain"))
        }

        val apiKey = aiPreferencesRepository.getOpenAiApiKey().first()
        if (apiKey.isBlank()) {
            return Result.failure(
                IllegalStateException("OpenAI-compatible API key is not configured")
            )
        }

        val rawBaseUrl = aiPreferencesRepository.getOpenAiBaseUrl().first()
        val completionsUrl = buildCompletionsUrl(rawBaseUrl)
        val model = aiPreferencesRepository.getOpenAiModel().first().takeIf { it.isNotBlank() }
            ?: DEFAULT_MODEL

        return try {
            val requestBody = buildRequestBody(model, OutfitPrompt.message(outfits))

            val responseText: String = client.post(completionsUrl) {
                contentType(ContentType.Application.Json)
                header(HttpHeaders.Authorization, "Bearer $apiKey")
                setBody(requestBody)
            }.body<String>()

            Result.success(parseResponse(responseText, outfits))
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            logger.w("OpenAiProvider inference failed (url=$completionsUrl, model=$model)", e)
            Result.failure(e)
        }
    }

    /**
     * Builds the full chat-completions endpoint URL from the user-supplied base.
     *
     * Rules:
     * - Blank → use [DEFAULT_BASE_URL] + `/v1/chat/completions`.
     * - Base has no path (or only `/`) → append `/v1/chat/completions` (standard OpenAI layout).
     * - Base already has a non-trivial path (e.g. `/v1beta/openai` for Gemini,
     *   `/openai` for Groq) → append only `/chat/completions` to avoid duplicating
     *   the version segment and producing `.../v1beta/openai/v1/chat/completions`.
     */
    private fun buildCompletionsUrl(raw: String): String {
        val base = (if (raw.isBlank()) DEFAULT_BASE_URL else raw).trimEnd('/')
        val path = try { Url(base).encodedPath } catch (e: Exception) { "" }
        return if (path.isBlank() || path == "/") "$base/v1/chat/completions" else "$base/chat/completions"
    }

    /**
     * Builds the OpenAI Chat Completions request body as a raw JSON string.
     *
     * Manual serialization keeps the request shape self-contained and avoids
     * declaring internal DTOs annotated with @Serializable in this module.
     *
     * Shape:
     * ```json
     * {
     *   "model": "gpt-4o-mini",
     *   "messages": [
     *     { "role": "system", "content": "<OutfitPrompt.SYSTEM>" },
     *     { "role": "user",   "content": "<OutfitPrompt.message>" }
     *   ]
     * }
     * ```
     */
    private fun buildRequestBody(model: String, message: String): String =
        buildString {
            append("{")
            append("\"model\":${model.asJsonString()},")
            append("\"messages\":[")
            append("{\"role\":\"system\",\"content\":${OutfitPrompt.SYSTEM.asJsonString()}},")
            append("{\"role\":\"user\",\"content\":${message.asJsonString()}}")
            append("]")
            append("}")
        }

    /** Wraps a string in JSON double-quotes, escaping backslashes, quotes, and control characters. */
    private fun String.asJsonString(): String =
        "\"${replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
            .replace("\b", "\\b")
            .replace("\u000C", "\\f")}\""

    /**
     * Parses the OpenAI Chat Completions response.
     *
     * The model content is expected to be a top-level JSON array of objects, each with
     * `combo_id` (Int) and `reason` (String):
     * ```json
     * [{"combo_id": 0, "reason": "..."}, {"combo_id": 3, "reason": "..."}, {"combo_id": 7, "reason": "..."}]
     * ```
     *
     * Outer OpenAI envelope shape:
     * ```json
     * { "choices": [ { "message": { "content": "[...]" } } ] }
     * ```
     *
     * Throws [IllegalStateException] on any structural mismatch; the caller catches it.
     */
    private fun parseResponse(responseText: String, outfits: List<OutfitComboPayload>): List<OutfitReason> {
        val root = json.parseToJsonElement(responseText.trim()).jsonObject
        val choices = root["choices"]?.jsonArray
            ?: error("choices missing from OpenAI response")
        check(choices.isNotEmpty()) { "choices array is empty in OpenAI response" }

        val content = choices[0].jsonObject["message"]
            ?.jsonObject?.get("content")
            ?.jsonPrimitive?.content
            ?: error("choices[0].message.content missing from OpenAI response")

        return OutfitPrompt.reasons(json, content, outfits)
    }
}
