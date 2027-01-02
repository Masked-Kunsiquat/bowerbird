package com.lattice.core.data.tokens

import kotlin.test.Test
import kotlin.test.assertEquals

class NewNamesTest {
    private fun find(vararg texts: String, least: Int = 1, known: Set<String> = emptySet()) = newNames(texts.toList(), least) { it in known }.map { it.name }

    @Test fun aNameWithAClueIsOffered() {
        listOf("Told Tomas about it", "Long talk: I met Tomas", "Tomas and I walked", "Tomas called", "I miss Tomas.", "yes, Tomas said so")
            .forEach { assertEquals(listOf("Tomas"), find(it), it) }
        assertEquals(listOf("Tomas"), find("Coffee with Tomas", "Dinner at Tomas's place"))
    }

    @Test fun wholeNamesStayWhole() {
        assertEquals(listOf("Sam Lee"), find("I met Sam Lee"))
        assertEquals(listOf("Aunt Carol"), find("Aunt Carol was here"))
        assertEquals(listOf("Mr. Alvarez"), find("Saw Mr. Alvarez today"))
        assertEquals(listOf("O'Neil"), find("I told O'Neil"))
        assertEquals(listOf("Jean-Luc"), find("I told Jean-Luc"))
        assertEquals(listOf("Zoë"), find("I told Zoë"))
    }

    @Test fun whatIsNoPersonStaysOut() {
        listOf("Flew to Leeds", "Work in Chicago", "Zoom was down", "Plans for Thanksgiving", "I told Friday", "Practiced Spanish", "I HATE THIS")
            .plus(listOf("I've had it", "I told HR"))
            .forEach { assertEquals(emptyList(), find(it), it) }
        // "Good" is a word here, however it is written once.
        assertEquals(emptyList(), find("good day", "a good run", "told Good"))
    }

    @Test fun familyNeedsNoCapitalButMustBeMine() {
        assertEquals(listOf("Mom"), find("my mom called", "Mom again"))
        listOf("her mom called", "Anna's dad", "the dad").forEach { assertEquals(emptyList(), find(it).filter { n -> n != "Anna" }, it) }
    }

    @Test fun aNameIsCountedOncePerTextAndNeedsEnough() {
        val texts = arrayOf("Told Tomas. Tomas said no.", "Tomas called", "Elsie called")
        assertEquals(listOf("Tomas"), find(*texts, least = 2))
        assertEquals(emptyList(), find(*texts, least = 3))
        assertEquals(listOf(NewNamePlace(0, 5, 10), NewNamePlace(1, 0, 5)), newNames(texts.toList(), 2) { false }.single().places)
    }

    @Test fun linkedKnownAndIgnoredNamesAreNotOffered() {
        assertEquals(emptyList(), find("@Tomas called", "I told @Tomas"))
        assertEquals(emptyList(), find("Tomas called", known = setOf("tomas")))
        assertEquals(emptyList(), find("See www.Tomas.com", "told Tomas@mail.com"))
    }

    @Test fun oddTextsNeverFail() {
        listOf("", "A", "I", "'", "I and ", "Mr. ", "Mr.", "-", "X-", "O'", "Told", " and I ", "🙂 Told 🙂", "Sam-", "İ İstanbul")
            .forEach { assertEquals(emptyList(), find(it), it) }
    }

    @Test fun whatCouldNotBeLinkedIsNotOffered() {
        listOf("“Tomas called”", "—Tomas called", "d'Artagnan called", "I told Tomas-san", "I told Tomas_")
            .forEach { assertEquals(emptyList(), find(it), it) }
        assertEquals(listOf("Tomas"), find("\"Tomas called\""))
    }

    @Test fun somebodyElsesMomIsNotOffered() {
        listOf("Her Mom called", "Anna's mom called", "I visited her Aunt Carol")
            .forEach { assertEquals(emptyList(), find(it, "I saw her"), it) }
        assertEquals(listOf("Smith"), find("Mom Smith called"))
        assertEquals(listOf("Mom"), find("Told Mom about it"))
        assertEquals(listOf("Grandma Rose"), find("I visited Grandma Rose"))
        assertEquals(listOf("Grandma"), find("I visited Grandma"))
        assertEquals(listOf("Grandma"), find("Called Grandma. She was tired."))
        assertEquals(listOf("Grandma", "Tomas"), find("Called Grandma. Tomas called"))
        assertEquals(listOf("Tomas"), find("I told her Tomas called"))
    }
}
