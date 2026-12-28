package com.lattice.core.ai

import kotlin.test.Test
import kotlin.test.assertEquals

class SentencesAboutTest {
    private fun about(text: String, vararg people: String) = sentencesAbout(text, people.toList()).map { it.toList() }

    @Test fun theOnlyPersonGetsEverySentenceThatNamesNobody() {
        assertEquals(listOf(listOf(0, 1, 2)), about("Long day. Lunch with Sam. She has a new job.", "Sam"))
    }

    @Test fun aNamedSentenceIsAboutThoseItNames() {
        assertEquals(listOf(listOf(0, 2), listOf(1, 2)), about("Sam has a cat. Jo's boss left. Sam and Jo get on.", "Sam", "Jo"))
    }

    @Test fun sheIsThePersonNamedJustBefore() {
        assertEquals(listOf(listOf(0, 1), listOf(2, 3)), about("Lunch with Sam. She has a new job. Then Jo called. He's moving.", "Sam", "Jo"))
    }

    @Test fun aSentenceIsNobodysWhenItIsUnclearWho() {
        // Before any name, after a sentence with two names, and in a new paragraph.
        assertEquals(listOf(listOf(1), listOf(1)), about("She is tired. Saw Sam and Jo. She has a new job.", "Sam", "Jo"))
        assertEquals(listOf(listOf(0, 1), emptyList()), about("Lunch with Sam.\nShe has a new job.\n\nShe called.", "Sam", "Jo"))
    }

    @Test fun whatTheWriterSaysOfThemselvesIsNobodys() {
        val text = "Lunch with Sam. I'm allergic to his cat. We skipped dessert. My knee hurts. I heard she's moving. I love Sam's place. " +
            "Yesterday I learned I am allergic to cats."
        assertEquals(listOf(listOf(0, 4, 5)), about(text, "Sam"))
        assertEquals(listOf(listOf(0, 4, 5), emptyList()), about(text, "Sam", "Jo"))
        assertEquals(listOf(listOf(0)), about("Sam loves my cooking.", "Sam"))
    }

    @Test fun aNameIsAWholeWordSpelledAsItIs() {
        assertEquals(listOf(emptyList(), listOf(0)), about("Joanna will sing.", "Will", "Joanna"))
        assertEquals(listOf(emptyList(), listOf(0)), about("Samuel met Jo.", "Sam", "Jo"))
    }

    @Test fun theFirstWordOfANameIsEnoughUnlessItNamesNobody() {
        assertEquals(listOf(listOf(0), emptyList()), about("Mary is ill.", "Mary Ann", "Jo"))
        assertEquals(listOf(emptyList(), listOf(1)), about("The shop was shut. Jo laughed.", "The neighbors", "Jo"))
    }

    @Test fun aFullNameIsOnlyThatPerson() {
        assertEquals(listOf(listOf(0, 1), listOf(1)), about("Sam Lee is ill. Sam called.", "Sam Lee", "Sam Ray"))
    }

    @Test fun aNameWithAPeriodDoesNotMoveTheNumbers() {
        val shown = { sentence: String -> sentence.replace("@lee", "Dr. Lee") }
        assertEquals(listOf(setOf(0), setOf(1)), sentencesAbout("Saw @lee. Jo left.", listOf("Dr. Lee", "Jo"), shown))
    }

    @Test fun aNameWrittenOutWithAPeriodStillNamesThem() {
        val text = "Dr. Lee loves tea. Jo loves coffee."
        assertEquals(listOf("Dr.", "Lee loves tea.", "Jo loves coffee."), splitSentences(text))
        assertEquals(listOf(listOf(1), listOf(2)), about(text, "Dr. Lee", "Jo"))
    }

    @Test fun theNumbersAreThoseOfSplitSentences() {
        val text = "One.\r\n\r\nSam came!  Late.\n"
        assertEquals(listOf("One.", "Sam came!", "Late."), splitSentences(text))
        assertEquals(listOf(listOf(1, 2), emptyList()), about(text, "Sam", "Jo"))
    }
}
