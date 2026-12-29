# Dates found in entry text (#59)

**Status:** approved by the owner, 2026-12-28.

**Why:** a missed birthday is a real cost, and people write dates down in an entry long before they open a person's page.

**What:** "Find details" also offers dates: "Mira's birthday is March 3rd" becomes a row with Birthday, Mar 3, every year and the usual heads-up. Save adds it to Mira's page, Edit opens the date form of the person page, and nothing is saved without a tap.

## Decisions
- Birthdays and anniversaries repeat every year. Any other date happens once, and is offered only while it is ahead.
- A one-time date without a year gets the next such day after the entry was written, and the row shows that year.
- "Next week" or "in spring" is no exact date: skipped. So are weekdays, "tomorrow" and 3/4, which two countries read differently.
- A date the person has already isn't offered again, and neither is a second birthday.
- Whose date it is follows `sentencesAbout`, as for details. "Mira's son's birthday" is offered on Mira's page as "Son's birthday".
- A sentence offered as a date is not offered as a detail too.
- It follows the Suggestions switch, and works on phones without Gemini Nano. There, a search that runs by itself after a save says nothing when it finds nothing.

## Approaches
- **A. Plain code (picked):** exact, instant, on every phone, never an invented date. It sometimes offers a date nobody needs, which is dismissed.
- **B. Plain code, then Nano decides whether to keep it:** fewer of those, but only on phones with Nano v4. An addition for later, if A offers too much.
- **C. Nano writes the date:** can get it wrong, and needs the most testing.

## Where
- `core/data/reminders/DatesInText.kt`: the finder, pure, beside `DateMath`.
- `EntrySuggestions` and `SuggestionCard` (journal): the rows. `DateDialog` moves to core/ui, because two screens use it now.
