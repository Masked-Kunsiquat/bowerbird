package com.lattice.core.data.reminders

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class DatesInTextTest {
    private val written = LocalDate(2026, 12, 4)

    private fun find(
        sentence: String,
        person: String = "Mira",
        others: List<String> = emptyList(),
        written: LocalDate = this.written,
        today: LocalDate = written,
    ) = datesIn(sentence, person, others, written, today)

    private fun yearly(label: String, month: Int, day: Int, year: Int? = null) = listOf(FoundDate(label, month, day, year, true))
    private fun once(label: String, year: Int, month: Int, day: Int) = listOf(FoundDate(label, month, day, year, false))

    @Test fun aBirthdayRepeatsEveryYearHoweverItIsWritten() {
        listOf(
            "Mira's birthday is March 3rd.",
            "Mira’s birthday is on 3 March",
            "Her birthday is the 3rd of March!",
            "mira's bday is march 3rd",
            "March 3 is Mira's birthday",
            "Mira's 30th birthday is Mar 3",
            "Mira's birthday is 2027-03-03.",
            "Mira was born on March 3.",
        ).forEach { assertEquals(yearly("Birthday", 3, 3), find(it), it) }
    }

    @Test fun onlyAYearOfBirthIsKept() {
        assertEquals(yearly("Birthday", 3, 3, 1990), find("Mira was born on March 3, 1990."))
        assertEquals(yearly("Birthday", 3, 3), find("Mira's birthday is March 3, 2027."))
    }

    @Test fun anAnniversaryRepeatsToo() {
        assertEquals(yearly("Anniversary", 6, 20), find("Our anniversary with Mira is June 20."))
        assertEquals(yearly("Parents' anniversary", 6, 20), find("Mira's parents' anniversary is June 20."))
    }

    @Test fun someoneElsesBirthdayIsCalledThat() {
        assertEquals(yearly("Son's birthday", 3, 3), find("Mira's son's birthday is March 3rd."))
        assertEquals(yearly("Leo's birthday", 3, 3), find("Mira's son Leo's birthday is March 3rd."))
        assertEquals(yearly("Son's birthday", 12, 1), find("Her son was born on December 1."))
    }

    @Test fun anotherPersonsBirthdayIsNotOfferedForThisOne() {
        val sentence = "Told Sam that Mira's birthday is March 3rd."
        assertEquals(emptyList(), find(sentence, person = "Sam", others = listOf("Mira")))
        assertEquals(yearly("Birthday", 3, 3), find(sentence, person = "Mira", others = listOf("Sam")))
        assertEquals(emptyList(), find("Sam knows Mira was born on March 3rd.", person = "Sam", others = listOf("Mira")))
    }

    @Test fun theWritersBirthdayIsNobodysBirthday() {
        assertEquals(once("Coming over for my birthday", 2027, 3, 3), find("Mira is coming over for my birthday on March 3rd."))
    }

    @Test fun aBirthdayPartyHappensOnce() {
        assertEquals(once("Birthday party", 2027, 3, 8), find("Mira's birthday party is on March 8th."))
        assertEquals(
            yearly("Birthday", 3, 3) + once("Party", 2027, 3, 8),
            find("Mira's birthday is March 3rd, party on March 8th."),
        )
    }

    @Test fun aOneTimeDateGetsTheNextSuchDay() {
        assertEquals(once("Starts the new job", 2026, 12, 12), find("Mira starts the new job on the 12th."))
        assertEquals(once("Starts the new job", 2027, 1, 2), find("Mira starts the new job on the 2nd."))
        assertEquals(once("Graduation", 2027, 6, 5), find("Mira's graduation is on June 5."))
        assertEquals(once("Flies to Lisbon", 2027, 3, 3), find("On March 3rd Mira flies to Lisbon."))
        assertEquals(once("Moving", 2027, 2, 1), find("She's moving on February 1."))
        assertEquals(once("Dinner with Mira", 2026, 12, 9), find("Dinner with Mira on Dec 9 at seven."))
        assertEquals(once("Wedding", 2028, 5, 6), find("Mira's wedding is May 6, 2028."))
    }

    @Test fun aDayTheMonthLacksGoesToTheNextMonthThatHasIt() {
        assertEquals(once("Leaves", 2027, 3, 30), find("Mira leaves on the 30th.", written = LocalDate(2027, 2, 3)))
    }

    @Test fun aDateThatHasGoneIsNotOffered() {
        assertEquals(emptyList(), find("We went hiking with Mira on December 2."))
        assertEquals(emptyList(), find("Mira went to the doctor on the 2nd."))
        assertEquals(emptyList(), find("Mira's wedding was on May 6, 2025."))
        // Ahead when it was written, gone by the time the entry is opened.
        assertEquals(emptyList(), find("Mira starts the new job on the 12th.", today = LocalDate(2026, 12, 13)))
        // A birthday comes back.
        assertEquals(yearly("Birthday", 12, 5), find("Mira's birthday is December 5.", today = LocalDate(2027, 2, 1)))
    }

    @Test fun whatIsNoExactDateIsSkipped() {
        listOf(
            "Mira visits next week.",
            "Mira moves in spring.",
            "Mira moves in March 2027.",
            "Mira visits on 3/4.",
            "Mira lives on the 12th floor.",
            "Mira may 3 times a week go running.",
            "We will march 3 miles with Mira.",
            "Mira's birthday is February 30.",
            "Mira's birthday is soon.",
            "March 3rd!",
            "",
        ).forEach { assertEquals(emptyList(), find(it), it) }
    }

    @Test fun aPossessiveDoesNotMakeAPastDayAhead() {
        listOf(
            "Mira's surgery was on the 2nd.",
            "Mira's wedding was on July 5.",
            "Mira came by on the 2nd.",
            "Mira's birthday was on the 2nd.",
            "Mira was born on the 2nd.",
        )
            .forEach { assertEquals(emptyList(), find(it), it) }
    }

    @Test fun itsAndTodaysOwnNoBirthday() {
        listOf("It's her birthday on March 3rd.", "That's her birthday, March 3rd.", "Today's her birthday, March 3rd.")
            .forEach { assertEquals(yearly("Birthday", 3, 3), find(it), it) }
        assertEquals(yearly("Anniversary", 6, 20), find("It's our anniversary on June 20."))
    }

    @Test fun theWritersFamilyIsNotThePersons() {
        assertEquals(once("Coming to my mom's birthday", 2027, 3, 3), find("Mira is coming to my mom's birthday on March 3rd."))
        assertTrue(find("Mira is coming over, it's my birthday on March 3rd.").none { it.repeatsYearly })
        assertEquals(emptyList(), find("I was born on March 3, just like Mira."))
        assertEquals(emptyList(), find("My son was born on March 3, Mira came to see him."))
    }

    @Test fun eachDateHasItsOwnClause() {
        val both = "Mira's birthday is March 3rd and Sam's birthday is April 5th."
        assertEquals(yearly("Birthday", 3, 3), find(both, person = "Mira", others = listOf("Sam")))
        assertEquals(yearly("Birthday", 4, 5), find(both, person = "Sam", others = listOf("Mira")))
        assertEquals(yearly("Birthday", 3, 3) + yearly("Anniversary", 6, 20), find("Mira's birthday is March 3rd and her anniversary is June 20th."))
        assertEquals(yearly("Birthday", 3, 3) + once("Party", 2027, 3, 8), find("March 3rd is Mira's birthday, party on March 8th."))
        // The birth has no date here, and the trip is no birthday.
        assertTrue(find("Mira was born in 1990, and her trip is on March 3.").none { it.repeatsYearly })
    }

    @Test fun namesOfEveryShapeOwnTheirBirthday() {
        listOf("Anne-Marie", "O'Brien", "James", "Dr. Lee", "Sam Lee", "Zoë").forEach { name ->
            val birthday = "$name's birthday is March 3rd."
            assertEquals(yearly("Birthday", 3, 3), find(birthday, person = name), name)
            assertEquals(emptyList(), find("Told Mira that $birthday", others = listOf(name)), name)
            assertEquals(yearly("Birthday", 3, 3, 1990), find("$name was born on March 3, 1990.", person = name), name)
        }
        assertEquals(yearly("Birthday", 3, 3), find("James' birthday is March 3rd.", person = "James"))
        assertEquals(yearly("Birthday", 3, 3), find("MIRA'S BIRTHDAY IS MARCH 3RD."))
        val lees = "Told Sam Lee that Kim Lee's birthday is March 3rd."
        assertEquals(emptyList(), find(lees, person = "Sam Lee", others = listOf("Kim Lee")))
        assertEquals(yearly("Birthday", 3, 3), find(lees, person = "Kim Lee", others = listOf("Sam Lee")))
    }

    @Test fun aWordBeforeBornIsNotItsOwner() {
        assertEquals(yearly("Birthday", 3, 3), find("Mira was also born on March 3."))
        assertEquals(emptyList(), find("Mira was not born on March 3."))
    }

    @Test fun whatComesForABirthdayHappensOnce() {
        assertEquals(once("Birthday gifts arrive", 2027, 3, 1), find("Mira's birthday gifts arrive on March 1st."))
    }

    @Test fun theEndOfARangeAndTheOtherChoiceAreNoDatesOfTheirOwn() {
        assertEquals(once("In Lisbon", 2027, 3, 3), find("Mira is in Lisbon from March 3 to March 10."))
        assertEquals(once("Staying", 2027, 3, 3), find("Mira is staying from March 3 until March 10."))
        assertEquals(once("Exam", 2027, 3, 3), find("Mira's exam is on March 3rd or March 4th."))
        assertEquals(once("Moves", 2027, 3, 3), find("Mira moves on March 3rd, not March 4th."))
        assertEquals(once("Leaves", 2026, 12, 12), find("Mira leaves by the 12th."))
    }

    @Test fun aBirthdayThatNeverWasIsSkipped() {
        assertEquals(emptyList(), find("Mira was born on February 29, 2025."))
    }

    @Test fun anotherPersonsPlanIsNotOfferedForThisOne() {
        val sentence = "Mira's birthday is March 3rd and Sam starts a new job on April 5th."
        assertEquals(yearly("Birthday", 3, 3), find(sentence, person = "Mira", others = listOf("Sam")))
        assertEquals(once("Starts a new job", 2027, 4, 5), find(sentence, person = "Sam", others = listOf("Mira")))
        val both = "Mira and Sam fly out on March 3rd and come back on March 10th."
        listOf("Mira" to "Sam", "Sam" to "Mira").forEach { (person, other) ->
            assertEquals(listOf(3, 10), find(both, person = person, others = listOf(other)).map { it.day }, person)
        }
    }

    @Test fun aSharedLastNameIsNotTheSamePerson() {
        val lees = "Sam Lee's birthday is March 3rd and Kim Lee starts a new job on April 5th."
        assertEquals(yearly("Birthday", 3, 3), find(lees, person = "Sam Lee", others = listOf("Kim Lee")))
        assertEquals(once("Starts a new job", 2027, 4, 5), find(lees, person = "Kim Lee", others = listOf("Sam Lee")))
        val both = "Sam Lee and Kim Lee fly out on March 3rd."
        assertEquals(1, find(both, person = "Sam Lee", others = listOf("Kim Lee")).size)
        // A short name inside a longer one doesn't hide it.
        val names = listOf("Samantha", "Sam")
        names.forEach { person ->
            assertEquals(listOf(3), find("Samantha and Sam fly out on March 3rd.", person = person, others = names - person).map { it.day }, person)
        }
    }

    @Test fun aWrittenYearIsNeverReplaced() {
        assertTrue(find("Mira's wedding is May 6, 2100.").none { it.year != 2100 })
        assertEquals(emptyList(), find("Mira's wedding is May 6, 1850."))
    }

    @Test fun aDateThatIsDeniedIsSkipped() {
        listOf(
            "Mira's birthday is not March 3rd.",
            "Mira's birthday isn't on March 3rd.",
            "Mira's exam is not on March 3rd.",
            "March 3rd is not Mira's birthday.",
        )
            .forEach { assertEquals(emptyList(), find(it).filter { d -> d.repeatsYearly || d.label.contains("not") || d.label.contains("n't") }, it) }
    }

    @Test fun aPartyForABirthdayIsNotTheBirthday() {
        assertEquals(once("The party for Mira's birthday", 2027, 3, 8), find("March 8 is the party for Mira's birthday."))
        assertEquals(yearly("Birthday", 3, 3), find("March 3 is when Mira was born."))
        assertEquals(yearly("Oldest son's birthday", 3, 3).map { it.day }, find("March 3 is Mira's oldest son's birthday.").map { it.day })
    }

    @Test fun eachClauseHasItsOwnTense() {
        assertEquals(once("Her trip", 2027, 3, 8).map { it.day }, find("Mira moved on March 3rd and her trip is on March 8th.").map { it.day })
        assertEquals(emptyList(), find("Mira went to Lisbon on March 3 and to Porto on March 8."))
    }

    @Test fun aPlanAlmostAYearAheadIsKept() {
        val april = LocalDate(2026, 4, 10)
        assertEquals(once("Fly to Lisbon", 2027, 3, 3), find("Mira will fly to Lisbon on March 3.", written = april))
    }

    @Test fun aLeapDayBirthdayIsKept() {
        assertEquals(yearly("Birthday", 2, 29), find("Mira's birthday is February 29."))
    }

    @Test fun severalPeopleLeavingStayInTheLabel() {
        assertEquals(once("Mira and Sam leave", 2026, 12, 12), find("Mira and Sam leave on the 12th.", others = listOf("Sam")))
    }

    @Test fun aLongLabelIsCutBetweenWords() {
        val label = find("Mira has to hand in the very long report about everything that happened at the office this year by June 5.").single().label
        assertEquals("Has to hand in the very long report about everything that…", label)
    }
}
