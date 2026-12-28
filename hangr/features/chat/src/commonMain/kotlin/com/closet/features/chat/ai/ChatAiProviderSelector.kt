package com.closet.features.chat.ai

import com.closet.core.data.ai.ChatAiProvider
import com.closet.core.data.ai.NanoAvailability
import com.closet.core.data.ai.ProviderNotConfiguredException
import com.closet.core.data.model.AiProvider
import com.closet.core.data.repository.AiPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/**
 * Selects the active [ChatAiProvider] based on the user's configured provider and
 * its current readiness state.
 *
 * Mirrors the provider-selection logic in `OutfitCoherenceScorer` but returns a
 * [Result] rather than a nullable value, so callers can surface a human-readable
 * error message when the active provider is not configured.
 */
class ChatAiProviderSelector(
    private val nanoProvider: OnDeviceChatProvider,
    private val openAiProvider: OpenAiChatProvider,
    private val anthropicProvider: AnthropicChatProvider,
    private val geminiProvider: GeminiChatProvider,
    private val aiPreferencesRepository: AiPreferencesRepository,
) {

    /**
     * Returns the active [ChatAiProvider] based on the user's selected provider and
     * the current readiness state. Returns [Result.failure] if the active provider is
     * not configured (key missing or Nano not ready), or if AI is switched off in Settings.
     */
    suspend fun current(): Result<ChatAiProvider> {
        return try {
            if (!aiPreferencesRepository.getAiEnabled().first()) return Result.failure(AiSwitchedOffException())
            when (val provider = aiPreferencesRepository.getSelectedProvider().first()) {
                AiProvider.Nano -> {
                    val message = nanoUnavailableMessage(aiPreferencesRepository.getNanoAvailability().first())
                    if (message != null) {
                        Result.failure(ProviderNotConfiguredException(message))
                    } else {
                        Result.success(nanoProvider)
                    }
                }
                AiProvider.OpenAi -> {
                    val key = aiPreferencesRepository.getOpenAiApiKey().first()
                    if (key.isBlank()) {
                        Result.failure(ProviderNotConfiguredException("OpenAI-compatible API key is not configured"))
                    } else {
                        Result.success(openAiProvider)
                    }
                }
                AiProvider.Anthropic -> {
                    val key = aiPreferencesRepository.getAnthropicApiKey().first()
                    if (key.isBlank()) {
                        Result.failure(ProviderNotConfiguredException("Anthropic API key is not configured"))
                    } else {
                        Result.success(anthropicProvider)
                    }
                }
                AiProvider.Gemini -> {
                    val key = aiPreferencesRepository.getGeminiApiKey().first()
                    if (key.isBlank()) {
                        Result.failure(ProviderNotConfiguredException("Gemini API key is not configured"))
                    } else {
                        Result.success(geminiProvider)
                    }
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Result.failure(e)
        }
    }

    /**
     * The header label for the currently selected provider: its [AiProvider.label], or for Nano
     * "On-device (<model>)" when the on-device provider reports a model label. Null with AI switched off.
     */
    fun providerLabel(): Flow<String?> =
        combine(aiPreferencesRepository.getAiEnabled(), aiPreferencesRepository.getSelectedProvider()) { enabled, provider ->
            if (!enabled) return@combine null
            val modelLabel = if (provider == AiProvider.Nano) nanoProvider.modelLabel() else null
            chatProviderLabel(provider, modelLabel)
        }
}

/** "AI features" is off in Settings, so nothing may go to a provider. */
class AiSwitchedOffException : Exception("AI is switched off")

/** Why the on-device provider can't be used for [availability], or null when it is ready. */
internal fun nanoUnavailableMessage(availability: NanoAvailability): String? = when (availability) {
    NanoAvailability.READY -> null
    NanoAvailability.NOT_SUPPORTED ->
        "On-device AI isn't supported on this phone. Choose another provider in Settings → AI."
    // Only Settings runs the Nano init, so a stale DOWNLOADING also points there.
    NanoAvailability.DOWNLOADING ->
        "The on-device model is still downloading. Try again in a few minutes, or open Settings → AI."
    NanoAvailability.FAILED, NanoAvailability.UNKNOWN -> "On-device AI isn't ready. Open Settings → AI to check it."
}

/**
 * Formats the chat header provider label. For [AiProvider.Nano] with a non-blank [modelLabel] it
 * is "On-device (<modelLabel>)"; otherwise the provider's own [AiProvider.label].
 */
internal fun chatProviderLabel(provider: AiProvider, modelLabel: String?): String {
    val model = modelLabel?.trim()
    return if (provider == AiProvider.Nano && !model.isNullOrEmpty()) "On-device ($model)" else provider.label
}
