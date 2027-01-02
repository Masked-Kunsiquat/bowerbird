---
paths:
  - "lattice/features/settings/**"
---

# features/settings: the settings screens

## Settings home (#168)
- Rows with live subtitles from `home/SettingsHomeViewModel`. Each part is its own flow and falls back to the static subtitle when it is unread or unreadable. All are read again on resume, so a backup going stale or a pause ending shows without a settings change.
- It never asks Nano for its status (that can start a model download).
- Rows for things only the Android app binds (`AppearanceSettings`, `LicenseSource`, `AppInfo`'s version footer) are hidden where unbound.

## Mood faces (#132)
A radio row per `MoodFaceStyle`, with its five faces drawn in that style. A tap saves at once; a failed save keeps the old style and says so. `rememberMoodFaceStyle` feeds `App`'s theme.

## Find people in old entries (#48)
- `core/data`'s `OldNamesRepository.named()` runs `NameFinder` (#38) over every text, off the main thread; `link` is given what was shown, skips an entry whose text is no longer that, and writes the handle over the name's first place, one transaction for all ticked entries. It writes `entry_mentions` through the text rebuild, never contact. `undo` leaves an entry whose text is no longer what `link` wrote.
- By person, nothing ticked at first: one wrong guess would change many entries. One button selects or deselects all.
- **Not added yet** (#419): `NewNamesRepository.unknown()` offers the names in at least 3 entries that nobody has (`tokens/NewNames.kt`: plain rules, a capital and a clue that it is a person; "mom" and the like need neither). Names, nicknames and handles of everyone count as known, archived people's too. It only offers.
- A tap opens `NewNameScreen`: add them (`PeopleRepository.createFound`; "Mom" is kept as a nickname too), another name for someone (a nickname), or not a person. The first two go on to `PersonOldNamesDestination(id, ticked = name)`, where the entries with that name start ticked.
- "Not a person" writes `ignored_names`, in the database and the backup; "Ignored names" at the end of the list brings one back.
- "Not <name>" is kept in `OldNamesSettings` (`NotThem`: entry id, its created time and person id; the app's `names/OldNamesStore`, DataStore `old_names`), not in the database and not exported. The row is hidden where that is unbound. The app doesn't know pronouns: never "her" or "him".

## Tracker board (#169)
- "On the entry page" is dragged with shared/ui's `Reorder`, one `reorder` of the board's ids on release; the dropped order shows until the stored board catches up. TalkBack has Move up and Move down. A dashed divider follows the `TRACKERS_SHOWN`th row.
- ⊖ is `setOnBoard(id, false)`; ⊕ and the sheet's `on-board-switch` put a tracker at the end of the board.
- `trackers/TrackerSheet`: the tag is editable only when adding, the unit only for counts and values. The kind is a segmented button, or stacked radio rows when a label would not fit one line (#186). Archive shows a snackbar with Undo.
- **Emoji picker** (#37), `platformEmojiPicker()`: a sheet of its own with `sheetGesturesEnabled = false`. Android's is AndroidX `EmojiPickerView` in a `ContextThemeWrapper` over an AppCompat theme, chosen by the luminance of `colorScheme.surface`, because it reads `?attr/colorAccent`. JVM and iOS return null and keep the text field.

## Backup & restore (#171)
- `DataScreen` is a thin route over `DataContent`, which holds the back guard, the cards and the dialogs. `DataViewModel` does export and import; `AutoBackupViewModel` does the automatic backup card.
- **How automatic backup is doing** is decided only by `backupSummary` (`BackupHealth.kt`): the first that applies of folder lost, off, stopped, last try failed, photos left out, ok, first soon. The Settings row and `AutoBackupUiState.status` only word it.
- A result is a `DataMessage(text, card, kind)` shown in its own card; the progress bar sits in `DataUiState.working`'s card.
- **Encryption (#195):** `encryption/` holds the pages behind the Encryption card (`EncryptionDestination(purpose)`: set up, new code, change password, check). They hand an `EncryptionResult` back through the backup page's saved state, never anything typed. Restoring an encrypted backup asks with the same `SecretPage`, in place of the backup page.
- A box for a secret is `SecretField`, and is never disabled while a secret is checked: it would lose its focus.

## The rest
Reminders and Suggestions (`reminders.md`, `suggestions.md`), the Daylio import (`daylio.md`) and the licenses (`licenses.md`).
