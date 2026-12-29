---
paths:
  - "lattice/core/ai/**"
  - "shared/nano/**"
  - "tools/nano/**"
  - "lattice/app/**/ai/**"
  - "lattice/features/settings/**/*Suggest*"
  - "lattice/features/journal/**/*Suggestion*"
  - "lattice/core/data/**/DatesInText*"
---

# Suggestions (Gemini Nano)

`nano/core` (shared with hangr, #289) holds what both apps need to know about Nano: `NanoInitializer`, `NanoInitResult` (its token limit is null when the phone can't say), `OnDeviceAiException` with a `Reason` code and `NanoSetupProblem`; `nano/mlkit` is the same with Google's library: `MlKitNanoInitializer` (checkStatus, then download progress; the model download runs in AICore) and the `GenAiErrors` mapping. Each app words the codes. `core/ai` holds Lattice's own contracts (`DetailSuggester`, `DetailPrompt`, grounding of every suggestion against the entry text). 

**How details are found (#154).** `SentenceDetailSuggester` (core/ai) asks one multiple-choice question for each sentence about the person: which heading it belongs under, "no lasting fact" being an answer (`HeadingQuestion`: the explained headings are always asked, then up to 8 of the person's own). It asks twice, the second time with the options reversed, and shows an answer only when the mean of the two is at least 0.6. The answer goes to the journal's heading of that name, else Notes; built-ins are found by key, and with neither the row asks for a category (an empty `category`). `sentencesAbout` decides whose a sentence is by the names in it: one that names nobody goes to the person named just before it in the paragraph, and one about the writer ("I" or "we" in it, or "my" first, and no "she" or "he") to nobody. Every suggestion, from either way, is **the whole sentence** as the entry shows it: a part can say the opposite (#23). The questions go through `HeadingChooser`, whose one implementation is `app/.../ai/MlKitHeadingChooser` (ML Kit's Decisions API, an alpha that needs Nano v4: nothing else in the app may use that library). A phone without it, or a question that fails, uses the prompt (`MlKitDetailSuggester`); busy, background and quota failures are shown instead, because the prompt would fail the same way.

**Dates (#59)** need no model: `datesIn` (core/data `reminders/DatesInText.kt`) finds them with plain rules, so they work on a phone without Nano, where a search that nobody asked for says nothing when it finds nothing. A birthday or anniversary is yearly; anything else happens once, only while it is ahead, and gets its year from the day the entry was written. Each date is read within its own clause, and one that is unclear is skipped: a missed date is better than a wrong one. Its tests are the list of what counts as a date: add the sentence there first. A sentence offered as a date is not offered as a detail, and a model that fails doesn't hide the dates. The form is core/ui's `DateDialog`, shared with the person page.

The prompt numbers the categories and every reply, structured or plain, names the category by its number (a name may contain `|`); a suggestion with no word tokens passes grounding only if it occurs literally in its sentence. `app/.../ai` holds Lattice's own ML Kit code: `MlKitDetailSuggester` (Prompt API, `NanoDetailReply`), `NanoModel`, its one client, and `MlKitHeadingChooser`; `AppKoinModule` binds it and `MlKitNanoInitializer`. The toggle is `SuggestionSettings` (implemented by `ReminderStore`), off by default; "Find details" appears on the entry read view only when it is on; journal's `EntrySuggestions` runs it and keeps its card, on the same state as `EntryViewModel`, so a changed entry and the end of its card reach the screen in one step. Suggestions only run with Lattice on screen: the read view stops a running search when it is paused (the card then shows the BACKGROUND_BLOCKED message and Try again) and drops a request still waiting then; a request that arrives before it is resumed (the route flag on first open, an edit save) waits for `resumeSuggestions`; turning the setting off stops a search and closes the card. Saved details keep their source entry ("from your entry" on the person page).

A change to a prompt, a question or a threshold is tried on the invented sets first: `tools/nano/README.md` (one command, on a phone with Nano; debug builds only).
