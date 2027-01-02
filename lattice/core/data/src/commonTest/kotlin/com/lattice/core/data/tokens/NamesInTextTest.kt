package com.lattice.core.data.tokens

import com.lattice.core.data.model.Nickname
import com.lattice.core.data.model.PersonSummary
import kotlin.test.Test
import kotlin.test.assertEquals

class NamesInTextTest {
    private var id = 0L
    private fun person(name: String, handle: String, archived: Boolean = false) = PersonSummary(++id, name, handle, lastWith = null, archived = archived)
    private val mira = person("Mira Calder", "mira")

    /** Each name found, with the handles it could be. */
    private fun find(text: String, vararg people: PersonSummary = arrayOf(mira)) =
        NameFinder(people.toList()).unlinked(text).toList().map { text.substring(it.start, it.end) to it.people.map { p -> p.handle } }

    @Test fun aNameIsFoundByItsFirstWordOrInFull() {
        assertEquals(listOf("Mira" to listOf("mira")), find("Lunch with Mira."))
        assertEquals(listOf("Mira Calder" to listOf("mira")), find("Lunch with Mira Calder today"))
        listOf("Mira's cat", "\"Mira\" it said", "(Mira)", "Mira, Jo", "Mira").forEach { assertEquals(listOf("Mira" to listOf("mira")), find(it), it) }
    }

    @Test fun partOfAnotherWordIsNoName() {
        listOf("Miranda called", "mira called", "Mira-Lee called", "see Mira.com", "x@Mira.com", "/Mira/", "Mira_x", "#Mira", "O'Mira called")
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
        assertEquals(emptyList(), find("Lunch with Mira", *emptyArray()))
    }

    @Test fun aContractionOrAnAccentIsNotTheName() {
        assertEquals(emptyList(), find("Don't forget the milk. Don’t!", person("Don Smith", "don")))
        assertEquals(emptyList(), find("Lunch with Noe\u0308l", person("Noe", "noe")))
        assertEquals(listOf("Don" to listOf("don2")), find("Don's milk", person("Don Smith", "don2")))
    }

    @Test fun littleWordsAreNotOfferedAtTheStart() {
        assertEquals(emptyList(), find("He went home. So tired.", person("He Lin", "helin"), person("So Jin", "sojin")))
        assertEquals(emptyList(), find("Miss you already.", person("Miss Parker", "parker")))
        assertEquals(emptyList(), find("- Will call", person("Will", "will")))
        assertEquals(listOf("Will" to listOf("will2")), find("Will's birthday is near", person("Will", "will2")))
        assertEquals(emptyList(), find("Arriving 15 June.", person("June Kim", "june")))
        val january = person("January Jones", "january")
        assertEquals(emptyList(), find("Back in January.", january))
        assertEquals(listOf("January" to listOf("january")), find("Lunch with January.", january))
    }

    @Test fun aCapitalAfterTheNameIsNotAlwaysALastName() {
        val ben = person("Ben", "ben")
        assertEquals(listOf("Mira" to listOf("mira")), find("Lunch with Mira Friday."))
        assertEquals(listOf("Mira" to listOf("mira"), "Ben" to listOf("ben")), find("Told Mira Ben called.", mira, ben))
        assertEquals(emptyList(), find("Saw Sam Donald.", person("Sam McDonald", "sam")))
    }

    @Test fun aTitleMayBeLeftOut() {
        assertEquals(listOf("Mira Calder" to listOf("drmira")), find("Lunch with Mira Calder.", person("Dr. Mira Calder", "drmira")))
    }

    @Test fun anOldHandleIsALinkToo() {
        val renamed = NameFinder(listOf(person("Mira Calder", "mira_c")))
        assertEquals(0, renamed.unlinked("Lunch with @mira. Mira was late.", mapOf("mira" to "Mira Calder")).count())
    }

    @Test fun aHandleThatCannotBeWrittenIsNotOffered() {
        assertEquals(emptyList(), find("Lunch with Mira", person("Mira", "")))
        assertEquals(emptyList(), find("Lunch with Mira", person("Mira", "i\u0307rem")))
    }

    @Test fun aNameNeverCoversAToken() {
        assertEquals(listOf("Sam" to listOf("sam")), find("Saw Sam #1 today", person("Sam #1", "sam")))
    }

    private val nadia = person("Nadia Berg", "nadia")
        .copy(nicknames = listOf(Nickname("Mom", "mom"), Nickname("Aunt Nadi", "aunt_nadi"), Nickname("Will", "will")))

