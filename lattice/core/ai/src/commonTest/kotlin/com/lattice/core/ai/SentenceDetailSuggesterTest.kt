package com.lattice.core.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import shared.nano.OnDeviceAiException
import shared.nano.OnDeviceAiException.Reason

class SentenceDetailSuggesterTest {
    private class FakeChooser(
        var available: Boolean = true,
        val reversed: Map<String, Float>? = null,
        val answer: (String) -> Map<String, Float>,
    ) : HeadingChooser {
        val asked = mutableListOf<String>()
        var options = emptyList<String>()
        override suspend fun isAvailable() = available
        override suspend fun choose(text: String, question: String, options: List<HeadingOption>): Map<String, Float> {
            val labels = options.map { it.label }
            if (labels.first() == "none") return reversed ?: answer(text)
            asked += text
            this.options = labels
            return answer(text)
        }
    }

    private val prompt = object : DetailSuggester {
        var calls = 0
        override suspend fun suggest(request: SuggestionRequest): List<RawSuggestion> {
            calls++
            return listOf(RawSuggestion(0, "from the prompt", "Notes"))
        }
    }

    private fun request(vararg sentences: String, categories: List<String> = listOf("Notes", "Likes", "Dislikes", GIFT_IDEA)) = SuggestionRequest(
        sentences.toList(),
        "Sam",
        categories,
        builtin = mapOf("notes" to "Notes", "likes" to "Likes", "dislikes" to "Dislikes").filterValues { it in categories },
    )

    private suspend fun landsIn(answer: String, request: SuggestionRequest) =
        SentenceDetailSuggester(FakeChooser { mapOf(answer to 0.9f, "none" to 0.1f) }, prompt).suggest(request).single().category

    @Test fun suggestsTheSentencesWithAHeadingTheSurestFirst() = runTest {
        val answers = mapOf(
            "Sam: Lunch with Sam." to mapOf("none" to 0.8f, "Likes" to 0.2f),
            "Sam: She loves figs." to mapOf("Likes" to 0.7f, "none" to 0.3f),
            "Sam: She can't stand rain." to mapOf("Dislikes" to 0.9f, "none" to 0.1f),
        )
        val chooser = FakeChooser { answers.getValue(it) }
        val out = SentenceDetailSuggester(chooser, prompt).suggest(request("Lunch with Sam.", "She loves figs.", "She can't stand rain."))
        assertEquals(listOf(RawSuggestion(2, null, "Dislikes"), RawSuggestion(1, null, "Likes")), out)
        assertEquals(0, prompt.calls)
    }

    @Test fun asksOnlyAboutThePersonsSentencesAsTheEntryShowsThem() = runTest {
        val chooser = FakeChooser { mapOf("none" to 1f) }
        val request = request("@sam came.", "@jo left.").copy(readable = listOf("Sam came.", "Jo left."), about = setOf(0))
        assertEquals(emptyList(), SentenceDetailSuggester(chooser, prompt).suggest(request))
        assertEquals(listOf("Sam: Sam came."), chooser.asked)
    }

    @Test fun aGuessIsNotShown() = runTest {
        val chooser = FakeChooser { mapOf("Likes" to 0.55f, "none" to 0.1f) }
        assertEquals(emptyList(), SentenceDetailSuggester(chooser, prompt).suggest(request("Sam came.")))
    }

    @Test fun anAnswerThatFollowsTheOrderOfTheOptionsIsNotShown() = runTest {
        val sure = mapOf("Work" to 0.8f, "none" to 0.1f)
        val request = request("Sam came.")
        assertEquals(emptyList(), SentenceDetailSuggester(FakeChooser(reversed = mapOf("Likes" to 0.7f, "Work" to 0.2f)) { sure }, prompt).suggest(request))
        assertEquals(1, SentenceDetailSuggester(FakeChooser(reversed = mapOf("Work" to 0.5f, "none" to 0.4f)) { sure }, prompt).suggest(request).size)
    }

    @Test fun anAnswerLandsUnderTheHeadingOfThatNameOrElseNotes() = runTest {
        val own = request("x", categories = listOf("Notes", "Likes", "Dislikes", "work", GIFT_IDEA))
        assertEquals("work", landsIn("Work", own))
        assertEquals("Notes", landsIn("Family", own))
        assertEquals(GIFT_IDEA, landsIn(GIFT_IDEA, own))
        // Renamed headings are found by their key, and hidden ones leave the choice to the person.
        val renamed = request("x").copy(categories = listOf("Loves", GIFT_IDEA), builtin = mapOf("likes" to "Loves"))
        assertEquals("Loves", landsIn("Likes", renamed))
        assertEquals("", landsIn("Family", renamed))
    }

    @Test fun offersOwnHeadingsOnceAndNoneLast() = runTest {
        val chooser = FakeChooser { mapOf("none" to 1f) }
        val categories = listOf("Facts", "Likes", "Dislikes", "Pets", "health", "None", GIFT_IDEA)
        SentenceDetailSuggester(chooser, prompt).suggest(
            request("x").copy(categories = categories, builtin = mapOf("notes" to "Facts", "likes" to "Likes", "dislikes" to "Dislikes")),
        )
        assertEquals(listOf("Likes", "Dislikes", "Family", "Work", "Health", "Plans", GIFT_IDEA, "Pets", "none"), chooser.options)
    }

    @Test fun thePromptAnswersWhenThePhoneCannotChooseOrFailsTo() = runTest {
        val cannot = FakeChooser(available = false) { error("not asked") }
        assertEquals("from the prompt", SentenceDetailSuggester(cannot, prompt).suggest(request("x")).single().text)
        assertTrue(cannot.asked.isEmpty())
        val fails = FakeChooser { throw OnDeviceAiException(Reason.FAILED) }
        assertEquals("from the prompt", SentenceDetailSuggester(fails, prompt).suggest(request("x")).single().text)
    }

    @Test fun aBusyModelIsNotAskedAnotherWay() = runTest {
        val busy = FakeChooser { throw OnDeviceAiException(Reason.BUSY) }
        assertFailsWith<OnDeviceAiException> { SentenceDetailSuggester(busy, prompt).suggest(request("x")) }
        assertEquals(0, prompt.calls)
    }
}
