package com.lattice.core.data.reminders

import kotlin.test.Test
import kotlin.test.assertEquals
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