    @Test fun aNicknameIsFoundWithAndWithoutItsCapital() {
        listOf("Mom called", "my mom called", "MOM!", "It's mom", "it’s Mom again", "Mom's garden", "Told Dad and mom", "Our mom", "saw Mom")
            .forEach { assertEquals(listOf("mom" to listOf("nadia")), find(it, nadia).map { f -> f.first.lowercase() to f.second }, it) }
        assertEquals(listOf("aunt nadi" to listOf("nadia")), find("with aunt nadi", nadia))
        assertEquals(listOf("Nadia" to listOf("nadia")), find("nadia, Nadia", nadia))
    }

    @Test fun somebodyElsesMomIsNotMine() {
        listOf("her mom called", "Her Mom", "Anna's mom", "Anna’s Mom", "the boys' mom", "a mom at school")
            .plus(listOf("the mom", "(his mom)", "her  mom", "Anna's \tmom", "moms", "mom-to-be", "momentum"))
            .forEach { assertEquals(emptyList(), find(it, nadia), it) }
    }

    @Test fun aNicknameThatIsAWordNeedsItsCapital() {
        assertEquals(emptyList(), find("I will go", nadia))
        assertEquals(listOf("Will" to listOf("nadia")), find("I saw Will", nadia))
    }

    @Test fun someoneLinkedByANicknameIsNotOfferedAgain() {
        assertEquals(emptyList(), find("@Mom called. Nadia was late.", nadia))
        assertEquals(emptyList(), find("@nadia called. My mom was late.", nadia))
    }

    @Test fun aNicknameSharedWithANameOffersBoth() {
        val other = person("Mom Park", "mompark")
        assertEquals(listOf("Mom" to listOf("nadia", "mompark")), find("Mom called", nadia, other))
    }

    @Test fun theHandleIsSpelledAsTheWordWas() {
        fun handle(text: String) = NameFinder(listOf(nadia)).unlinked(text).first().handleFor(nadia, text)
        assertEquals("mom", handle("my mom"))
        assertEquals("Mom", handle("Mom"))
        assertEquals("Aunt_nadi", handle("Aunt nadi"))
        assertEquals("nadia", handle("Nadia"))
    }

    @Test fun aCapitalAfterANicknameMayBeAnotherOne() {
        val john = person("John Berg", "john").copy(nicknames = listOf(Nickname("Dad", "dad")))
        assertEquals(listOf("Mom" to listOf("nadia"), "Dad" to listOf("john")), find("Told Mom Dad called", nadia, john))
        assertEquals(emptyList(), find("Saw Will Smith", nadia))
    }

    @Test fun aNameInsideSomebodyElsesNicknameIsStillFound() {
        val patel = person("Nadi Patel", "nadi")
        assertEquals(listOf("Nadi" to listOf("nadi")), find("saw her Aunt Nadi", nadia, patel))
    }

    @Test fun aWordInCapitalsIsTheWord() {
        listOf("I WILL GO", "WILL IT RAIN?").forEach { assertEquals(emptyList(), find(it, nadia), it) }
    }

    @Test fun aForeignCapitalIsFoundToo() {
        val irem = person("Nadia Berg", "nadia").copy(nicknames = listOf(Nickname("İrem", "irem")))
        for (text in listOf("İrem called", "my irem")) {
            assertEquals("irem", NameFinder(listOf(irem)).unlinked(text).first().handleFor(irem, text), text)
        }
    }

    @Test fun aNicknameOfSeveralWordsMayFollowAnother() {
        val john = person("John Berg", "john").copy(nicknames = listOf(Nickname("Mom", "mom")))
        val aunt = person("Nadia Park", "nadia").copy(nicknames = listOf(Nickname("Aunt Nadi", "aunt_nadi")))
        assertEquals(listOf("Mom" to listOf("john"), "Aunt Nadi" to listOf("nadia")), find("Told Mom Aunt Nadi called", john, aunt))
    }

    @Test fun oneLetterNeedsItsCapital() {
        val j = person("Nadia Berg", "nadia").copy(nicknames = listOf(Nickname("J", "j"), Nickname("A", "a"), Nickname("I", "i")))
        assertEquals(listOf("J" to listOf("nadia")), find("J called", j))
        listOf("plan j", "a dog", "A dog", "and I went").forEach { assertEquals(emptyList(), find(it, j), it) }
    }

    @Test fun aLinkNeverCostsTheNextToken() {
        val sam = person("Sam Lee", "sam").copy(nicknames = listOf(Nickname("Mom'", "mom")))
        val text = "Saw Mom'#coffee(2)"
        assertEquals(null, NameFinder(listOf(sam)).unlinked(text).first().linkedIn(text, sam))
    }
}
