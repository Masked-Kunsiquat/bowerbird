---
paths:
  - "lattice/features/people/**"
---

# features/people: people, their pages and Today

## People list (#167)
- The search text is `people_search` in the view model's `SavedStateHandle`. Words match as core/ui's `personMatches`, every word must, and a bare `@` is no search. Searching also shows archived matches under a plain heading; the fold keeps its own state.
- `SearchAndSort` holds the sort button (#199): `PeopleSort` in core/data does the ordering (never-seen people last in both date orders), and the choice is `AppearanceSettings.peopleSort`.
- The Today card (`TodayView`'s items on one line) is hidden while searching; a past date reads "on Dec 2". Search and chips show only when anyone exists at all.

## People picker (`PeoplePickerDestination(ids)`, #199)
The entry form's picker, on its own `PeopleListViewModel` with the list's rows as checkboxes. The ticks are saveable. Archived people show only if the entry was already with them. It can add a person, ticked. It writes no contact.

## Person page (#129)
- Top to bottom: the profile header with label and link chips; the Last with, Days with and mood tiles (the mood tile's sheet holds the "Days with them" sentence, `insights.md`); the About card for nicknames ("Also called"), dates and details; Likes and Dislikes as chips; Gift ideas and Stay in touch cards, only when they have something; then the With and Mentioned tabs.
- Each tab shows its newest 5 entries, their text as the timeline shows it (`renderTokens` with `PersonUiState.names`), and "See all N in search", which opens search on the person (`onSearch`, wired in `App`).
- "Add link" and "Stay in touch…" are in the ⋮ menu.
- **The face** (#128): with a photo, a tap opens `PersonPhotoDestination` (the large view) and holding opens View, Replace and Remove. Without one, a tap or a hold picks one; with no picker it does nothing. The same options are in the ⋮ menu. Remove asks first.
- **A picked photo** arrives through `rememberPhotoPicks`, so one held across an activity recreation still reaches the same page. `PersonPhotoViewModel` reads and previews it, then `CropScreen` takes the page's place. Back leaves without saving, except while a save runs. The bytes live in the view model only: a rotation keeps the crop, a process death drops it.

## Labels and categories (`LabelsAndCategoriesDestination(tab)`, #170)
- One screen, a `PrimaryTabRow` over a `HorizontalPager`, the two tabs sharing its snackbar host. The route's `PeopleOrganizeTab` travels by name (`tabName`) and only starts the pager, whose state keeps the open tab.
- Categories: "On person pages" is dragged with shared/ui's `Reorder`, one `move` per drop at the full-list index `fullIndexForShownMove` gives. The dropped order shows until the list changes or the save fails. TalkBack has Move up and Move down.
- The person page's dialogs for details, dates, gifts, labels, links and staying in touch are in `MemoryDialogs`; renaming and the delete questions stay in `PersonContent`. Dialogs here and on the person page open, close and save through one `DialogSession` (`rememberDialogSession`): a slow save closes only its own dialog, also after a rotation, and Save waits for the first try.
- `NameDialog` explains a built-in, or offers Delete for your own: it closes first and then asks, a category after its `detailCount`.

## Today (`TodayDestination`, #166)
- `digestLine` words one reminder for the daily notification, from this module's strings; `DigestWorker` asks for its lines before it records the day.
- One `SectionCard` per reminder, with Snooze (Tomorrow or 1 week). `TodayView.today` is the day its plan is for.
- "Check in with {name}", on a stay-in-touch card, only opens the check-in (`onCheckIn`, wired in `App`) and writes nothing.
- Snoozed is a fold, closed by default, with "Until {date}" and Unsnooze.

## Nicknames (#418)
- A nickname is a row of `person_handles` with its spelling in `nickname`: "Aunt Nadi" is `@aunt_nadi`. So `@mom` counts as that person everywhere a handle does, and no one else can have it. `PeopleRepository.addNickname` refuses one that others hold, and a name they are found by anyway.
- **The word stays.** Linking a nickname writes its own handle, spelled as the word was (`FoundName.handleFor`: `@Mom`, `@mom`), and `renderTokens` shows it that way, not as the person's name. `JournalRepository.fullNames` gives the person's name instead, for "Find details".
- `NameFinder` finds a nickname with or without its capital, but not somebody else's ("her mom", "Anna's mom", "the mom"); one that is also a word ("Will") needs the capital.
- Removing one keeps its links: the row stays as a plain old handle while an entry uses it, and those entries show the person's name. Unused, the row goes and the handle is free.
- After a save, the page says how many older entries hold it; "Look" opens the settings page that links them (`PersonOldNamesDestination`, wired by `App`).
