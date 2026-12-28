package com.lattice.core.ai

import shared.nano.OnDeviceAiException
import shared.nano.OnDeviceAiException.Reason

/**
 * Finds details by asking [chooser], for each sentence about the person, which heading it belongs under, "no lasting
 * fact" being one of the answers (#154). The model writes nothing: a suggestion is the sentence itself. A phone that
 * can't answer such questions, or fails to, uses [fallback].
 *
 * Each question is asked twice, the second time with its options in reverse: some answers follow the order, and the
 * mean of the two leaves those below [MIN_CHANCE]. The surest come first; the caller takes the first few.
 */
class SentenceDetailSuggester(private val chooser: HeadingChooser, private val fallback: DetailSuggester) : DetailSuggester {
    override suspend fun suggest(request: SuggestionRequest): List<RawSuggestion> {
        if (!chooser.isAvailable()) return fallback.suggest(request)
        return try {
            chosen(request)
        } catch (e: OnDeviceAiException) {
            if (e.reason in TRY_LATER) throw e
            fallback.suggest(request)
        }
    }

    private suspend fun chosen(request: SuggestionRequest): List<RawSuggestion> {
        val options = HeadingQuestion.options(request)
        return request.about.sorted().mapNotNull { index ->
            val sentence = request.readable.getOrNull(index) ?: return@mapNotNull null
            val text = "${request.personName}: $sentence"
            val asked = chooser.choose(text, HeadingQuestion.TEXT, options)
            val reversed = chooser.choose(text, HeadingQuestion.TEXT, options.asReversed())
            val (label, chance) = options.map { it.label to ((asked[it.label] ?: 0f) + (reversed[it.label] ?: 0f)) / 2 }.maxBy { it.second }
            if (label == HeadingQuestion.NONE || chance < MIN_CHANCE) return@mapNotNull null
            chance to RawSuggestion(index, null, HeadingQuestion.category(label, request))
        }.sortedByDescending { it.first }.map { it.second }
    }

    private companion object {
        /** Chosen on the practice half of `tools/nano/lattice-sentences`, then checked once on the other half (2026-12-28). */
        const val MIN_CHANCE = 0.6f

        /** The other way asks the same model, so it would fail the same way. */
        val TRY_LATER = setOf(Reason.BUSY, Reason.BACKGROUND_BLOCKED, Reason.QUOTA_EXCEEDED)
    }
}
