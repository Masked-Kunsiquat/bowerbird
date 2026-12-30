package com.closet.features.chat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Unit tests for [ChatRouterPatterns] — the regex constants and pure-logic matcher/parser
 * functions that back [ChatRouter]'s routing decisions.
 *
 * The full-flavor [ChatRouter] constructor calls `LanguageIdentification.getClient()` (GMS),
 * so routing logic lives in [ChatRouterPatterns] and is tested here without instantiating
 * [ChatRouter].
 */
class ChatRouterPatternTest {

    // ── ITEM_NAME_PATTERN ─────────────────────────────────────────────────────

    @Test
    fun `ITEM_NAME_PATTERN captures item name from full how-many-times-worn query`() {
        val match = ChatRouterPatterns.ITEM_NAME_PATTERN.find("how many times have i worn my grey blazer")
        assertNotNull(match)
        assertEquals("grey blazer", match!!.groupValues[1].trim())
    }

    @Test
    fun `ITEM_NAME_PATTERN captures item name without optional have-i phrase`() {
        val match = ChatRouterPatterns.ITEM_NAME_PATTERN.find("how many times worn my black jeans?")
        assertNotNull(match)
        // (.+?)(?:\?|$) stops capture before the trailing '?'
        assertEquals("black jeans", match!!.groupValues[1].trim())
    }

    @Test
    fun `ITEM_NAME_PATTERN captures item preceded by the article`() {
        val match = ChatRouterPatterns.ITEM_NAME_PATTERN.find("worn the white shirt")
        assertNotNull(match)
        assertEquals("white shirt", match!!.groupValues[1].trim())
    }

    @Test
    fun `ITEM_NAME_PATTERN captures item name from wear-count-for query`() {
        val match = ChatRouterPatterns.ITEM_NAME_PATTERN.find("wear count for the white shirt")
        assertNotNull(match)
        assertEquals("white shirt", match!!.groupValues[1].trim())
    }

    @Test
    fun `ITEM_NAME_PATTERN captures item name from present-tense wear query`() {
        val match = ChatRouterPatterns.ITEM_NAME_PATTERN.find("how many times did i wear my blazer")
        assertNotNull(match)
        assertEquals("blazer", match!!.groupValues[1].trim())
    }

    @Test
    fun `ITEM_NAME_PATTERN does not match query with no item name`() {
        val match = ChatRouterPatterns.ITEM_NAME_PATTERN.find("how many items do i own")
        assertNull(match)
    }

    // ── DAYS_PATTERN ──────────────────────────────────────────────────────────

    @Test
    fun `DAYS_PATTERN extracts 30 days`() {
        assertEquals(30, ChatRouterPatterns.parseDays("what haven't i worn in 30 days"))
    }

    @Test
    fun `DAYS_PATTERN converts 2 weeks to 14 days`() {
        assertEquals(14, ChatRouterPatterns.parseDays("what haven't i worn in 2 weeks"))
    }

    @Test
    fun `DAYS_PATTERN converts 1 week to 7 days`() {
        assertEquals(7, ChatRouterPatterns.parseDays("haven't worn in 1 week"))
    }

    @Test
    fun `DAYS_PATTERN returns null for lately and falls back to DEFAULT_UNWORN_DAYS`() {
        assertNull(ChatRouterPatterns.parseDays("what haven't i worn lately"))
    }

    @Test
    fun `DAYS_PATTERN does not match weekdays compound since word boundary prevents false positive`() {
        assertNull(ChatRouterPatterns.parseDays("what haven't i worn in 5 weekdays"))
    }

    @Test
    fun `parseDays reads words and months and a unit alone`() {
        for ((text, days) in listOf("in a month" to 30, "in three weeks" to 21, "in the last week" to 7, "in a fortnight" to 14, "for a year" to 365)) {
            assertEquals(days, ChatRouterPatterns.parseDays("what haven't i worn $text"), text)
        }
        assertNull(ChatRouterPatterns.parseDays("what haven't i worn these days"))
        assertFalse(ChatRouterPatterns.mentionsUncountablePeriod("what haven't i worn these days"))
        assertFalse(ChatRouterPatterns.mentionsUncountablePeriod("what haven't i worn lately"))
    }

    @Test
    fun `a period that can't be read as a whole is no other period`() {
        for (text in listOf(
            "in a year and two months", "in a year and a half", "in the last couple of weeks", "in a few days", "for months",
            "in 99999999 days", "in 99999999999 days", "in 2147483648 months", "in 5 weekdays", "in five weekends", "in 48 hours", "since march", "this winter",
        )) {
            assertNull(ChatRouterPatterns.parseDays("what haven't i worn $text"), text)
            assertTrue(ChatRouterPatterns.mentionsUncountablePeriod("what haven't i worn $text"), text)
        }
    }

    // ── matchItemName ─────────────────────────────────────────────────────────

