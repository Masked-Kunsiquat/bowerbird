# Find details: your own sentence, under the right heading (#154, #23, #24)

## Why

"Find details" asks Gemini Nano to write facts, headings and sentence numbers in one reply. It misses lasting facts, lists "Lunch with @sam" as one, gives the same sentence another heading the next time (#24), and a shortened quote can say the opposite of what was written (#23).

On phones with Nano v4, ML Kit's Decisions API answers a multiple-choice question in about 0.1 s and writes nothing. In a round of 64 practice sentences it chose the right heading, or none, for 56 (88%).

## Decided by the owner (2026-12-28)

- A suggestion shows **the whole sentence** as written, never a shortened one.
- A check-in is searched **only when it is opened** and Find details is tapped (#20).
- Lattice v0.6.0 **may ship with the alpha library**, with a fallback to today's method.

## Goals

- Every suggestion is a sentence of the entry, so nothing can be made up or turned around.
- Lasting facts are found; what only happened that day is not suggested.
- A phone without Nano v4 keeps Find details as it is today, but also shows whole sentences.

## Non-goals

- Birthdays, events, gift hints between the lines and keeping in touch (#59, #60): they have their own questions, in the comments of #154.
- A model for phones without Nano, new headings, anything saved without a tap, any change to when a search runs.

## Approaches

1. **One multiple-choice question per sentence (chosen).** Finds and sorts in one step, and the text is the person's own. Weak spot: sentences that are no fact about the person (9 of 16 right).
2. **Yes/no questions first, then today's prompt for what passed** (the issue's first plan). Slower, and the written part keeps the problems of #23 and #24.
3. **Only a better prompt.** Works on every phone with Nano, but the headings changed between runs of nearly the same text.

## How it works

**Which sentences go with whom.** The entry's people are the same as today: "with" first, then mentioned, at most three.
1. A sentence naming one or more of them (by `@handle`, display name or its first word, as whole words) goes to each person it names.
2. A sentence naming none of them goes to the person named last before it in the same paragraph ("Lunch with @sam. She started a new job").
3. Otherwise it goes to the entry's only person, or to nobody when there are several.

**The question.** `Sam: She started a new job.` with "Which heading does this sentence belong under, on a page of facts about the person named first?" Handles are shown as names. The options, each explained: Likes, Dislikes, Family, Work, Health, Plans, Gift idea, and "no lasting fact about that person". The six explained headings are always asked, because explaining them is what works. The person's other own headings are added by name only.

**Where it lands.** Lattice has only Notes, Likes and Dislikes built in. An answer goes to the visible heading of that name, otherwise to Notes. The built-in ones are found by their key, so a renamed one still works. If Notes is hidden, the row asks for a heading before it can be saved.

**What is shown.** Up to three sentences per person, the surest ones, in the order of the entry. Not shown: "no lasting fact", an answer below a minimum certainty (set by the round below), and a sentence the person's page already has. The row can still be edited, now over several lines, and moved to another heading.

**Without Nano v4** (`checkStatus()` is not AVAILABLE) today's prompt runs. Its answer still has to match its sentence, but the row then shows the whole sentence; two answers from one sentence become one row. That settles #23 there too, with no rule about "not" and "dislike". If a question fails, the search falls back to the prompt once, except when Nano is busy or Lattice is not on screen: those show today's message and Try again.

## Where the code goes

- `core/ai` (common, tested on the computer): who a sentence goes with, the options, and turning answers into suggestions, behind a small `HeadingChooser` interface (text, question and options in; a probability for each option out).
- `app/.../ai`: the ML Kit side of `HeadingChooser`, and the choice between it and the prompt. It moves to `nano/` when hangr needs it, not before.
- `EntrySuggestions` keeps its job (when a search runs, the card, saving), and no longer cares which way found them.

## Before relying on it: one round on the phone

New invented sentences are added first, answers written beforehand: "she/he" sentences, entries with two people, gift ideas, and own headings. Then, in one sitting of about five minutes:
1. The practice half with the final options, and the same with the options in reverse order. If the order changes many answers, each sentence is asked both ways and the two are averaged (0.2 s).
2. The minimum certainty is chosen from that.
3. The untouched half, once, with the final choice.

**Good enough:** at least 85% right on the untouched half, and at most one in eight suggestions wrong. If not, fewer headings are asked (Likes, Dislikes, Notes, none) before anything ships.

## Must hold

- No entry text, question or answer is logged. The app still has no INTERNET permission with the new library, and the release build is tried on a phone as well.
- The library is alpha: it is touched in one file, and removing it leaves today's method working.
- The guide's suggestions page says that a suggestion is your own sentence.

## Left to the builder

Names, the exact file split, and how many questions run at once.
