package com.lattice.core.ai

import kotlin.test.Test
import kotlin.test.assertEquals

class GroundingTest {
    private val request = SuggestionRequest(
        sentences = listOf("Sam loves hiking in the Alps.", "We had lunch."),
        personName = "Sam",
        categories = listOf("Likes", GIFT_IDEA),
    )

    private fun about(sentences: List<String>) = SuggestionRequest(sentences, request.personName, request.categories)

    @Test fun dropsInventedWords() {
        assertEquals(emptyList(), ground(request, listOf(RawSuggestion(0, "loves swimming", "Likes")), emptySet()))
    }

    @Test fun dropsBadIndex() {
        val raw = listOf(RawSuggestion(2, "x", "Likes"), RawSuggestion(-1, "x", "Likes"))
        assertEquals(emptyList(), ground(request, raw, emptySet()))
    }

    @Test fun dropsUnknownCategory() {
        assertEquals(emptyList(), ground(request, listOf(RawSuggestion(0, "loves hiking", "Hates")), emptySet()))
    }

    @Test fun nullTextUsesWholeSentence() {
        val out = ground(request, listOf(RawSuggestion(1, null, "likes")), emptySet())
        assertEquals(listOf(GroundedSuggestion(1, "We had lunch.", "Likes")), out)
    }

    @Test fun curlyAndStraightApostrophesMatch() {
        val req = SuggestionRequest(listOf("Sam’s sister loves figs."), "Sam", listOf("Likes"))
        assertEquals(1, ground(req, listOf(RawSuggestion(0, "Sam's sister loves figs", "Likes")), emptySet()).size)
        val straight = SuggestionRequest(listOf("Sam's sister loves figs."), "Sam", listOf("Likes"))
        assertEquals(1, ground(straight, listOf(RawSuggestion(0, "Sam’s sister", "Likes")), emptySet()).size)
    }

    @Test fun quotesAroundWordsDoNotStopGrounding() {
        val req = SuggestionRequest(listOf("Sam said ‘loves hiking’ twice."), "Sam", listOf("Likes"))
        assertEquals(1, ground(req, listOf(RawSuggestion(0, "loves hiking", "Likes")), emptySet()).size)
        val straight = SuggestionRequest(listOf("Sam said 'loves hiking' twice."), "Sam", listOf("Likes"))
        assertEquals(1, ground(straight, listOf(RawSuggestion(0, "loves hiking", "Likes")), emptySet()).size)
    }

    @Test fun duplicatesCompareApostrophesNormalized() {
        val req = SuggestionRequest(listOf("Sam’s sister loves figs."), "Sam", listOf("Likes"))
        // Already saved with a straight apostrophe: the curly spelling is the same detail.
        assertEquals(0, ground(req, listOf(RawSuggestion(0, "Sam’s sister", "Likes")), setOf("sam's sister loves figs.")).size)
        // Two spellings from the model make one card, keeping the first spelling as shown.
        val both = ground(req, listOf(RawSuggestion(0, "Sam’s sister", "Likes"), RawSuggestion(0, "Sam's sister", "Likes")), emptySet())
        assertEquals(listOf("Sam’s sister loves figs."), both.map { it.text })
    }

    @Test fun returnsTheRequestsCategorySpelling() {
        val out = ground(request, listOf(RawSuggestion(0, "hiking", "GIFT IDEA")), emptySet())
        assertEquals(listOf(GroundedSuggestion(0, "Sam loves hiking in the Alps.", GIFT_IDEA)), out)
    }

    @Test fun aShortenedTextShowsTheWholeSentence() {
        // "likes coffee" is in the sentence word for word, and says the opposite (#23).
        val tea = about(listOf("Sam likes tea but dislikes coffee."))
        val out = ground(tea, listOf(RawSuggestion(0, "likes coffee", "Likes")), emptySet())
        assertEquals(listOf(GroundedSuggestion(0, "Sam likes tea but dislikes coffee.", "Likes")), out)
    }

    @Test fun anEmptyCategoryIsLeftToThePerson() {
        assertEquals("", ground(request, listOf(RawSuggestion(0, null, "")), emptySet()).single().category)
    }

    @Test fun theSentenceIsShownAndComparedAsTheEntryShowsIt() {
        val raw = SuggestionRequest(
            listOf("@sam loves #coffee.", "@sam plays chess."),
            "Sam",
            listOf("Likes"),
            readable = listOf("Sam loves coffee.", "Sam plays chess."),
        )
        val out = ground(raw, listOf(RawSuggestion(0, "@sam loves", "Likes"), RawSuggestion(1, null, "Likes")), setOf("sam plays chess."))
        assertEquals(listOf("Sam loves coffee."), out.map { it.text })
    }

    @Test fun dropsExistingAndDuplicates() {
        val raw = listOf(
            RawSuggestion(0, "loves hiking", "Likes"),
            RawSuggestion(0, "Loves hiking ", "Likes"),
            RawSuggestion(1, null, "Likes"),
        )
        val out = ground(request, raw, setOf("we had lunch."))
        assertEquals(listOf("Sam loves hiking in the Alps."), out.map { it.text })
    }

    @Test fun dropsBlankText() {
        assertEquals(emptyList(), ground(request, listOf(RawSuggestion(0, "  ", "Likes")), emptySet()))
    }

    @Test fun keepsTheFirstThreeInTheEntrysOrder() {
        val four = about(listOf("One.", "Two.", "Three.", "Four."))
        val raw = listOf(3, 0, 2, 1).map { RawSuggestion(it, null, "Likes") }
        assertEquals(listOf(0, 2, 3), ground(four, raw, emptySet()).map { it.sentenceIndex })
        assertEquals(listOf(0, 3), ground(four, raw, emptySet(), max = 2).map { it.sentenceIndex })
    }

    /** The gem emoji, U+1F48E: no word tokens at all. */
    private val gem = "💎"

    @Test fun dropsAWordlessTextThatIsNotInTheSentence() {
        val tea = about(listOf("Sam likes tea."))
        assertEquals(emptyList(), ground(tea, listOf(RawSuggestion(0, gem, "Likes")), emptySet()))
        assertEquals(emptyList(), ground(tea, listOf(RawSuggestion(0, " - ", "Likes")), emptySet()))
    }

    @Test fun keepsAWordlessTextThatOccursInTheSentence() {
        val rings = about(listOf("Sam loves $gem rings."))
        val out = ground(rings, listOf(RawSuggestion(0, gem, "Likes")), emptySet())
        assertEquals(listOf(GroundedSuggestion(0, "Sam loves $gem rings.", "Likes")), out)
    }
}