    @Test
    fun `matchItemName reads the name and drops what follows it`() {
        for ((text, name) in listOf(
            "how many times have i worn my grey blazer?" to "grey blazer",
            "how many times have i worn that olive jacket so far lol" to "olive jacket",
            "total wears of my white sneakers" to "white sneakers",
            "how many wears does my green parka have?" to "green parka",
            "count how many times i've put on my wool coat" to "wool coat",
            "how many times have i worn my laundry day tee?" to "laundry day tee",
        )) {
            assertEquals(name, ChatRouterPatterns.matchItemName(text), text)
        }
    }

    @Test
    fun `matchItemName takes no pronoun for a name`() {
        for (word in listOf("it", "this", "them", "that one", "these", "everything")) {
            assertNull(ChatRouterPatterns.matchItemName("how many times have i worn $word?"), word)
        }
    }

    @Test
    fun `matchesNotWornSince takes the subject before or after worn`() {
        for (text in listOf(
            "what haven't i worn lately?",
            "what haven't i worn in 2 weeks",
            "what have i not worn recently",
            "clothes i haven't worn lately",
        )) {
            assertTrue(ChatRouterPatterns.matchesNotWornSince(text), text)
        }
        assertFalse(ChatRouterPatterns.matchesNotWornSince("what have i worn lately"))
    }

    @Test
    fun `asksHowOften leaves out a question that only ends with it`() {
        assertTrue(ChatRouterPatterns.asksHowOften("ok so how many times have i worn it"))
        assertFalse(ChatRouterPatterns.asksHowOften("what do i wear the most, and how many times?"))
    }

    @Test
    fun `asksWhatWasWorn tells worn from not worn`() {
        for (text in listOf("what have i worn lately", "which clothes did i wear this month", "what have i put on recently")) {
            assertTrue(ChatRouterPatterns.asksWhatWasWorn(text), text)
        }
        for (text in listOf(
            "what haven't i worn lately",
            "what havent i worn",
            "clothes i have not worn",
            "never worn clothes",
            "items with zero wears",
            "which things have i yet to wear",
            "what have i been neglecting",
            "unworn recently?",
        )) {
            assertFalse(ChatRouterPatterns.asksWhatWasWorn(text), text)
        }
    }

    // ── Periods and kinds ─────────────────────────────────────────────────────

    @Test
    fun `mentionsPeriod tells a time from a name with one in it`() {
        for (text in listOf("last friday", "this month", "times a week", "in april", "since march", "yesterday", "in 2025", "last summer")) {
            assertTrue(ChatRouterPatterns.mentionsPeriod("how often did i wear jeans $text"), text)
        }
        for (text in listOf("my laundry day tee", "my summer dress", "my march madness shirt", "the most, and how many times")) {
            assertFalse(ChatRouterPatterns.mentionsPeriod("how many times have i worn $text"), text)
        }
    }

    @Test
    fun `asksMostWornOfAKind tells one kind of clothes from all of them`() {
        for (text in listOf(
            "what's my most worn shirt?",
            "what goes with my most worn jeans?",
            "which shoes do i wear most",
            "which blue shirt have i worn the most",
        )) {
            assertTrue(ChatRouterPatterns.asksMostWornOfAKind(text), text)
        }
        for (text in listOf(
            "what's my most worn item?",
            "my most-worn piece of clothing",
            "what do i wear most",
            "which item do i wear most",
            "what's most worn",
        )) {
            assertFalse(ChatRouterPatterns.asksMostWornOfAKind(text), text)
        }
    }

    // ── WORE_ON_INTERROGATIVE_PATTERN ─────────────────────────────────────────

    @Test
    fun `WORE_ON_INTERROGATIVE_PATTERN matches what-did-i-wore-on`() {
        assertTrue(
            ChatRouterPatterns.WORE_ON_INTERROGATIVE_PATTERN
                .containsMatchIn("what did i wore on tuesday"),
        )
    }

    @Test
    fun `WORE_ON_INTERROGATIVE_PATTERN does not match when leading what-to-i gap exceeds 15 chars`() {
        // "what goes with what i wore on tuesday": gap from leading 'what' to 'i' is 16 chars
        // The ^ anchor ensures only the leading 'what' is evaluated — the mid-sentence
        // "what i wore on" is not a valid anchor point.
        assertFalse(
            ChatRouterPatterns.WORE_ON_INTERROGATIVE_PATTERN
                .containsMatchIn("what goes with what i wore on tuesday"),
        )
    }

    // ── Pattern priority: never-worn before not-worn-since ────────────────────

    @Test
    fun `never-worn query satisfies matchesNeverWorn but not matchesNotWornSince`() {
        val q = "what have i never worn"
        // matchesNeverWorn is evaluated first in ChatRouter's `when` block
        assertTrue(ChatRouterPatterns.matchesNeverWorn(q))
        // matchesNotWornSince requires a not-worn keyword AND a day count or recency word
        assertFalse(ChatRouterPatterns.matchesNotWornSince(q))
    }

    @Test
    fun `matchesNeverWorn does not match generic never-wear advice`() {
        // "never wear" with no past-tense form — should not route to routeNeverWorn()
        assertFalse(ChatRouterPatterns.matchesNeverWorn("never wear white after labor day"))
    }
}
