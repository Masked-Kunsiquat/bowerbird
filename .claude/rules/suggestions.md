---
paths:
  - "core/ai/**"
  - "nano/**"
  - "tools/nano/**"
  - "app/**/ai/**"
  - "features/settings/**/*Suggest*"
---

# Suggestions (Gemini Nano)

`nano/core` (shared with hangr, #289) holds what both apps need to know about Nano: `NanoInitializer`, `NanoInitResult` (its token limit is null when the phone can't say), `OnDeviceAiException` with a `Reason` code and `NanoSetupProblem`; `nano/mlkit` is the same with Google's library: `MlKitNanoInitializer` (checkStatus, then download progress; the model download runs in AICore) and the `GenAiErrors` mapping. Each app words the codes. `core/ai` holds Lattice's own contracts (`DetailSuggester`, `DetailPrompt`, grounding of every suggestion against the entry text). The prompt numbers the categories and every reply, structured or plain, names the category by its number (a name may contain `|`); a suggestion with no word tokens passes grounding only if it occurs literally in its sentence. `app/.../ai` holds Lattice's own ML Kit code: `MlKitDetailSuggester` (Prompt API, `NanoDetailReply`) and `NanoModel`, the one client; `AppKoinModule` binds it and `MlKitNanoInitializer`. The toggle is `SuggestionSettings` (implemented by `ReminderStore`), off by default; "Find details" appears on the entry read view only when it is on; journal's `EntrySuggestions` runs it and keeps its card, on the same state as `EntryViewModel`, so a changed entry and the end of its card reach the screen in one step. Suggestions only run with Lattice on screen: the read view stops a running search when it is paused (the card then shows the BACKGROUND_BLOCKED message and Try again) and drops a request still waiting then; a request that arrives before it is resumed (the route flag on first open, an edit save) waits for `resumeSuggestions`; turning the setting off stops a search and closes the card. Saved details keep their source entry ("from your entry" on the person page).

A change to a prompt, a question or a threshold is tried on the invented sets first: `tools/nano/README.md` (one command, on a phone with Nano; debug builds only).
