package com.lattice.core.data.tokens

import com.lattice.core.data.model.PersonSummary
import kotlin.test.Test
import kotlin.test.assertEquals

class NamesInTextTest {
    private var id = 0L
    private fun person(name: String, handle: String, archived: Boolean = false) = PersonSummary(++id, name, handle, lastWith = null, archived = archived)
    private val mira = person("Mira Calder", "mira")

    /** Each name found, with the handles it could be. */
    private fun find(text: String, vararg people: PersonSummary = arrayOf(mira)) =
        unlinkedNames(text, people.toList()).map { text.substring(it.start, it.end) to it.people.map { p -> p.handle } }

    @Test fun aNameIsFoundByItsFirstWordOrInFull() {
        assertEquals(listOf("Mira" to listOf("mira")), find("Lunch with Mira."))
        assertEquals(listOf("Mira Calder" to listOf("mira")), find("Lunch with Mira Calder today"))
        listOf("Mira's cat", "\"Mira\" it said", "(Mira)", "Mira, Jo", "Mira").forEach { assertEquals(listOf("Mira" to listOf("mira")), find(it), it) }
    }

    @Test fun partOfAnotherWordIsNoName() {
        listOf("Miranda called", "mira called", "Mira-Lee called", "see Mira.com", "x@Mira.com", "/Mira/", "Mira_x", "#Mira")
            .forEach { assertEquals(emptyList(), find(it), it) }
    }

    @Test fun someoneLinkedIsNotOfferedAgain() {
        assertEquals(emptyList(), find("Lunch with @mira. Mira was late."))
        assertEquals(emptyList(), find("Mira was late. Lunch with @Mira."))
    }

    @Test fun theLongestNameWins() {
        val lee = person("Sam Lee", "samlee")
        val ray = person("Sam Ray", "samray")
        assertEquals(listOf("Sam Ray" to listOf("samray")), find("Saw Sam Ray", lee, ray))
        assertEquals(listOf("Sam" to listOf("samlee", "samray")), find("Saw Sam", lee, ray))
        assertEquals(emptyList(), find("Saw @samlee. Sam was late.", lee, ray))
    }

    @Test fun anotherLastNameIsAnotherPerson() {
        assertEquals(emptyList(), find("Saw Mira Jones"))
        assertEquals(listOf("Mira" to listOf("mira")), find("With Mira I laughed"))
        assertEquals(listOf("Sam" to listOf("sam")), find("Saw Sam Jones", person("Sam", "sam")))
    }

    @Test fun titlesAndArticlesNameNobody() {
        assertEquals(listOf("Lee" to listOf("lee")), find("Called Lee", person("Dr. Lee", "lee")))
        assertEquals(emptyList(), find("The shop was shut", person("The neighbors", "neighbors")))
    }

    @Test fun aNameThatIsAWordIsOfferedOnlyWhereItReadsAsAName() {
        val will = person("Will", "will")
        val may = person("May", "may")
        listOf("Will it rain?", "Tired. Will call.", "Todo:\nWill see").forEach { assertEquals(emptyList(), find(it, will), it) }
        assertEquals(listOf("Will" to listOf("will")), find("Lunch with Will", will))
        listOf("Back in May", "on May 3", "with luck, May 3 works", "since May").forEach { assertEquals(emptyList(), find(it, may), it) }
        assertEquals(listOf("May" to listOf("may")), find("Lunch with May", may))
    }

    @Test fun anArchivedPersonIsNotOffered() {
        assertEquals(emptyList(), find("Lunch with Mira", person("Mira", "mira2", archived = true)))
    }

    @Test fun nothingToFindInNothing() {
        assertEquals(emptyList(), find(""))
        assertEquals(emptyList(), unlinkedNames("Lunch with Mira", emptyList()))
    }
}
